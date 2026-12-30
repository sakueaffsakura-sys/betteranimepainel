<?php
declare(strict_types=1);

namespace BA;

/** Junta os players de um episódio: os da API e os do painel (o do painel vence no mesmo idioma). */
final class Player
{
    public static function choices(array $ep): array
    {
        $list = [];
        foreach ($ep['streams'] ?? [] as $s) {
            $label = lang_label((string) ($s['audio'] ?? ''));
            if (isset($list[$label])) {
                continue;
            }
            $list[$label] = ['label' => $label, 'kind' => 'api', 'url' => (string) $s['url'], 'media_id' => null, 'intro' => self::introOf($s['chapters'] ?? null)];
        }
        $media = Db::all('SELECT id, audio, kind, url FROM episode_media WHERE anime_id = :a AND season = :s AND number = :n ORDER BY id', [
            'a' => $ep['anime_id'], 's' => $ep['season'], 'n' => $ep['number'],
        ]);
        foreach ($media as $m) {
            $url = (string) $m['url'];
            if (!str_starts_with($url, 'https://')) {
                continue;
            }
            $label = lang_label((string) $m['audio']);
            $c = ['label' => $label, 'kind' => in_array($m['kind'], ['video', 'embed', 'pcloud'], true) ? $m['kind'] : 'video', 'url' => $url, 'media_id' => (int) $m['id'], 'intro' => null];
            if (isset($list[$label]) && $c['kind'] === 'pcloud') {
                $c['fallback'] = $list[$label]; // se o pCloud falhar (ex.: tráfego do mês acabou), volta para o da API
                $c['intro'] = $list[$label]['intro'];
            }
            $list[$label] = $c;
        }
        // Ordem: Legendado, Dublado, outros.
        $order = ['Legendado' => 0, 'Dublado' => 1, 'Original' => 2];
        uksort($list, static fn($a, $b) => ($order[$a] ?? 9) <=> ($order[$b] ?? 9));
        return array_values($list);
    }

    /** Abertura pelos capítulos da API ("Abertura", "Opening", "OP", "Intro"). */
    public static function introOf(mixed $chapters): ?array
    {
        if (!is_array($chapters) || !$chapters) {
            return null;
        }
        $sec = static function (array $vals): ?float {
            foreach ($vals as $v) {
                if ($v === null || $v === '') {
                    continue;
                }
                if (is_string($v) && str_contains($v, ':')) {
                    $n = 0.0;
                    foreach (explode(':', $v) as $p) {
                        $n = $n * 60 + (float) $p;
                    }
                } else {
                    $n = (float) $v;
                }
                if (is_finite($n) && $n >= 0) {
                    return $n > 20000 ? $n / 1000 : $n;
                }
            }
            return null;
        };
        $list = [];
        foreach (array_slice($chapters, 0, 50) as $c) {
            if (!is_array($c)) {
                continue;
            }
            $start = $sec([$c['start'] ?? null, $c['start_time'] ?? null, $c['startTime'] ?? null, $c['from'] ?? null, $c['begin'] ?? null, $c['time'] ?? null]);
            if ($start === null) {
                continue;
            }
            $list[] = [
                'name' => (string) ($c['title'] ?? $c['name'] ?? $c['type'] ?? $c['label'] ?? $c['kind'] ?? ''),
                'start' => $start,
                'end' => $sec([$c['end'] ?? null, $c['end_time'] ?? null, $c['endTime'] ?? null, $c['to'] ?? null, $c['finish'] ?? null, $c['stop'] ?? null]),
            ];
        }
        usort($list, static fn($a, $b) => $a['start'] <=> $b['start']);
        foreach ($list as $i => $c) {
            if (preg_match('/(abertura|opening|\bop\b|intro)/i', $c['name'])) {
                $end = $c['end'] ?? ($list[$i + 1]['start'] ?? null);
                if ($end === null || $end <= $c['start'] || $end - $c['start'] > 240 || $end - $c['start'] < 5) {
                    return null;
                }
                return ['start' => $c['start'], 'end' => $end];
            }
        }
        return null;
    }

    public static function panelIntro(string $animeId): ?array
    {
        $r = Db::one('SELECT start_sec, end_sec FROM anime_intros WHERE anime_id = :a', ['a' => $animeId]);
        return $r ? ['start' => (int) $r['start_sec'], 'end' => (int) $r['end_sec']] : null;
    }

    /** Link de embed permitido (iframe): só https e sem javascript. */
    public static function embedUrl(string $url): string
    {
        $url = trim($url);
        if (!preg_match('#^https://[^\s"\'<>]+$#i', $url)) {
            return '';
        }
        // YouTube comum vira embed
        if (preg_match('#^https://(?:www\.)?youtube\.com/watch\?v=([\w-]{6,20})#', $url, $m) || preg_match('#^https://youtu\.be/([\w-]{6,20})#', $url, $m)) {
            return 'https://www.youtube.com/embed/' . $m[1];
        }
        return $url;
    }
}
