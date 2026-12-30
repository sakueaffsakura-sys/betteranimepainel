<?php
declare(strict_types=1);

/*
 * Tarefas automáticas do Better Anime. No cPanel → Trabalhos Cron, a cada 5 minutos:
 *   php /home/SEU_USUARIO/public_html/cron.php
 * (ou pelo endereço com o token, mostrado no painel em Sistema e backup)
 */

require_once __DIR__ . '/app/bootstrap.php';

if (PHP_SAPI !== 'cli') {
    $token = (string) ($_GET['token'] ?? '');
    $real = (string) BA\Settings::get('cron_token', '');
    if ($real === '' || !hash_equals($real, $token)) {
        http_response_code(403);
        exit('token inválido');
    }
    header('Content-Type: text/plain; charset=utf-8');
}
$r = BA\Cron::run();
echo ($r['ok'] ? 'ok: ' : 'pulado: ') . $r['msg'] . "\n";
