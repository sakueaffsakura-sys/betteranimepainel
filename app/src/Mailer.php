<?php
declare(strict_types=1);

namespace BA;

/** E-mails (troca de senha, avisos). Usa SMTP se configurado no painel; senão, o mail() da hospedagem. */
final class Mailer
{
    public static function send(string $to, string $subject, string $html, string $text = ''): bool
    {
        $from = (string) (Settings::get('mail_from') ?: Env::get('MAIL_FROM', ''));
        if ($from === '') {
            $host = parse_url(base_url(), PHP_URL_HOST) ?: 'localhost';
            $from = 'nao-responda@' . preg_replace('/^www\./', '', (string) $host);
        }
        $name = (string) Settings::get('mail_from_name', 'Better Anime');
        $text = $text !== '' ? $text : trim(html_entity_decode(strip_tags(str_replace(['<br>', '</p>'], "\n", $html)), ENT_QUOTES, 'UTF-8'));
        $boundary = 'ba' . bin2hex(random_bytes(8));
        $encodedSubject = '=?UTF-8?B?' . base64_encode($subject) . '?=';
        $headers = [
            'From' => '=?UTF-8?B?' . base64_encode($name) . "?= <$from>",
            'Reply-To' => $from,
            'MIME-Version' => '1.0',
            'Content-Type' => "multipart/alternative; boundary=\"$boundary\"",
            'X-Mailer' => 'BetterAnime',
        ];
        $body = "--$boundary\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n" . chunk_split(base64_encode($text))
            . "--$boundary\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n" . chunk_split(base64_encode($html))
            . "--$boundary--\r\n";
        $smtp = (string) Settings::get('smtp_host', '');
        if ($smtp !== '') {
            return self::smtp($smtp, (int) Settings::get('smtp_port', 465), (string) Settings::get('smtp_secure', 'ssl'), (string) Settings::get('smtp_user', ''), (string) Settings::get('smtp_pass', ''), $from, $to, $encodedSubject, $headers, $body);
        }
        $h = '';
        foreach ($headers as $k => $v) {
            $h .= "$k: $v\r\n";
        }
        return @mail($to, $encodedSubject, $body, $h, '-f' . $from);
    }

    private static function smtp(string $host, int $port, string $secure, string $user, string $pass, string $from, string $to, string $subject, array $headers, string $body): bool
    {
        $remote = ($secure === 'ssl' ? 'ssl://' : 'tcp://') . $host . ':' . $port;
        $fp = @stream_socket_client($remote, $errno, $errstr, 10);
        if (!$fp) {
            error_log("[BA] smtp: $errstr");
            return false;
        }
        stream_set_timeout($fp, 10);
        $read = static function () use ($fp): string {
            $out = '';
            while (($line = fgets($fp, 515)) !== false) {
                $out .= $line;
                if (isset($line[3]) && $line[3] === ' ') {
                    break;
                }
            }
            return $out;
        };
        $cmd = static function (string $c, array $ok) use ($fp, $read): bool {
            fwrite($fp, $c . "\r\n");
            $r = $read();
            return in_array((int) substr($r, 0, 3), $ok, true);
        };
        $read();
        $ehlo = 'EHLO ' . (parse_url(base_url(), PHP_URL_HOST) ?: 'localhost');
        if (!$cmd($ehlo, [250])) {
            fclose($fp);
            return false;
        }
        if ($secure === 'tls') {
            if (!$cmd('STARTTLS', [220]) || !stream_socket_enable_crypto($fp, true, STREAM_CRYPTO_METHOD_TLS_CLIENT) || !$cmd($ehlo, [250])) {
                fclose($fp);
                return false;
            }
        }
        if ($user !== '' && (!$cmd('AUTH LOGIN', [334]) || !$cmd(base64_encode($user), [334]) || !$cmd(base64_encode($pass), [235]))) {
            fclose($fp);
            error_log('[BA] smtp: login recusado');
            return false;
        }
        $ok = $cmd("MAIL FROM:<$from>", [250]) && $cmd("RCPT TO:<$to>", [250, 251]) && $cmd('DATA', [354]);
        if ($ok) {
            $h = "To: <$to>\r\nSubject: $subject\r\nDate: " . date('r') . "\r\n";
            foreach ($headers as $k => $v) {
                $h .= "$k: $v\r\n";
            }
            $data = str_replace("\n.", "\n..", $h . "\r\n" . $body);
            $ok = $cmd($data . "\r\n.", [250]);
        }
        $cmd('QUIT', [221]);
        fclose($fp);
        return $ok;
    }

    /** Modelo dos e-mails do site. */
    public static function template(string $title, string $paragraph, string $buttonText = '', string $buttonUrl = ''): string
    {
        $btn = $buttonText ? '<p style="margin:28px 0"><a href="' . e($buttonUrl) . '" style="background:#2f5bff;color:#fff;padding:12px 22px;border-radius:999px;text-decoration:none;font-weight:600">' . e($buttonText) . '</a></p>' : '';
        return '<div style="background:#15161f;padding:32px 16px;font-family:Roboto,Arial,sans-serif"><div style="max-width:520px;margin:auto;background:#1f2030;border-radius:16px;padding:28px;color:#e8e9f3">'
            . '<h1 style="font-size:20px;margin:0 0 12px">' . e($title) . '</h1><p style="line-height:1.6;color:#c4c6d6">' . $paragraph . '</p>' . $btn
            . '<p style="font-size:12px;color:#8a8ca0;margin-top:28px">Better Anime · ' . e(abs_url('/')) . '</p></div></div>';
    }
}
