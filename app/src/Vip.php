<?php
declare(strict_types=1);

namespace BA;

/** VIP: dar dias, teste grátis, códigos e planos. */
final class Vip
{
    public static function plans(): array
    {
        $out = [];
        foreach ((array) Settings::get('vip_plans') as $p) {
            if (!is_array($p) || empty($p['id']) || (float) ($p['price'] ?? 0) <= 0 || (int) ($p['days'] ?? 0) <= 0) {
                continue;
            }
            $out[(string) $p['id']] = [
                'id' => (string) $p['id'],
                'name' => (string) ($p['name'] ?? $p['id']),
                'days' => (int) $p['days'],
                'price' => round((float) $p['price'], 2),
                'highlight' => !empty($p['highlight']),
                'perks' => array_values(array_filter((array) ($p['perks'] ?? []), 'is_string')),
            ];
        }
        return $out;
    }

    /** Soma dias ao VIP (a partir de hoje ou do fim do VIP atual). */
    public static function grant(int $userId, int $days, string $source, string $plan = '', float $amount = 0, ?int $by = null): string
    {
        return Db::tx(static function () use ($userId, $days, $source, $plan, $amount, $by): string {
            $u = Db::one('SELECT id, vip_until, referred_by FROM users WHERE id = :id FOR UPDATE', ['id' => $userId]);
            if (!$u) {
                throw new \RuntimeException('Conta não encontrada.');
            }
            $start = max(time(), $u['vip_until'] ? (int) strtotime($u['vip_until'] . ' UTC') : 0);
            $until = gmdate('Y-m-d H:i:s', $start + $days * 86400);
            Db::exec('UPDATE users SET vip_until = :v WHERE id = :id', ['v' => $until, 'id' => $userId]);
            $partner = null;
            $commission = 0.0;
            if ($amount > 0 && $u['referred_by']) {
                $p = Db::one('SELECT id, commission_pct FROM referral_partners WHERE id = :p AND active = 1', ['p' => $u['referred_by']]);
                if ($p) {
                    $partner = (int) $p['id'];
                    $commission = round($amount * (float) $p['commission_pct'] / 100, 2);
                }
            }
            Db::insert('vip_events', ['user_id' => $userId, 'source' => $source, 'plan' => $plan, 'days' => $days, 'amount' => $amount, 'partner_id' => $partner, 'commission' => $commission, 'created_by' => $by]);
            Notify::send($userId, 'VIP ativado', (string) Settings::get('vip_message') . ' Válido até ' . local_time($until, 'd/m/Y') . '.', 'vip', url('/vip'));
            return $until;
        });
    }

    public static function startTrial(array $u): array
    {
        $days = (int) Settings::get('vip_trial_days');
        if ($days <= 0) {
            return ['ok' => false, 'error' => 'O teste grátis está desligado no momento.'];
        }
        if ($u['trial_used_at'] || (int) Db::value('SELECT COUNT(*) FROM vip_events WHERE user_id = :u', ['u' => $u['id']]) > 0) {
            return ['ok' => false, 'error' => 'Esta conta já usou o teste grátis ou já foi VIP.'];
        }
        Db::exec('UPDATE users SET trial_used_at = UTC_TIMESTAMP() WHERE id = :u AND trial_used_at IS NULL', ['u' => $u['id']]);
        $until = self::grant((int) $u['id'], $days, 'teste', 'teste');
        return ['ok' => true, 'until' => $until];
    }

    public static function redeem(array $u, string $code): array
    {
        $code = strtoupper(preg_replace('/\s+/', '', $code) ?? '');
        if (!RateLimit::hit('vipcode:' . $u['id'], 6, 3600)) {
            return ['ok' => false, 'error' => 'Muitas tentativas. Tente de novo daqui a 1 hora.'];
        }
        if ($code === '' || strlen($code) > 40) {
            return ['ok' => false, 'error' => 'Digite o código.'];
        }
        return Db::tx(static function () use ($u, $code): array {
            $c = Db::one('SELECT * FROM vip_codes WHERE code = :c FOR UPDATE', ['c' => $code]);
            if (!$c || !$c['active'] || ($c['expires_at'] && strtotime($c['expires_at'] . ' UTC') < time()) || (int) $c['uses'] >= (int) $c['max_uses']) {
                return ['ok' => false, 'error' => 'Código inválido, vencido ou já usado.'];
            }
            if (Db::value('SELECT 1 FROM vip_code_uses WHERE code_id = :c AND user_id = :u', ['c' => $c['id'], 'u' => $u['id']])) {
                return ['ok' => false, 'error' => 'Você já usou este código.'];
            }
            Db::insert('vip_code_uses', ['code_id' => $c['id'], 'user_id' => $u['id']]);
            Db::exec('UPDATE vip_codes SET uses = uses + 1 WHERE id = :id', ['id' => $c['id']]);
            $until = self::grant((int) $u['id'], (int) $c['days'], 'codigo', $code);
            return ['ok' => true, 'until' => $until, 'days' => (int) $c['days']];
        });
    }
}
