<?php
declare(strict_types=1);

namespace BA;

/**
 * Vídeos guardados em pastas públicas do pCloud.
 *  - MP4/WebM: o navegador de quem assiste pede o link direto ao pCloud (o link fica preso ao IP dele).
 *  - M3U8 (HLS): o pCloud não libera o navegador a ler os pedaços (sem CORS), então o site repassa:
 *      /api/pcloud/hls  troca o nome de cada pedaço por /api/pcloud/seg;
 *      /api/pcloud/seg  pede o link do pedaço e repassa o vídeo (com Range), sem guardar nada.
 *    Só funciona para links cadastrados num player do painel (não vira repasse aberto).
 */
final class Pcloud
{
    private const API = ['https://api.pcloud.com', 'https://eapi.pcloud.com'];
    private const VIDEO = '/\.(mp4|m4v|webm|mov|mkv|m3u8)$/i';
    private const ERR = [7001 => 'link inválido', 7002 => 'link apagado no pCloud', 7003 => 'link bloqueado pelo pCloud', 7004 => 'link sem tráfego', 7005 => 'link sem tráfego'];

    /** Código e arquivo de um link do pCloud. */
    public static function ref(string $url): ?array
    {
        $p = parse_url($url);
        if (!$p || ($p['scheme'] ?? '') !== 'https' || !preg_match('/(^|\.)pcloud\.(link|com)$/i', (string) ($p['host'] ?? ''))) {
            return null;
        }
        parse_str((string) ($p['query'] ?? ''), $q);
        $code = (string) ($q['code'] ?? '');
        if (!preg_match('/^[A-Za-z0-9_-]{6,80}$/', $code)) {
            return null;
        }
        $fileid = null;
        if (preg_match('/fileid=(\d+)/', (string) ($p['fragment'] ?? ''), $m)) {
            $fileid = $m[1];
        } elseif (isset($q['fileid']) && ctype_digit((string) $q['fileid'])) {
            $fileid = (string) $q['fileid'];
        }
        return ['code' => $code, 'fileid' => $fileid];
    }

    public static function validCode(string $code): bool
    {
        return (bool) preg_match('/^[A-Za-z0-9_-]{6,80}$/', $code);
    }

    /** O link está num player do painel? (10 min de cache) */
    public static function allowed(string $code): bool
    {
        if (!self::validCode($code)) {
            return false;
        }
        return (bool) Cache::remember('pc:allow:' . $code, 600, static function () use ($code) {
            $n = (int) Db::value("SELECT COUNT(*) FROM episode_media WHERE kind = 'pcloud' AND (ref_code = :c OR url LIKE :l)", ['c' => $code, 'l' => '%code=' . $code . '%']);
            return $n > 0 ? 1 : 0;
        });
    }

    private static function call(string $method, array $params, int $timeout = 8): array
    {
        $last = ['result' => -1, 'error' => 'pCloud não respondeu'];
        foreach (self::API as $host) {
            $r = Http::get($host . '/' . $method . '?' . http_build_query($params), ['timeout' => $timeout]);
            $j = json_decode($r['body'], true);
            if (!is_array($j)) {
                continue;
            }
            if (($j['result'] ?? -1) === 0) {
                return $j;
            }
            $last = $j;
            if (!in_array($j['result'] ?? 0, [7001, 7002], true)) {
                break; // 7001/7002: o link é da outra região (EU)
            }
        }
        return $last;
    }

    /** Link direto de um arquivo da pasta (pedido pelo servidor). */
    public static function direct(string $code, string $fileid, bool $fresh = false): ?string
    {
        $key = 'pc:link:' . $code . ':' . $fileid;
        if (!$fresh && ($hit = Cache::get($key, 1800))) {
            return $hit;
        }
        $j = self::call('getpublinkdownload', ['code' => $code, 'fileid' => $fileid]);
        if (($j['result'] ?? -1) === 0 && !empty($j['hosts'][0]) && !empty($j['path'])) {
            $url = 'https://' . $j['hosts'][0] . $j['path'];
            Cache::put($key, $url);
            return $url;
        }
        return null;
    }

