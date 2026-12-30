<?php
declare(strict_types=1);

namespace BA;

/** Criptografa as chaves secretas guardadas no banco (Mercado Pago, TMDB, SMTP) com a APP_KEY do .env. */
final class Crypto
{
    private static function key(): string
    {
        $k = (string) Env::get('APP_KEY', '');
        if (strlen($k) < 32) {
            throw new \RuntimeException('APP_KEY do .env está vazia ou curta. Rode o instalador ou gere uma chave de 64 letras.');
        }
        return hash('sha256', $k, true);
    }

    public static function encrypt(string $plain): string
    {
        if ($plain === '') {
            return '';
        }
        if (function_exists('sodium_crypto_secretbox')) {
            $nonce = random_bytes(SODIUM_CRYPTO_SECRETBOX_NONCEBYTES);
            return 's1:' . base64_encode($nonce . sodium_crypto_secretbox($plain, $nonce, self::key()));
        }
        $iv = random_bytes(12);
        $tag = '';
        $c = openssl_encrypt($plain, 'aes-256-gcm', self::key(), OPENSSL_RAW_DATA, $iv, $tag);
        return 'o1:' . base64_encode($iv . $tag . $c);
    }

    public static function decrypt(string $blob): string
    {
        if ($blob === '') {
            return '';
        }
        $raw = base64_decode(substr($blob, 3), true);
        if ($raw === false) {
            return '';
        }
        if (str_starts_with($blob, 's1:') && function_exists('sodium_crypto_secretbox_open')) {
            $n = SODIUM_CRYPTO_SECRETBOX_NONCEBYTES;
            $p = sodium_crypto_secretbox_open(substr($raw, $n), substr($raw, 0, $n), self::key());
            return $p === false ? '' : $p;
        }
        if (str_starts_with($blob, 'o1:')) {
            $p = openssl_decrypt(substr($raw, 28), 'aes-256-gcm', self::key(), OPENSSL_RAW_DATA, substr($raw, 0, 12), substr($raw, 12, 16));
            return $p === false ? '' : $p;
        }
        return '';
    }
}
