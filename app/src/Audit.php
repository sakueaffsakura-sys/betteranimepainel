<?php
declare(strict_types=1);

namespace BA;

/** Registro do que a equipe fez no painel. */
final class Audit
{
    public static function log(string $action, string $target = '', array $details = []): void
    {
        $u = Auth::user();
        try {
            Db::insert('admin_audit', [
                'actor' => $u['id'] ?? null,
                'actor_email' => $u['email'] ?? '',
                'action' => substr($action, 0, 60),
                'target' => mb_substr($target, 0, 255),
                'details' => $details ? json_encode($details, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) : null,
                'ip' => client_ip(),
            ]);
        } catch (\Throwable $e) {
            error_log('[BA] audit: ' . $e->getMessage());
        }
    }
}
