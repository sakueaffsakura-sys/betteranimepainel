<?php
declare(strict_types=1);

namespace BA;

/** Palavras proibidas (painel) trocadas por ***. */
final class Moderation
{
    public static function words(): array
    {
        return Cache::remember('badwords', 300, static fn() => array_column(Db::all('SELECT word FROM bad_words'), 'word')) ?: [];
    }

    public static function clean(string $text): string
    {
        foreach (self::words() as $w) {
            $w = trim((string) $w);
            if ($w === '') {
                continue;
            }
            $text = (string) preg_replace('/(?<![\p{L}\p{N}])' . preg_quote($w, '/') . '(?![\p{L}\p{N}])/iu', str_repeat('*', max(3, mb_strlen($w))), $text);
        }
        return $text;
    }

    /** Texto de usuário: sem tags, sem espaços sobrando, no tamanho máximo. */
    public static function text(string $s, int $max): string
    {
        $s = strip_tags($s);
        $s = (string) preg_replace("/[\x{0000}-\x{0008}\x{000B}\x{000C}\x{000E}-\x{001F}\x{200B}-\x{200F}\x{202A}-\x{202E}]/u", '', $s);
        $s = (string) preg_replace("/\n{3,}/", "\n\n", str_replace("\r", '', $s));
        return mb_substr(trim($s), 0, $max);
    }
}
