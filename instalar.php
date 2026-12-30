<?php
declare(strict_types=1);

/*
 * Instalador do Better Anime: cria o .env, as tabelas e a conta do dono.
 * Só funciona enquanto o .env não existe. Depois de instalar, pode apagar este arquivo.
 */

$root = __DIR__;
if (is_file($root . '/.env')) {
    http_response_code(403);
    exit('O Better Anime já está instalado. Para instalar de novo, apague o arquivo .env (cuidado: isso não apaga o banco).');
}

$checks = [
    'PHP 8.1 ou mais novo' => PHP_VERSION_ID >= 80100,
    'Extensão pdo_mysql' => extension_loaded('pdo_mysql'),
    'Extensão curl' => extension_loaded('curl'),
    'Extensão mbstring' => extension_loaded('mbstring'),
    'Extensão openssl ou sodium' => extension_loaded('sodium') || extension_loaded('openssl'),
    'Extensão fileinfo' => extension_loaded('fileinfo'),
    'Pasta storage gravável' => is_writable($root . '/storage'),
    'Pasta uploads gravável' => is_writable($root . '/uploads'),
    'Pasta do site gravável (para criar o .env)' => is_writable($root),
];
$ok = !in_array(false, $checks, true);
$error = '';
$done = false;
$v = static fn(string $k, string $d = '') => htmlspecialchars((string) ($_POST[$k] ?? $d), ENT_QUOTES, 'UTF-8');
$https = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off') || (($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '') === 'https');
$guessUrl = ($https ? 'https' : 'http') . '://' . ($_SERVER['HTTP_HOST'] ?? 'localhost') . rtrim(str_replace('\\', '/', dirname($_SERVER['SCRIPT_NAME'] ?? '/')), '/');

