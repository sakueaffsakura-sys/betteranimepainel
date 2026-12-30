<?php
declare(strict_types=1);

namespace BA;

/** Limite de tentativas por janela de tempo (guardado no banco). */
final class RateLimit
{
    /** true = pode; false = passou do limite. */
    public static function hit(string $bucket, int $max, int $windowSeconds): bool
    {
        $bucket = substr($bucket, 0, 120);
        $row = Db::one('SELECT hits, reset_at FROM rate_limits WHERE bucket = :b', ['b' => $bucket]);
        $now = time();
        if (!$row || strtotime($row['reset_at'] . ' UTC') <= $now) {
            Db::exec('REPLACE INTO rate_limits (bucket, hits, reset_at) VALUES (:b, 1, :r)', ['b' => $bucket, 'r' => gmdate('Y-m-d H:i:s', $now + $windowSeconds)]);
            return true;
        }
        if ((int) $row['hits'] >= $max) {
            return false;
        }
        Db::exec('UPDATE rate_limits SET hits = hits + 1 WHERE bucket = :b', ['b' => $bucket]);
        return true;
    }

    public static function clear(string $bucket): void
    {
        Db::exec('DELETE FROM rate_limits WHERE bucket = :b', ['b' => substr($bucket, 0, 120)]);
    }

    public static function waitSeconds(string $bucket): int
    {
        $r = Db::value('SELECT reset_at FROM rate_limits WHERE bucket = :b', ['b' => substr($bucket, 0, 120)]);
        return $r ? max(0, strtotime($r . ' UTC') - time()) : 0;
    }
}
