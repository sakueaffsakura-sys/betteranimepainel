<?php
declare(strict_types=1);

namespace BA;

/** Monta as páginas com os arquivos de app/views. */
final class View
{
    private static array $shared = [];
    private static bool $layoutReady = false;

    public static function share(string $key, mixed $value): void
    {
        self::$shared[$key] = $value;
    }

    public static function shared(string $key, mixed $default = null): mixed
    {
        return self::$shared[$key] ?? $default;
    }

    public static function markReady(): void
    {
        self::$layoutReady = true;
    }

    public static function canRenderLayout(): bool
    {
        return self::$layoutReady;
    }

    public static function partial(string $name, array $data = []): string
    {
        $file = BA_APP . '/views/' . $name . '.php';
        if (!is_file($file)) {
            throw new \RuntimeException("Tela não encontrada: $name");
        }
        extract(self::$shared, EXTR_SKIP);
        extract($data, EXTR_OVERWRITE);
        ob_start();
        try {
            include $file;
        } catch (\Throwable $e) {
            ob_end_clean();
            throw $e;
        }
        return (string) ob_get_clean();
    }

    /**
     * Página completa: $meta pode ter title, description, image, layout ('layout' | 'admin/layout' | 'bare'),
     * canonical, noindex, body_class.
     */
    public static function render(string $name, array $data = [], string|array $meta = []): string
    {
        if (is_string($meta)) {
            $meta = ['title' => $meta];
        }
        $content = self::partial($name, $data);
        $layout = $meta['layout'] ?? 'layout';
        if ($layout === 'bare') {
            return $content;
        }
        return self::partial($layout, ['content' => $content, 'meta' => $meta] + $data);
    }

    public static function show(string $name, array $data = [], string|array $meta = []): never
    {
        header('Content-Type: text/html; charset=utf-8');
        echo self::render($name, $data, $meta);
        exit;
    }
}