    /** Lista a pasta: caminho → fileid, fileid → caminho, playlists, vídeos. */
    public static function tree(string $code, bool $fresh = false): ?array
    {
        $key = 'pc:tree:' . $code;
        if (!$fresh && ($hit = Cache::get($key, 180))) {
            return $hit;
        }
        $j = self::call('showpublink', ['code' => $code], 15);
        if (($j['result'] ?? -1) !== 0 || empty($j['metadata'])) {
            return null;
        }
        $t = ['byPath' => [], 'pathOf' => [], 'playlists' => [], 'videos' => [], 'isfolder' => !empty($j['metadata']['isfolder'])];
        $walk = static function (array $n, string $dir) use (&$walk, &$t): void {
            if (!empty($n['isfolder'])) {
                foreach ($n['contents'] ?? [] as $c) {
                    $walk($c, $dir . $n['name'] . '/');
                }
                return;
            }
            if (!isset($n['fileid'])) {
                return;
            }
            $path = $dir . $n['name'];
            $id = (string) $n['fileid'];
            $t['byPath'][$path] = $id;
            $t['pathOf'][$id] = $path;
            if (preg_match('/\.m3u8$/i', $n['name'])) {
                $t['playlists'][] = $path;
            }
            if (preg_match(self::VIDEO, $n['name']) || str_starts_with((string) ($n['contenttype'] ?? ''), 'video/')) {
                $t['videos'][] = ['fileid' => $id, 'name' => $path];
            }
        };
        // A pasta compartilhada é a raiz (o nome dela não entra no caminho).
        if ($t['isfolder']) {
            foreach ($j['metadata']['contents'] ?? [] as $c) {
                $walk($c, '');
            }
        } else {
            $walk($j['metadata'], '');
        }
        Cache::put($key, $t);
        return $t;
    }

    public static function lastError(string $code): string
    {
        $j = self::call('showpublink', ['code' => $code], 10);
        return self::ERR[$j['result'] ?? 0] ?? ('pCloud erro ' . ($j['result'] ?? '?'));
    }

    private static function join(string $base, string $ref): string
    {
        $rel = explode('#', explode('?', $ref)[0])[0];
        $rel = rawurldecode($rel);
        $parts = array_merge(str_starts_with($rel, '/') ? [] : array_slice(explode('/', $base), 0, -1), explode('/', $rel));
        $out = [];
        foreach ($parts as $p) {
            if ($p === '..') {
                array_pop($out);
            } elseif ($p !== '' && $p !== '.') {
                $out[] = $p;
            }
        }
        return implode('/', $out);
    }