if ($ok && ($_SERVER['REQUEST_METHOD'] ?? '') === 'POST') {
    $host = trim((string) $_POST['db_host']) ?: 'localhost';
    $name = trim((string) $_POST['db_name']);
    $user = trim((string) $_POST['db_user']);
    $pass = (string) $_POST['db_pass'];
    $url = rtrim(trim((string) $_POST['app_url']), '/');
    $tz = in_array($_POST['tz'] ?? '', DateTimeZone::listIdentifiers(), true) ? $_POST['tz'] : 'America/Sao_Paulo';
    $aName = trim((string) $_POST['admin_name']);
    $aMail = mb_strtolower(trim((string) $_POST['admin_email']));
    $aPass = (string) $_POST['admin_pass'];
    try {
        if ($name === '' || $user === '') {
            throw new RuntimeException('Preencha o nome do banco e o usuário.');
        }
        if (!preg_match('#^https?://[^\s]+$#', $url)) {
            throw new RuntimeException('Endereço do site inválido (ex.: https://betteranime.org).');
        }
        if ($aName === '' || !filter_var($aMail, FILTER_VALIDATE_EMAIL) || strlen($aPass) < 8) {
            throw new RuntimeException('Preencha o nome, um e-mail válido e uma senha de 8+ caracteres para a sua conta de dono.');
        }
        $pdo = new PDO("mysql:host=$host;dbname=$name;charset=utf8mb4", $user, $pass, [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]);
        $pdo->exec("SET NAMES utf8mb4, time_zone = '+00:00'");
        $sql = (string) file_get_contents($root . '/app/sql/schema.sql');
        $sql = preg_replace('/^\s*--.*$/m', '', $sql);
        foreach (array_filter(array_map('trim', explode(';', $sql))) as $stmt) {
            $pdo->exec($stmt);
        }
        $exists = $pdo->prepare('SELECT id FROM users WHERE email = ?');
        $exists->execute([$aMail]);
        $id = $exists->fetchColumn();
        if ($id) {
            $pdo->prepare('UPDATE users SET is_admin = 1, password_hash = ? WHERE id = ?')->execute([password_hash($aPass, PASSWORD_DEFAULT), $id]);
        } else {
            $pdo->prepare('INSERT INTO users (name, email, password_hash, is_admin, verified) VALUES (?, ?, ?, 1, 1)')->execute([$aName, $aMail, password_hash($aPass, PASSWORD_DEFAULT)]);
            $id = $pdo->lastInsertId();
            $pdo->prepare('INSERT INTO viewer_profiles (user_id, name) VALUES (?, ?)')->execute([$id, mb_substr($aName, 0, 30)]);
        }
        $q = static fn(string $s) => '"' . str_replace(['\\', '"'], ['\\\\', '\\"'], $s) . '"';
        $env = "# Criado pelo instalador em " . gmdate('Y-m-d H:i') . " UTC. Não compartilhe este arquivo.\n"
            . "APP_URL=$url\nAPP_DEBUG=false\nAPP_TIMEZONE=$tz\nAPP_KEY=" . bin2hex(random_bytes(32)) . "\n\n"
            . "DB_HOST=$host\nDB_PORT=3306\nDB_NAME=$name\nDB_USER=$user\nDB_PASS=" . $q($pass) . "\n\nTRUST_PROXY=false\n";
        if (file_put_contents($root . '/.env', $env, LOCK_EX) === false) {
            throw new RuntimeException('Não consegui criar o arquivo .env. Confira a permissão da pasta.');
        }
        @chmod($root . '/.env', 0600);
        $done = true;
    } catch (PDOException $e) {
        $error = 'O banco recusou: ' . $e->getMessage() . ' — confira o nome do banco, o usuário, a senha e se o usuário foi adicionado ao banco com TODOS OS PRIVILÉGIOS no cPanel.';
    } catch (Throwable $e) {
        $error = $e->getMessage();
    }
}
?><!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>Instalar Better Anime</title>
<link rel="stylesheet" href="assets/css/site.css"></head>
<body><main class="wrap auth" style="max-width:620px">
<div class="panel" style="padding:28px">
  <h1>Instalar o Better Anime</h1>
  <?php if ($done): ?>
    <p class="notice" style="margin-top:16px">Pronto! O site está instalado e a sua conta de dono foi criada.</p>
    <ol class="muted" style="line-height:1.8;margin-top:14px">
      <li><b>Apague o arquivo instalar.php</b> pelo Gerenciador de Arquivos do cPanel.</li>
      <li>Ligue o cron (cPanel → Trabalhos Cron, a cada 5 minutos): <code>php <?= htmlspecialchars($root) ?>/cron.php</code></li>
      <li>Entre com o seu e-mail e abra o <b>Painel</b> no menu da conta.</li>
    </ol>
    <p style="margin-top:20px"><a class="btn btn-primary" href="login">Entrar no site</a></p>
  <?php else: ?>
    <div class="stack" style="margin:16px 0">
      <?php foreach ($checks as $label => $pass): ?><p class="small"><?= $pass ? '✅' : '❌' ?> <?= htmlspecialchars($label) ?></p><?php endforeach; ?>
    </div>
    <?php if (!$ok): ?><p class="notice err">Arrume os itens com ❌ no cPanel (Selecionar versão do PHP / extensões; permissão 755 nas pastas) e recarregue.</p><?php endif; ?>
    <?php if ($error): ?><p class="notice err" style="margin-bottom:14px"><?= htmlspecialchars($error) ?></p><?php endif; ?>
    <?php if ($ok): ?>
    <form method="post" class="stack">
      <h2 style="font-size:18px">Banco de dados</h2>
      <p class="small muted">No cPanel → Bancos de dados MySQL: crie o banco, crie o usuário e adicione o usuário ao banco com todos os privilégios.</p>
      <label class="field"><span>Servidor</span><input name="db_host" value="<?= $v('db_host', 'localhost') ?>"></label>
      <label class="field"><span>Nome do banco</span><input name="db_name" value="<?= $v('db_name') ?>" required placeholder="usuario_betteranime"></label>
      <label class="field"><span>Usuário do banco</span><input name="db_user" value="<?= $v('db_user') ?>" required></label>
      <label class="field"><span>Senha do banco</span><input type="password" name="db_pass" autocomplete="off"></label>
      <h2 style="font-size:18px;margin-top:10px">Site</h2>
      <label class="field"><span>Endereço do site</span><input name="app_url" value="<?= $v('app_url', $guessUrl) ?>" required></label>
      <label class="field"><span>Fuso horário</span><select name="tz"><?php foreach (['America/Manaus', 'America/Sao_Paulo', 'America/Fortaleza', 'America/Cuiaba', 'America/Rio_Branco', 'America/Belem', 'America/Recife', 'America/Noronha'] as $t): ?><option<?= ($_POST['tz'] ?? 'America/Manaus') === $t ? ' selected' : '' ?>><?= $t ?></option><?php endforeach; ?></select></label>
      <h2 style="font-size:18px;margin-top:10px">Sua conta de dono</h2>
      <label class="field"><span>Seu nome</span><input name="admin_name" value="<?= $v('admin_name') ?>" required></label>
      <label class="field"><span>Seu e-mail</span><input type="email" name="admin_email" value="<?= $v('admin_email') ?>" required></label>
      <label class="field"><span>Senha (8+ caracteres)</span><input type="password" name="admin_pass" minlength="8" required autocomplete="new-password"></label>
      <button class="btn btn-primary btn-block">Instalar</button>
    </form>
    <?php endif; ?>
  <?php endif; ?>
</div>
</main></body></html>
