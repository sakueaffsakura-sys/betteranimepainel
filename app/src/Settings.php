<?php
declare(strict_types=1);

namespace BA;

/** Configurações editadas no painel (tabela settings), com valores padrão. */
final class Settings
{
    private static ?array $cache = null;

    /** Valores padrão (também servem de lista do que existe). */
    public const DEFAULTS = [
        // Site
        'site_name' => 'Better Anime',
        'site_description' => 'Assista animes online em HD, dublados e legendados, no Better Anime.',
        'site_logo_url' => '',
        'site_bg' => 'listras',            // listras | natal | URL de imagem
        'site_bg_dim' => 80,
        'site_color' => 'padrao',          // padrao | natal | roxo | verde
        'site_snow' => false,
        'site_snow_amount' => 40,
        'site_popup' => true,              // aviso "O Better Anime está na Play Store"
        'site_popup_text' => 'O Better Anime está na Play Store! Baixe já nosso app.',
        'maintenance' => false,
        'maintenance_message' => 'Estamos fazendo uma manutenção rápida. Volte em alguns minutos.',
        'registrations_open' => true,
        'comments_open' => true,
        'rooms_open' => true,
        'contact_email' => '',
        'link_discord' => '',
        'link_instagram' => '',
        'link_facebook' => '',
        'link_twitter' => '',
        'link_tiktok' => '',
        'play_store_url' => 'https://play.google.com/store/apps/details?id=com.betteranime.ofc.com',
        'home_sections' => ['continue', 'hero', 'calendar', 'rooms', 'carousels'],
        // Catálogo
        'catalog_api' => 'https://api.animefire.one',
        'catalog_video_hosts' => ['akumast.net'],
        'manual_release_days' => 30,
        'pcloud_proxy' => true,            // repassa os vídeos HLS do pCloud pelo site (gasta tráfego da hospedagem)
        // VIP
        'vip_enabled' => true,
        'vip_title' => 'Deixe-se levar pelo anime',
        'vip_subtitle' => 'Todos os planos incluem o catálogo completo do Better Anime, sem anúncios e com episódios novos logo após a exibição no Japão.',
        'vip_accent' => '#3D7BFF',
        'vip_bg_url' => '',
        'vip_trial_days' => 3,
        'vip_terms' => 'Pagamento único pelo Mercado Pago (Pix, cartão ou boleto). O VIP fica ativo pelo período do plano e não renova sozinho: você renova quando quiser.',
        'vip_message' => 'Sua conta agora é VIP! Aproveite sem anúncios.',
        'vip_plans' => [
            ['id' => 'mensal', 'name' => 'Mensal', 'days' => 30, 'price' => 12.00, 'highlight' => false, 'perks' => ['Sem anúncios', 'Catálogo completo', 'Assistir em até 4 telas']],
            ['id' => 'anual', 'name' => 'Anual', 'days' => 365, 'price' => 119.00, 'highlight' => true, 'perks' => ['Sem anúncios', 'Catálogo completo', '2 meses grátis']],
        ],
        'mp_sandbox' => false,
        // App (Android/TV/iOS)
        'app_latest_version' => 0,
        'app_update_required' => false,
        'app_update_notice' => '',
        'app_apk_url' => '',
        'unity_game_id' => '',
        'unity_ad_unit' => '',
        'unity_banner_unit' => '',
        'unity_test_mode' => false,
        'ad_every_episodes' => 5,
        'help_more_every' => 3,
        // E-mail
        'mail_from' => '',
        'mail_from_name' => 'Better Anime',
        'smtp_host' => '',
        'smtp_port' => 465,
        'smtp_user' => '',
        'smtp_secure' => 'ssl',
    ];

    /** Chaves que nunca saem do servidor e ficam criptografadas no banco. */
    public const SECRETS = ['mp_access_token', 'mp_webhook_secret', 'tmdb_key', 'smtp_pass', 'cron_token'];

    /** Chaves que o app e o site podem ler (sem login). */
    public const PUBLIC = [
        'site_name', 'site_logo_url', 'site_bg', 'site_bg_dim', 'site_color', 'site_snow', 'site_snow_amount', 'maintenance',
        'maintenance_message', 'link_discord', 'link_instagram', 'link_facebook', 'link_twitter', 'link_tiktok', 'play_store_url',
        'vip_enabled', 'vip_plans', 'vip_title', 'vip_subtitle', 'vip_accent', 'vip_trial_days', 'app_latest_version',
        'app_update_required', 'app_update_notice', 'app_apk_url', 'unity_game_id', 'unity_ad_unit', 'unity_banner_unit',
        'unity_test_mode', 'ad_every_episodes', 'help_more_every',
    ];

    private static function load(): array
    {
        if (self::$cache !== null) {
            return self::$cache;
        }
        $file = BA_STORAGE . '/cache/settings.php';
        if (is_file($file)) {
            $data = @include $file;
            if (is_array($data)) {
                return self::$cache = $data;
            }
        }
        $data = [];
        try {
            foreach (Db::all('SELECT name, value, secret FROM settings') as $r) {
                $data[$r['name']] = ['v' => $r['value'], 's' => (int) $r['secret']];
            }
        } catch (\Throwable $e) {
            error_log('[BA] settings: ' . $e->getMessage());
            return self::$cache = [];
        }
        @mkdir(dirname($file), 0750, true);
        @file_put_contents($file . '.tmp', '<?php return ' . var_export($data, true) . ';', LOCK_EX);
        @rename($file . '.tmp', $file);
        return self::$cache = $data;
    }

    public static function get(string $name, mixed $default = null): mixed
    {
        $all = self::load();
        if (!isset($all[$name])) {
            return $default ?? (self::DEFAULTS[$name] ?? null);
        }
        if ($all[$name]['s']) {
            return Crypto::decrypt((string) $all[$name]['v']);
        }
        $v = json_decode((string) $all[$name]['v'], true);
        return json_last_error() === JSON_ERROR_NONE ? $v : $all[$name]['v'];
    }

    public static function has(string $name): bool
    {
        $all = self::load();
        return isset($all[$name]) && (string) $all[$name]['v'] !== '';
    }

    public static function set(string $name, mixed $value): void
    {
        $secret = in_array($name, self::SECRETS, true);
        $stored = $secret ? Crypto::encrypt((string) $value) : json_encode($value, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        Db::exec('INSERT INTO settings (name, value, secret) VALUES (:n, :v, :s) ON DUPLICATE KEY UPDATE value = VALUES(value), secret = VALUES(secret)', ['n' => $name, 'v' => $stored, 's' => $secret ? 1 : 0]);
        self::flush();
    }

    public static function flush(): void
    {
        self::$cache = null;
        @unlink(BA_STORAGE . '/cache/settings.php');
    }

    public static function publicValues(): array
    {
        $out = [];
        foreach (self::PUBLIC as $k) {
            $out[$k] = self::get($k);
        }
        return $out;
    }
}