    /** Playlist com os pedaços trocados por endereços do site. Corta no primeiro pedaço que falta. */
    public static function playlist(string $code, string $fileid): array
    {
        if (!self::allowed($code)) {
            return ['status' => 403, 'body' => 'link não cadastrado'];
        }
        $t = self::tree($code);
        if (!$t) {
            return ['status' => 502, 'body' => 'pasta do pCloud indisponível'];
        }
        if ($fileid === '') {
            $pl = $t['playlists'];
            usort($pl, static fn($a, $b) => substr_count($a, '/') <=> substr_count($b, '/'));
            $fileid = isset($pl[0]) ? ($t['byPath'][$pl[0]] ?? '') : '';
        }
        $path = $t['pathOf'][$fileid] ?? '';
        if ($path === '' || !preg_match('/\.m3u8$/i', $path)) {
            return ['status' => 404, 'body' => 'playlist não encontrado na pasta'];
        }
        $url = self::direct($code, $fileid);
        $body = $url ? Http::get($url, ['timeout' => 8])['body'] : '';
        if (!str_starts_with(ltrim($body), '#EXTM3U')) {
            return ['status' => 502, 'body' => 'pCloud não entregou o playlist'];
        }
        $seg = static fn(string $id) => url('/api/pcloud/seg', ['code' => $code, 'fileid' => $id]);
        $hls = static fn(string $id) => url('/api/pcloud/hls', ['code' => $code, 'fileid' => $id]);
        $idOf = static fn(string $ref) => $t['byPath'][self::join($path, $ref)] ?? null;
        $lines = preg_split('/\r?\n/', $body) ?: [];
        $master = false;
        foreach ($lines as $l) {
            if (str_starts_with($l, '#EXT-X-STREAM-INF') || str_starts_with($l, '#EXT-X-MEDIA:')) {
                $master = true;
                break;
            }
        }
        $keepTags = ['#EXTM3U', '#EXT-X-VERSION', '#EXT-X-TARGETDURATION', '#EXT-X-MEDIA-SEQUENCE', '#EXT-X-PLAYLIST-TYPE', '#EXT-X-INDEPENDENT', '#EXT-X-MAP', '#EXT-X-KEY'];
        $out = [];
        $pending = [];
        $total = 0;
        $have = 0;
        $secs = 0.0;
        $haveSecs = 0.0;
        $cut = false;
        foreach ($lines as $raw) {
            $line = trim($raw);
            if (preg_match('/^#EXTINF:([\d.]+)/', $line, $inf)) {
                $secs += (float) $inf[1];
            }
            if ($cut) {
                if ($line !== '' && $line[0] !== '#') {
                    $total++;
                }
                continue;
            }
            if ($line !== '' && $line[0] === '#') {
                $tag = preg_replace_callback('/URI="([^"]+)"/', static function ($m) use ($idOf, $seg, $hls) {
                    $id = $idOf($m[1]);
                    if (!$id) {
                        return $m[0];
                    }
                    return 'URI="' . (preg_match('/\.m3u8$/i', explode('?', $m[1])[0]) ? $hls($id) : $seg($id)) . '"';
                }, $line);
                $isHeader = $line === '#EXT-X-ENDLIST';
                foreach ($keepTags as $k) {
                    $isHeader = $isHeader || str_starts_with($line, $k);
                }
                if ($master || $isHeader) {
                    $out[] = $tag;
                } else {
                    $pending[] = $tag;
                }
                continue;
            }
            if ($line === '') {
                continue;
            }
            $id = $idOf($line);
            if ($master) {
                if ($id) {
                    $out[] = $hls($id);
                } else {
                    array_pop($out); // variante sem playlist na pasta
                }
                continue;
            }
            $total++;
            if (!$id) {
                $cut = true; // pedaço ainda não enviado: toca até aqui
                $pending = [];
                continue;
            }
            $have++;
            foreach ($pending as $p) {
                if (preg_match('/^#EXTINF:([\d.]+)/', $p, $m)) {
                    $haveSecs += (float) $m[1];
                }
            }
            array_push($out, ...$pending);
            $out[] = $seg($id);
            $pending = [];
        }
        if ($cut && !in_array('#EXT-X-ENDLIST', $out, true)) {
            $out[] = '#EXT-X-ENDLIST';
        }
        if (!$master && $have === 0) {
            return ['status' => 422, 'body' => 'os pedaços do vídeo não estão na pasta do pCloud'];
        }
        $headers = ['Content-Type' => 'application/vnd.apple.mpegurl', 'Cache-Control' => 'private, max-age=60'];
        if (!$master) {
            $headers['X-Hls-Segments'] = "$have/$total";
            $headers['X-Hls-Seconds'] = round($haveSecs) . '/' . round($secs);
        }
        return ['status' => 200, 'body' => implode("\n", $out) . "\n", 'headers' => $headers];
    }

