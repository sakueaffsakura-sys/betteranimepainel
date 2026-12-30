<?php
declare(strict_types=1);

namespace BA;

/** Tarefas automáticas (rodar a cada 5 minutos pelo cron do cPanel). */
final class Cron
{
    private static function mark(string $task, string $result): void
    {
        Db::exec('REPLACE INTO cron_runs (task, ran_at, result) VALUES (:t, UTC_TIMESTAMP(), :r)', ['t' => $task, 'r' => mb_substr($result, 0, 500)]);
    }

    private static function lastRun(string $task): int
    {
        $r = Db::value('SELECT ran_at FROM cron_runs WHERE task = :t', ['t' => $task]);
        return $r ? (int) strtotime($r . ' UTC') : 0;
    }

    public static function run(): array
    {
        $lock = fopen(BA_STORAGE . '/cron.lock', 'c');
        if (!$lock || !flock($lock, LOCK_EX | LOCK_NB)) {
            return ['ok' => false, 'msg' => 'já está rodando'];
        }
        @set_time_limit(110);
        $started = time();
        $out = [];

        // Salas sem o dono há 12 h
        $n = Rooms::cleanup();
        self::mark('salas', "$n sala(s) fechada(s)");
        $out[] = "salas: $n";

        // pCloud: pastas automáticas, as mais antigas primeiro, até ~60 s
        $done = 0;
        $added = 0;
        foreach (Db::all('SELECT * FROM pcloud_folders WHERE auto = 1 ORDER BY last_sync IS NOT NULL, last_sync ASC LIMIT 40') as $f) {
            if (time() - $started > 60) {
                break;
            }
            try {
                $r = Pcloud::syncFolder($f);
            } catch (\Throwable $e) {
                $r = ['added' => 0, 'result' => 'erro: ' . $e->getMessage()];
            }
            Db::update('pcloud_folders', ['last_sync' => now_utc(), 'last_added' => $r['added'], 'last_result' => mb_substr($r['result'], 0, 500)], 'id = :id', ['id' => $f['id']]);
            $done++;
            $added += $r['added'];
        }
        self::mark('pcloud', "$done pasta(s), $added episódio(s) novo(s)");
        $out[] = "pcloud: $added novos";

        // Uma vez por hora: aviso de VIP acabando e limpeza
        if (time() - self::lastRun('limpeza') > 3300) {
            $users = Db::all("SELECT id, vip_until FROM users WHERE vip_until BETWEEN UTC_TIMESTAMP() + INTERVAL 2 DAY AND UTC_TIMESTAMP() + INTERVAL 3 DAY
                AND id NOT IN (SELECT user_id FROM notifications WHERE kind = 'vip_fim' AND user_id IS NOT NULL AND created_at > UTC_TIMESTAMP() - INTERVAL 5 DAY)");
            foreach ($users as $u) {
                Notify::send((int) $u['id'], 'Seu VIP está acabando', 'Seu VIP vai até ' . local_time($u['vip_until'], 'd/m/Y') . '. Renove para continuar sem anúncios.', 'vip_fim', url('/vip'));
            }
            $tokens = Db::exec('DELETE FROM user_tokens WHERE expires_at < UTC_TIMESTAMP()');
            Db::exec('DELETE FROM rate_limits WHERE reset_at < UTC_TIMESTAMP()');
            Db::exec('DELETE FROM watch_room_members WHERE seen_at < UTC_TIMESTAMP() - INTERVAL 1 DAY');
            $files = Cache::prune();
            foreach (glob(BA_STORAGE . '/sessions/sess_*') ?: [] as $s) {
                if (filemtime($s) < time() - 86400 * 3) {
                    @unlink($s);
                }
            }
            self::mark('limpeza', count($users) . " aviso(s) de VIP, $tokens token(s), $files arquivo(s) de cache");
            $out[] = 'limpeza';
        }
        flock($lock, LOCK_UN);
        fclose($lock);
        return ['ok' => true, 'msg' => implode(' · ', $out)];
    }
}
