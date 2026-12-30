<?php
declare(strict_types=1);

namespace BA;

/** Envio de imagens pelo painel e pelo perfil (fotos, banners, logo). */
final class Upload
{
    private const TYPES = ['image/jpeg' => 'jpg', 'image/png' => 'png', 'image/webp' => 'webp', 'image/gif' => 'gif'];

    /** Salva em /uploads/<pasta>/ e devolve o endereço público. */
    public static function image(array $file, string $folder, int $maxBytes = 5242880): array
    {
        if (($file['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK || !is_uploaded_file($file['tmp_name'] ?? '')) {
            return ['ok' => false, 'error' => match ($file['error'] ?? 4) {
                UPLOAD_ERR_INI_SIZE, UPLOAD_ERR_FORM_SIZE => 'Imagem grande demais.',
                UPLOAD_ERR_NO_FILE => 'Escolha uma imagem.',
                default => 'Não foi possível receber a imagem.',
            }];
        }
        if ((int) $file['size'] > $maxBytes) {
            return ['ok' => false, 'error' => 'Imagem grande demais (máximo ' . round($maxBytes / 1048576) . ' MB).'];
        }
        $type = (new \finfo(FILEINFO_MIME_TYPE))->file($file['tmp_name']) ?: '';
        if (!isset(self::TYPES[$type]) || @getimagesize($file['tmp_name']) === false) {
            return ['ok' => false, 'error' => 'Envie JPG, PNG, WEBP ou GIF.'];
        }
        $folder = preg_replace('/[^a-z0-9_-]/', '', strtolower($folder)) ?: 'geral';
        $dir = BA_ROOT . '/uploads/' . $folder . '/' . gmdate('Y-m');
        if (!is_dir($dir) && !@mkdir($dir, 0755, true)) {
            return ['ok' => false, 'error' => 'A pasta uploads não aceita arquivos. Confira a permissão (755) no cPanel.'];
        }
        $name = bin2hex(random_bytes(10)) . '.' . self::TYPES[$type];
        if (!move_uploaded_file($file['tmp_name'], $dir . '/' . $name)) {
            return ['ok' => false, 'error' => 'Não foi possível salvar a imagem.'];
        }
        @chmod($dir . '/' . $name, 0644);
        return ['ok' => true, 'url' => abs_url('uploads/' . $folder . '/' . gmdate('Y-m') . '/' . $name)];
    }
}