    /** Repassa um pedaço do vídeo (com Range) direto para o navegador. */
    public static function streamSegment(string $code, string $fileid): void
    {
        if (!self::allowed($code) || !ctype_digit($fileid)) {
            http_response_code(403);
            echo 'link não cadastrado';
            return;
        }
        @set_time_limit(0);
        while (ob_get_level() > 0) {
            ob_end_clean();
        }
        $range = $_SERVER['HTTP_RANGE'] ?? '';
        foreach ([false, true] as $fresh) {
            $url = self::direct($code, $fileid, $fresh);
            if (!$url) {
                break;
            }
            $status = 0;
            $sent = false;
            $ch = curl_init($url);
            $h = ['User-Agent: Mozilla/5.0'];
            if (preg_match('/^bytes=\d*-\d*$/', $range)) {
                $h[] = 'Range: ' . $range;
            }
            $passHeaders = [];
            curl_setopt_array($ch, [
                CURLOPT_HTTPHEADER => $h,
                CURLOPT_CONNECTTIMEOUT => 5,
                CURLOPT_TIMEOUT => 120,
                CURLOPT_FOLLOWLOCATION => false,
                CURLOPT_HEADERFUNCTION => static function ($ch, $line) use (&$status, &$passHeaders) {
                    if (preg_match('#^HTTP/\S+\s+(\d+)#', $line, $m)) {
                        $status = (int) $m[1];
                        $passHeaders = [];
                    } elseif (preg_match('/^(content-type|content-length|content-range|accept-ranges|etag|last-modified|content-disposition):\s*(.+)$/i', trim($line), $m)) {
                        $passHeaders[strtolower($m[1])] = $m[2];
                    }
                    return strlen($line);
                },
                CURLOPT_WRITEFUNCTION => static function ($ch, $chunk) use (&$status, &$sent, &$passHeaders) {
                    if (!$sent) {
                        if ($status !== 200 && $status !== 206) {
                            return -1; // falhou: tenta com link novo
                        }
                        http_response_code($status);
                        $type = $passHeaders['content-type'] ?? '';
                        if ($type === '' || $type === 'application/octet-stream' || preg_match('/\.ts\b/i', $passHeaders['content-disposition'] ?? '')) {
                            $type = 'video/mp2t';
                        }
                        header('Content-Type: ' . $type);
                        foreach (['content-length', 'content-range', 'etag', 'last-modified'] as $k) {
                            if (isset($passHeaders[$k])) {
                                header(ucwords($k, '-') . ': ' . $passHeaders[$k]);
                            }
                        }
                        header('Accept-Ranges: bytes');
                        header('Cache-Control: private, max-age=86400');
                        $sent = true;
                    }
                    echo $chunk;
                    flush();
                    return strlen($chunk);
                },
            ]);
            curl_exec($ch);
            curl_close($ch);
            if ($sent) {
                return;
            }
            Cache::forget('pc:link:' . $code . ':' . $fileid); // link vencido: pede outro uma vez
        }
        http_response_code(502);
        header('Content-Type: text/plain; charset=utf-8');
        echo 'pedaço indisponível no pCloud';
    }

    // ------------------------------------------------------------ puxar episódios das pastas (cron e painel)

