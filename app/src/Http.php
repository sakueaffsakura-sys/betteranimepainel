<?php
declare(strict_types=1);

namespace BA;

/** Pedidos HTTP do servidor (cURL), com tempo limite curto para a página não travar. */
final class Http
{
    public static function request(string $method, string $url, array $opts = []): array
    {
        $ch = curl_init($url);
        $headers = $opts['headers'] ?? [];
        $h = [];
        foreach ($headers as $k => $v) {
            $h[] = "$k: $v";
        }
        curl_setopt_array($ch, [
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_CUSTOMREQUEST => $method,
            CURLOPT_CONNECTTIMEOUT => $opts['connect_timeout'] ?? 4,
            CURLOPT_TIMEOUT => $opts['timeout'] ?? 8,
            CURLOPT_FOLLOWLOCATION => $opts['follow'] ?? false,
            CURLOPT_MAXREDIRS => 3,
            CURLOPT_HTTPHEADER => $h,
            CURLOPT_USERAGENT => $opts['ua'] ?? 'BetterAnime/php',
            CURLOPT_ENCODING => '',
            CURLOPT_PROTOCOLS => CURLPROTO_HTTPS | CURLPROTO_HTTP,
        ]);
        if (isset($opts['body'])) {
            curl_setopt($ch, CURLOPT_POSTFIELDS, $opts['body']);
        }
        $body = curl_exec($ch);
        $status = (int) curl_getinfo($ch, CURLINFO_RESPONSE_CODE);
        $err = curl_error($ch);
        curl_close($ch);
        if ($body === false) {
            return ['status' => 0, 'body' => '', 'error' => $err ?: 'falha de conexão'];
        }
        return ['status' => $status, 'body' => (string) $body, 'error' => ''];
    }

    public static function get(string $url, array $opts = []): array
    {
        return self::request('GET', $url, $opts);
    }

    public static function json(string $method, string $url, ?array $payload = null, array $opts = []): array
    {
        $opts['headers'] = ($opts['headers'] ?? []) + ['Accept' => 'application/json'];
        if ($payload !== null) {
            $opts['headers']['Content-Type'] = 'application/json';
            $opts['body'] = json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        }
        $r = self::request($method, $url, $opts);
        $r['json'] = json_decode($r['body'], true);
        return $r;
    }
}
