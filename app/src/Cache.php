<?php
declare(strict_types=1);

namespace BA;

/** Cache em arquivos (storage/cache). Serve para guardar respostas da API de catálogo. */
final class Cache
{
    private static function path(string $key): string
    {
        $h = sha1($key);
        return BA_STORAGE . '/cache/' . substr($h, 0, 2) . '/' . $h . '.cache';
    }

    /** Devolve [valor, idade em segundos] ou null. */
    public static function read(string $key): ?array
    {
        $f = self::path($key);
        $raw = @file_get_contents($f);
        if ($raw === false) {
            return null;
        }
        $data = @unserialize($raw, ['allowed_classes' => false]);
        if (!is_array($data) || !array_key_exists('v', $data)) {
            return null;
        }
        return [$data['v'], time() - (int) $data['t']];
    }

    public static function get(string $key, int $ttl): mixed
    {
        $r = self::read($key);
        return $r !== null && $r[1] < $ttl ? $r[0] : null;
    }

    public static function put(string $key, mixed $value): void
    {
        $f = self::path($key);
        @mkdir(dirname($f), 0750, true);
        $tmp = $f . '.' . getmypid() . '.tmp';
        if (@file_put_contents($tmp, serialize(['t' => time(), 'v' => $value]), LOCK_EX) !== false) {
            @rename($tmp, $f);
        }
    }

    public static function forget(string $key): void
    {
        @unlink(self::path($key));
    }

    /** Busca no cache; se não tiver (ou estiver velho), calcula e guarda. */
    public static function remember(string $key, int $ttl, callable $fn): mixed
    {
        $hit = self::get($key, $ttl);
        if ($hit !== null) {
            return $hit;
        }
        $v = $fn();
        if ($v !== null) {
            self::put($key, $v);
        }
        return $v;
    }

    /** Apaga arquivos de cache com mais de $maxAge segundos (cron). */
    public static function prune(int $maxAge = 86400 * 3): int
    {
        $n = 0;
        $dir = BA_STORAGE . '/cache';
        foreach (glob($dir . '/*/*.cache') ?: [] as $f) {
            if (filemtime($f) < time() - $maxAge && @unlink($f)) {
                $n++;
            }
        }
        return $n;
    }
}