    /** Temporada e episódio pelo nome do arquivo (ignora tags entre [ ] e ( )). */
    public static function mediaName(string $raw): array
    {
        $n = preg_replace('/\.(mp4|m4v|mkv|webm|mov|avi|m3u8|ts)$/i', '', $raw) ?? $raw;
        preg_match_all('/[\[(【{]([^\])】}]*)[\])】}]/u', $n, $tm);
        $tags = implode(' ', $tm[1] ?? []);
        $n = (string) preg_replace('/[\[(【{][^\])】}]*[\])】}]/u', ' ', $n);
        $n = (string) preg_replace('/[_.]+/', ' ', $n);
        $n = (string) preg_replace('/\b(\d{3,4}p|\d{3,4}x\d{3,4}|[xh] ?26[45]|hevc|avc|aac|ac3|flac|opus|\d{1,2} ?bits?|bd|bdrip|bluray|web(?:[ -]?dl|rip)?|dual|multi|jap|jp|pt(?:-?br)?|dub(?:lado)?|leg(?:endado)?|end|final|fim|19\d\d|20\d\d)\b/iu', ' ', $n);
        $n = trim((string) preg_replace('/\s+/', ' ', $n));
        $season = null;
        $ep = null;
        $strong = true;
        if (preg_match('/\bs(\d{1,2}) ?e(\d{1,4})\b/i', $n, $m)) {
            [$season, $ep] = [(int) $m[1], (int) $m[2]];
        } elseif (preg_match('/(?:^|\D)(\d{1,2}) ?x ?(\d{1,4})(?!\d)/i', $n, $m)) {
            [$season, $ep] = [(int) $m[1], (int) $m[2]];
        } elseif (preg_match('/\b(?:ep|eps|epis[oó]dio|episode|cap(?:[ií]tulo)?|e)\s*[-#]?\s*(\d{1,4})\b/iu', $n, $m)) {
            $ep = (int) $m[1];
        } elseif (preg_match('/\s[-–—~]\s*(\d{1,4})(?:\s*v\d)?(?=\s|$)/u', ' ' . $n, $m)) {
            $ep = (int) $m[1];
        } elseif (preg_match('/(?:^|\D)(\d{1,4})(?:\s*v\d)?(?!.*\d)/', $n, $m)) {
            $ep = (int) $m[1];
            $strong = false;
        }
        if ($season === null && (preg_match('/\b(?:temporada|season|temp)\s*(\d{1,2})\b/i', $n, $m) || preg_match('/\b(\d{1,2})(?:st|nd|rd|th|ª|a)\s*(?:season|temporada)\b/iu', $n, $m) || preg_match('/\bs(\d{1,2})\b/i', $n, $m))) {
            $season = (int) $m[1];
        }
        $all = $tags . ' ' . $raw;
        $dual = (bool) preg_match('/\b(dual|multi)\b/i', $all);
        $audio = $dual ? null : (preg_match('/\b(dub|dublado|pt-?br)\b/i', $all) ? 'dublado' : (preg_match('/\b(leg|legendado)\b/i', $all) ? 'legendado' : null));
        return ['season' => $season, 'ep' => $ep, 'strong' => $strong, 'audio' => $audio];
    }

