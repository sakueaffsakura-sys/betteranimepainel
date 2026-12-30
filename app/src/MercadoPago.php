<?php
declare(strict_types=1);

namespace BA;

/**
 * Mercado Pago (Checkout Pro): cria o pagamento, confere no retorno e no aviso (webhook) e ativa o VIP uma vez só.
 * A chave (Access Token) é colocada no painel e fica criptografada no banco.
 */
final class MercadoPago
{
    private const API = 'https://api.mercadopago.com';

    public static function configured(): bool
    {
        return Settings::has('mp_access_token');
    }

    private static function token(): string
    {
        return trim((string) Settings::get('mp_access_token', ''));
    }

    /** Link de pagamento do plano. */
    public static function checkout(array $u, array $plan): array
    {
        if (!self::configured()) {
            return ['ok' => false, 'error' => 'Pagamentos ainda não configurados.'];
        }
        $ref = 'u' . $u['id'] . ':' . $plan['id'] . ':' . random_code(10);
        $payload = [
            'items' => [[
                'id' => 'vip-' . $plan['id'],
                'title' => 'Better Anime VIP — ' . $plan['name'],
                'description' => $plan['days'] . ' dias de VIP',
                'quantity' => 1,
                'currency_id' => 'BRL',
                'unit_price' => (float) $plan['price'],
            ]],
            'payer' => ['email' => $u['email'], 'name' => $u['name']],
            'external_reference' => $ref,
            'statement_descriptor' => 'BETTERANIME',
            'notification_url' => abs_url('/api/mp/webhook'),
            'back_urls' => [
                'success' => abs_url('/vip/retorno'),
                'pending' => abs_url('/vip/retorno'),
                'failure' => abs_url('/vip', ['pagamento' => 'falhou']),
            ],
            'auto_return' => 'approved',
            'expires' => true,
            'expiration_date_to' => gmdate('Y-m-d\TH:i:s.000\Z', time() + 86400 * 3),
        ];
        $r = Http::json('POST', self::API . '/checkout/preferences', $payload, [
            'headers' => ['Authorization' => 'Bearer ' . self::token(), 'X-Idempotency-Key' => $ref],
            'timeout' => 12,
        ]);
        $j = $r['json'] ?? null;
        $link = Settings::get('mp_sandbox') ? ($j['sandbox_init_point'] ?? null) : ($j['init_point'] ?? null);
        if (!in_array($r['status'], [200, 201], true) || !$link) {
            error_log('[BA] mp checkout ' . $r['status'] . ': ' . substr($r['body'], 0, 400));
            return ['ok' => false, 'error' => 'O Mercado Pago não respondeu agora. Tente de novo em instantes.'];
        }
        return ['ok' => true, 'url' => $link];
    }

    /** Lê o pagamento no Mercado Pago e ativa o VIP se estiver aprovado (pode ser chamado várias vezes). */
    public static function process(string $paymentId): array
    {
        if (!preg_match('/^\d{1,30}$/', $paymentId)) {
            return ['ok' => false, 'status' => 'invalido'];
        }
        $r = Http::json('GET', self::API . '/v1/payments/' . $paymentId, null, ['headers' => ['Authorization' => 'Bearer ' . self::token()], 'timeout' => 10]);
        $p = $r['json'] ?? null;
        if ($r['status'] !== 200 || !is_array($p)) {
            return ['ok' => false, 'status' => 'nao_encontrado'];
        }
        if (!preg_match('/^u(\d+):([A-Za-z0-9_-]{1,30}):/', (string) ($p['external_reference'] ?? ''), $m)) {
            return ['ok' => false, 'status' => 'outro'];
        }
        $userId = (int) $m[1];
        $planId = $m[2];
        $plan = Vip::plans()[$planId] ?? null;
        $status = (string) ($p['status'] ?? 'pending');
        $amount = (float) ($p['transaction_amount'] ?? 0);
        Db::exec('INSERT INTO mp_payments (mp_id, user_id, plan_id, days, amount, status) VALUES (:id, :u, :p, :d, :a, :s)
                  ON DUPLICATE KEY UPDATE status = VALUES(status), amount = VALUES(amount)', [
            'id' => $paymentId, 'u' => $userId, 'p' => $planId, 'd' => $plan['days'] ?? 0, 'a' => $amount, 's' => $status,
        ]);
        if ($status !== 'approved' || ($p['currency_id'] ?? 'BRL') !== 'BRL') {
            return ['ok' => true, 'status' => $status, 'user_id' => $userId];
        }
        if (!$plan || $amount + 0.009 < $plan['price']) {
            error_log("[BA] mp: valor $amount não bate com o plano $planId");
            return ['ok' => false, 'status' => 'valor_diferente', 'user_id' => $userId];
        }
        // Marca como aplicado antes de dar os dias (dois avisos ao mesmo tempo não dão VIP em dobro).
        $claimed = Db::exec('UPDATE mp_payments SET applied = 1 WHERE mp_id = :id AND applied = 0', ['id' => $paymentId]);
        if ($claimed === 1) {
            Vip::grant($userId, $plan['days'], 'mercadopago', $plan['id'], $amount);
        }
        return ['ok' => true, 'status' => 'approved', 'user_id' => $userId, 'applied_now' => $claimed === 1];
    }

    /** Confere a assinatura do aviso (x-signature), se a chave secreta do webhook estiver no painel. */
    public static function validSignature(string $dataId): bool
    {
        $secret = (string) Settings::get('mp_webhook_secret', '');
        if ($secret === '') {
            return true; // sem chave: o pagamento é conferido direto na API do Mercado Pago de qualquer jeito
        }
        $sig = (string) ($_SERVER['HTTP_X_SIGNATURE'] ?? '');
        $req = (string) ($_SERVER['HTTP_X_REQUEST_ID'] ?? '');
        $parts = [];
        foreach (explode(',', $sig) as $kv) {
            [$k, $v] = array_pad(explode('=', trim($kv), 2), 2, '');
            $parts[$k] = $v;
        }
        if (empty($parts['ts']) || empty($parts['v1'])) {
            return false;
        }
        $manifest = 'id:' . strtolower($dataId) . ';request-id:' . $req . ';ts:' . $parts['ts'] . ';';
        return hash_equals(hash_hmac('sha256', $manifest, $secret), $parts['v1']);
    }
}