    /** Lê os arquivos da pasta e cria os players que faltam. */
    public static function syncFolder(array $f): array
    {
        $t = self::tree($f['code'], true);
        if (!$t) {
            return ['added' => 0, 'result' => self::lastError($f['code'])];
        }
        if (!$t['isfolder']) {
            return ['added' => 0, 'result' => 'o link é de um arquivo, não de uma pasta'];
        }
        $found = $t['videos'];
        $dirOf = static fn(string $n) => str_contains($n, '/') ? substr($n, 0, (int) strrpos($n, '/')) : '';
        $hlsDirs = [];
        foreach ($found as $x) {
            if (preg_match('/\.m3u8$/i', $x['name'])) {
                $hlsDirs[$dirOf($x['name'])] = true;
            }
        }
        $eligible = array_values(array_filter($found, static function ($x) use ($hlsDirs, $dirOf) {
            if (preg_match('/\.(ts|m4s|aac|vtt|srt)$/i', $x['name'])) {
                return false;
            }
            if (isset($hlsDirs[$dirOf($x['name'])])) {
                return preg_match('/\.m3u8$/i', $x['name']) && !preg_match('/_(v|a\d+)\.m3u8$/i', $x['name']);
            }
            return true;
        }));
        usort($eligible, static fn($a, $b) => strnatcasecmp($a['name'], $b['name']));
        $files = [];
        foreach ($eligible as $i => $x) {
            $parts = explode('/', $x['name']);
            $file = array_pop($parts);
            $dirs = (string) preg_replace('/[_.]+/', ' ', implode('/', $parts));
            preg_match('/(?:temporada|season|temp)\s*[-#]?\s*(\d{1,2})/iu', $dirs, $sm) || preg_match('/\bs(\d{1,2})\b/i', $dirs, $sm);
            preg_match('/(?:epis[oó]dio|episode|ep|cap[ií]tulo)\s*[-#]?\s*(\d{1,5})/iu', $dirs, $em);
            $fm = self::mediaName($file);
            $ep = ($fm['ep'] !== null && $fm['strong']) ? $fm['ep'] : (!empty($em) ? (int) $em[1] : ($fm['ep'] ?? ($parts ? self::mediaName(end($parts))['ep'] : null) ?? $i + 1));
            $season = $fm['season'] ?? (!empty($sm) ? (int) $sm[1] : (int) $f['season']);
            $files[] = ['fileid' => $x['fileid'], 'name' => $x['name'], 'season' => $season, 'ep' => (int) $ep];
        }
        $existing = Db::all('SELECT id, season, number, audio, episode_id FROM episode_media WHERE anime_id = :a', ['a' => $f['anime_id']]);
        $usedIds = array_flip(array_map('strval', array_column(Db::all('SELECT ref_fileid FROM episode_media WHERE ref_code = :c', ['c' => $f['code']]), 'ref_fileid')));
        $taken = [];
        foreach ($existing as $e) {
            if ($e['audio'] === $f['audio']) {
                $taken[$e['season'] . ':' . $e['number']] = true;
            }
        }
        $fresh = [];
        $dup = 0;
        foreach ($files as $x) {
            if (isset($usedIds[$x['fileid']])) {
                continue;
            }
            $k = $x['season'] . ':' . $x['ep'];
            if (isset($taken[$k])) {
                $dup++;
                continue;
            }
            $taken[$k] = true;
            $fresh[] = $x;
        }
        $own = str_starts_with($f['anime_id'], 'ba_');
        $ids = null;
        if (!$own && $fresh) {
            $detail = null;
            try {
                $detail = Catalog::anime($f['anime_id']);
            } catch (\Throwable) {
            }
            if ($detail) {
                $ids = [];
                foreach ($detail['episodes'] as $e) {
                    if (empty($e['panel'])) {
                        $ids[(int) $e['season'] . ':' . (int) $e['number']] = (string) $e['id'];
                    }
                }
            }
        }
        $p = parse_url($f['url']);
        $base = 'https://' . ($p['host'] ?? 'u.pcloud.link') . ($p['path'] ?? '/publink/show') . '?code=' . $f['code'];
        foreach ($fresh as $x) {
            Db::exec('INSERT IGNORE INTO episode_media (anime_id, anime_title, season, number, episode_id, audio, kind, url, note, ref_code, ref_fileid)
                      VALUES (:a, :t, :s, :n, :e, :au, \'pcloud\', :u, :no, :c, :f)', [
                'a' => $f['anime_id'], 't' => mb_substr($f['anime_title'], 0, 250), 's' => $x['season'], 'n' => $x['ep'],
                'e' => $own ? "{$f['anime_id']}_{$x['season']}_{$x['ep']}" : ($ids[$x['season'] . ':' . $x['ep']] ?? null),
                'au' => $f['audio'], 'u' => $base . '#fileid=' . $x['fileid'], 'no' => mb_substr('pCloud: ' . $x['name'], 0, 300),
                'c' => $f['code'], 'f' => $x['fileid'],
            ]);
        }
        if ($fresh) {
            Catalog::flushRules();
            Cache::forget('page:home');
            Cache::forget('pc:allow:' . $f['code']);
        }
        $list = implode(', ', array_map(static fn($x) => 'T' . $x['season'] . 'E' . $x['ep'], $fresh));
        $n = count($fresh);
        $result = ($n ? "$n novo" . ($n > 1 ? 's' : '') . ": $list" : 'nada novo')
            . ($dup ? " · $dup já existia" . ($dup > 1 ? 'm' : '') : '')
            . ($n && !$own && $ids === null ? ' · API fora: entra em Lançamentos depois' : '');
        return ['added' => $n, 'result' => mb_substr($result, 0, 500)];
    }
}
