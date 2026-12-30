-- Better Anime — banco MySQL / MariaDB
-- Tudo em utf8mb4 (aceita emoji). Datas guardadas em UTC.
-- O instalador (instalar.php) roda este arquivo; pode rodar de novo: só cria o que falta.

SET NAMES utf8mb4;

-- ---------------------------------------------------------------- contas
CREATE TABLE IF NOT EXISTS users (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name          VARCHAR(60)  NOT NULL DEFAULT '',
  username      VARCHAR(30)  NULL,
  email         VARCHAR(190) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  avatar_url    VARCHAR(500) NOT NULL DEFAULT '',
  banner_url    VARCHAR(500) NOT NULL DEFAULT '',
  bio           VARCHAR(300) NOT NULL DEFAULT '',
  verified      TINYINT(1)   NOT NULL DEFAULT 0,
  is_admin      TINYINT(1)   NOT NULL DEFAULT 0,
  email_public  TINYINT(1)   NOT NULL DEFAULT 0,
  vip_until     DATETIME     NULL,
  trial_used_at DATETIME     NULL,
  banned_until  DATETIME     NULL,
  ban_reason    VARCHAR(300) NOT NULL DEFAULT '',
  notif_read_at DATETIME     NULL,
  last_seen_at  DATETIME     NULL,
  current_room  CHAR(16)     NULL,
  referred_by   BIGINT UNSIGNED NULL,
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_users_email (email),
  UNIQUE KEY uq_users_username (username),
  KEY ix_users_seen (last_seen_at),
  KEY ix_users_vip (vip_until)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Tokens: "lembrar de mim", troca de senha, login da TV.
CREATE TABLE IF NOT EXISTS user_tokens (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id    BIGINT UNSIGNED NOT NULL,
  kind       VARCHAR(20) NOT NULL,
  selector   CHAR(24)    NOT NULL,
  token_hash CHAR(64)    NOT NULL,
  expires_at DATETIME    NOT NULL,
  created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_tokens_selector (selector),
  KEY ix_tokens_user (user_id, kind),
  CONSTRAINT fk_tokens_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Freio contra força bruta (login, senha, PIN, código VIP).
CREATE TABLE IF NOT EXISTS rate_limits (
  bucket     VARCHAR(120) NOT NULL,
  hits       INT UNSIGNED NOT NULL DEFAULT 0,
  reset_at   DATETIME     NOT NULL,
  PRIMARY KEY (bucket)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Perfis "Quem vai assistir" (até 5 por conta). O primeiro é criado junto com a conta.
CREATE TABLE IF NOT EXISTS viewer_profiles (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id          BIGINT UNSIGNED NOT NULL,
  name             VARCHAR(30)  NOT NULL,
  avatar_url       VARCHAR(500) NOT NULL DEFAULT '',
  position         INT NOT NULL DEFAULT 0,
  is_kids          TINYINT(1) NOT NULL DEFAULT 0,
  pin_hash         VARCHAR(255) NULL,
  pin_fails        INT NOT NULL DEFAULT 0,
  pin_locked_until DATETIME NULL,
  created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_vp_user (user_id, position),
  CONSTRAINT fk_vp_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- biblioteca (por perfil)
CREATE TABLE IF NOT EXISTS favorites (
  profile_id BIGINT UNSIGNED NOT NULL,
  anime_id   VARCHAR(80)  NOT NULL,
  title      VARCHAR(255) NOT NULL DEFAULT '',
  image      VARCHAR(500) NOT NULL DEFAULT '',
  list       VARCHAR(12)  NOT NULL DEFAULT 'fav',   -- fav | done (completo)
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (profile_id, list, anime_id),
  CONSTRAINT fk_fav_profile FOREIGN KEY (profile_id) REFERENCES viewer_profiles(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- "Continue assistindo": uma linha por obra (o último episódio visto).
CREATE TABLE IF NOT EXISTS watch_history (
  profile_id    BIGINT UNSIGNED NOT NULL,
  anime_id      VARCHAR(80)  NOT NULL,
  anime_title   VARCHAR(255) NOT NULL DEFAULT '',
  image         VARCHAR(500) NOT NULL DEFAULT '',
  episode_id    VARCHAR(120) NOT NULL,
  episode_label VARCHAR(120) NOT NULL DEFAULT '',
  season        INT NOT NULL DEFAULT 1,
  number        INT NOT NULL DEFAULT 1,
  lang          VARCHAR(20) NOT NULL DEFAULT '',
  position      INT NOT NULL DEFAULT 0,
  duration      INT NOT NULL DEFAULT 0,
  hidden        TINYINT(1) NOT NULL DEFAULT 0,
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (profile_id, anime_id),
  KEY ix_wh_recent (profile_id, hidden, updated_at),
  CONSTRAINT fk_wh_profile FOREIGN KEY (profile_id) REFERENCES viewer_profiles(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Progresso de cada episódio (marcar visto, voltar de onde parou).
CREATE TABLE IF NOT EXISTS watch_progress (
  profile_id BIGINT UNSIGNED NOT NULL,
  episode_id VARCHAR(120) NOT NULL,
  anime_id   VARCHAR(80)  NOT NULL,
  position   INT NOT NULL DEFAULT 0,
  duration   INT NOT NULL DEFAULT 0,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (profile_id, episode_id),
  KEY ix_wp_anime (profile_id, anime_id),
  CONSTRAINT fk_wp_profile FOREIGN KEY (profile_id) REFERENCES viewer_profiles(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- avisos
CREATE TABLE IF NOT EXISTS notifications (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id    BIGINT UNSIGNED NULL,           -- NULL = para todos
  about      VARCHAR(120) NOT NULL,
  message    TEXT NOT NULL,
  kind       VARCHAR(20)  NOT NULL DEFAULT 'geral',
  link       VARCHAR(500) NOT NULL DEFAULT '',
  from_user  BIGINT UNSIGNED NULL,
  publish_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_by BIGINT UNSIGNED NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_notif_user (user_id, publish_at),
  KEY ix_notif_pub (publish_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- comunidade
CREATE TABLE IF NOT EXISTS episode_comments (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  episode_key VARCHAR(160) NOT NULL,
  anime_id    VARCHAR(80)  NOT NULL DEFAULT '',
  user_id     BIGINT UNSIGNED NOT NULL,
  parent_id   BIGINT UNSIGNED NULL,
  body        TEXT NOT NULL,
  spoiler     TINYINT(1) NOT NULL DEFAULT 0,
  like_count  INT NOT NULL DEFAULT 0,
  hidden      TINYINT(1) NOT NULL DEFAULT 0,
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_cm_ep (episode_key, hidden, created_at),
  KEY ix_cm_user (user_id),
  CONSTRAINT fk_cm_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS comment_likes (
  comment_id BIGINT UNSIGNED NOT NULL,
  user_id    BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (comment_id, user_id),
  CONSTRAINT fk_cl_comment FOREIGN KEY (comment_id) REFERENCES episode_comments(id) ON DELETE CASCADE,
  CONSTRAINT fk_cl_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS bad_words (
  word VARCHAR(60) NOT NULL,
  PRIMARY KEY (word)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS episode_ratings (
  user_id     BIGINT UNSIGNED NOT NULL,
  episode_key VARCHAR(160) NOT NULL,
  anime_id    VARCHAR(80)  NOT NULL DEFAULT '',
  anime_title VARCHAR(255) NOT NULL DEFAULT '',
  rating      TINYINT NOT NULL,
  updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, episode_key),
  KEY ix_rt_anime (anime_id),
  CONSTRAINT fk_rt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS episode_reports (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id       BIGINT UNSIGNED NULL,
  episode_key   VARCHAR(160) NOT NULL,
  anime_id      VARCHAR(80)  NOT NULL DEFAULT '',
  anime_title   VARCHAR(255) NOT NULL DEFAULT '',
  episode_label VARCHAR(120) NOT NULL DEFAULT '',
  reason        VARCHAR(60)  NOT NULL,
  details       VARCHAR(1000) NOT NULL DEFAULT '',
  status        VARCHAR(20)  NOT NULL DEFAULT 'aberto',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_er_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS follows (
  follower   BIGINT UNSIGNED NOT NULL,
  followee   BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (follower, followee),
  KEY ix_follow_followee (followee),
  CONSTRAINT fk_fw_a FOREIGN KEY (follower) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT fk_fw_b FOREIGN KEY (followee) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_blocks (
  blocker    BIGINT UNSIGNED NOT NULL,
  blocked    BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (blocker, blocked),
  CONSTRAINT fk_bl_a FOREIGN KEY (blocker) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT fk_bl_b FOREIGN KEY (blocked) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_reports (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  reporter   BIGINT UNSIGNED NOT NULL,
  reported   BIGINT UNSIGNED NOT NULL,
  reason     VARCHAR(60) NOT NULL,
  details    VARCHAR(1000) NOT NULL DEFAULT '',
  status     VARCHAR(20) NOT NULL DEFAULT 'aberto',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_ur_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS suggestions (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id    BIGINT UNSIGNED NULL,
  kind       VARCHAR(20) NOT NULL DEFAULT 'ideia',
  body       VARCHAR(2000) NOT NULL,
  status     VARCHAR(20) NOT NULL DEFAULT 'nova',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_sg_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- assistir junto
CREATE TABLE IF NOT EXISTS watch_rooms (
  id            CHAR(16) NOT NULL,
  owner_id      BIGINT UNSIGNED NOT NULL,
  title         VARCHAR(120) NOT NULL DEFAULT '',
  anime_id      VARCHAR(80)  NOT NULL,
  anime_title   VARCHAR(255) NOT NULL DEFAULT '',
  poster        VARCHAR(500) NOT NULL DEFAULT '',
  backdrop      VARCHAR(500) NOT NULL DEFAULT '',
  episode_id    VARCHAR(120) NOT NULL,
  episode_label VARCHAR(120) NOT NULL DEFAULT '',
  lang          VARCHAR(20)  NOT NULL DEFAULT '',
  movie         TINYINT(1) NOT NULL DEFAULT 0,
  is_public     TINYINT(1) NOT NULL DEFAULT 1,
  playing       TINYINT(1) NOT NULL DEFAULT 0,
  position      DOUBLE NOT NULL DEFAULT 0,
  state_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  owner_seen_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_room_public (is_public, owner_seen_at),
  KEY ix_room_owner (owner_id),
  CONSTRAINT fk_room_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS watch_room_members (
  room_id CHAR(16) NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  seen_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (room_id, user_id),
  KEY ix_rm_seen (room_id, seen_at),
  CONSTRAINT fk_rm_room FOREIGN KEY (room_id) REFERENCES watch_rooms(id) ON DELETE CASCADE,
  CONSTRAINT fk_rm_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS watch_room_messages (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  room_id    CHAR(16) NOT NULL,
  user_id    BIGINT UNSIGNED NOT NULL,
  body       VARCHAR(500) NOT NULL,
  kind       VARCHAR(12) NOT NULL DEFAULT 'msg',   -- msg | sistema
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_msg_room (room_id, id),
  CONSTRAINT fk_msg_room FOREIGN KEY (room_id) REFERENCES watch_rooms(id) ON DELETE CASCADE,
  CONSTRAINT fk_msg_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- catálogo (painel)
CREATE TABLE IF NOT EXISTS blocked_animes (
  anime_id   VARCHAR(80) NOT NULL,
  title      VARCHAR(255) NOT NULL DEFAULT '',
  titles     TEXT NULL,           -- JSON: outros nomes
  reason     VARCHAR(300) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (anime_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Obras cadastradas no painel (id começa com "ba_"); episódios em episode_media.
CREATE TABLE IF NOT EXISTS custom_animes (
  id           VARCHAR(20) NOT NULL,
  title        VARCHAR(255) NOT NULL,
  title_alt    VARCHAR(255) NOT NULL DEFAULT '',
  format       VARCHAR(10)  NOT NULL DEFAULT 'series',  -- series | movie
  synopsis     TEXT NULL,
  genres       TEXT NULL,       -- JSON
  year         INT NULL,
  audio        VARCHAR(40)  NOT NULL DEFAULT 'Legendado',
  status       VARCHAR(30)  NOT NULL DEFAULT 'Completo',
  age_rating   VARCHAR(5)   NOT NULL DEFAULT 'L',
  runtime      INT NULL,
  poster_url   VARCHAR(500) NOT NULL DEFAULT '',
  backdrop_url VARCHAR(500) NOT NULL DEFAULT '',
  trailer_url  VARCHAR(500) NOT NULL DEFAULT '',
  tmdb_id      INT NULL,
  visible      TINYINT(1) NOT NULL DEFAULT 1,
  created_by   BIGINT UNSIGNED NULL,
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_ca_visible (visible, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Players cadastrados no painel: episódios das obras próprias e troca de player das obras da API.
CREATE TABLE IF NOT EXISTS episode_media (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  anime_id    VARCHAR(80)  NOT NULL,
  anime_title VARCHAR(255) NOT NULL DEFAULT '',
  season      INT NOT NULL DEFAULT 1,
  number      INT NOT NULL,
  episode_id  VARCHAR(120) NULL,
  title       VARCHAR(200) NOT NULL DEFAULT '',
  audio       VARCHAR(20)  NOT NULL,       -- dublado | legendado
  kind        VARCHAR(12)  NOT NULL DEFAULT 'video',   -- video | embed | pcloud
  url         VARCHAR(1000) NOT NULL,
  note        VARCHAR(300) NOT NULL DEFAULT '',
  ref_code    VARCHAR(80) NULL,            -- pCloud: código do link da pasta
  ref_fileid  VARCHAR(30) NULL,            -- pCloud: arquivo dentro da pasta
  created_by  BIGINT UNSIGNED NULL,
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_media_ep (anime_id, season, number, audio),
  KEY ix_media_ref (ref_code, ref_fileid),
  KEY ix_media_recent (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Abertura de cada obra (botão "Pular abertura" quando a API não manda os capítulos).
CREATE TABLE IF NOT EXISTS anime_intros (
  anime_id   VARCHAR(80) NOT NULL,
  title      VARCHAR(255) NOT NULL DEFAULT '',
  start_sec  INT NOT NULL,
  end_sec    INT NOT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (anime_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Pastas públicas do pCloud que viram episódios sozinhas (cron).
CREATE TABLE IF NOT EXISTS pcloud_folders (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  anime_id    VARCHAR(80)  NOT NULL,
  anime_title VARCHAR(255) NOT NULL DEFAULT '',
  url         VARCHAR(500) NOT NULL,
  code        VARCHAR(80)  NOT NULL,
  audio       VARCHAR(20)  NOT NULL,
  season      INT NOT NULL DEFAULT 1,
  auto        TINYINT(1) NOT NULL DEFAULT 1,
  last_sync   DATETIME NULL,
  last_added  INT NOT NULL DEFAULT 0,
  last_result VARCHAR(500) NOT NULL DEFAULT '',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- galerias
CREATE TABLE IF NOT EXISTS avatar_groups (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name       VARCHAR(60) NOT NULL,
  position   INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS avatar_images (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  group_id   BIGINT UNSIGNED NOT NULL,
  url        VARCHAR(500) NOT NULL,
  position   INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_ai_group (group_id, position),
  CONSTRAINT fk_ai_group FOREIGN KEY (group_id) REFERENCES avatar_groups(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS profile_banners (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  url        VARCHAR(500) NOT NULL,
  title      VARCHAR(80) NOT NULL DEFAULT '',
  position   INT NOT NULL DEFAULT 0,
  active     TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- VIP e pagamentos
CREATE TABLE IF NOT EXISTS mp_payments (
  mp_id      VARCHAR(40) NOT NULL,           -- id do pagamento no Mercado Pago
  user_id    BIGINT UNSIGNED NOT NULL,
  plan_id    VARCHAR(30) NOT NULL,
  days       INT NOT NULL DEFAULT 0,
  amount     DECIMAL(10,2) NOT NULL DEFAULT 0,
  status     VARCHAR(30) NOT NULL DEFAULT 'pending',
  applied    TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (mp_id),
  KEY ix_mp_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vip_events (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id    BIGINT UNSIGNED NOT NULL,
  source     VARCHAR(20) NOT NULL DEFAULT 'painel',   -- mercadopago | codigo | teste | painel
  plan       VARCHAR(30) NOT NULL DEFAULT '',
  days       INT NOT NULL DEFAULT 0,
  amount     DECIMAL(10,2) NOT NULL DEFAULT 0,
  partner_id BIGINT UNSIGNED NULL,
  commission DECIMAL(10,2) NOT NULL DEFAULT 0,
  created_by BIGINT UNSIGNED NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_ve_user (user_id),
  KEY ix_ve_date (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vip_codes (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code       VARCHAR(40) NOT NULL,
  days       INT NOT NULL,
  max_uses   INT NOT NULL DEFAULT 1,
  uses       INT NOT NULL DEFAULT 0,
  expires_at DATETIME NULL,
  note       VARCHAR(200) NOT NULL DEFAULT '',
  active     TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_vip_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vip_code_uses (
  code_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  used_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (code_id, user_id),
  CONSTRAINT fk_vcu_code FOREIGN KEY (code_id) REFERENCES vip_codes(id) ON DELETE CASCADE,
  CONSTRAINT fk_vcu_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Parceiros de divulgação: código próprio, comissão sobre o VIP de quem entrou pelo código.
CREATE TABLE IF NOT EXISTS referral_partners (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code           VARCHAR(30) NOT NULL,
  name           VARCHAR(80) NOT NULL DEFAULT '',
  user_id        BIGINT UNSIGNED NULL,
  commission_pct DECIMAL(5,2) NOT NULL DEFAULT 20,
  active         TINYINT(1) NOT NULL DEFAULT 1,
  created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_ref_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------- painel
-- Equipe: dono (is_admin na conta) vê tudo; moderadores só as abas liberadas.
CREATE TABLE IF NOT EXISTS staff_members (
  user_id    BIGINT UNSIGNED NOT NULL,
  role       VARCHAR(20) NOT NULL DEFAULT 'moderador',
  tabs       TEXT NULL,            -- JSON: abas liberadas
  created_by BIGINT UNSIGNED NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_staff_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS admin_audit (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  actor       BIGINT UNSIGNED NULL,
  actor_email VARCHAR(190) NOT NULL DEFAULT '',
  action      VARCHAR(60)  NOT NULL,
  target      VARCHAR(255) NOT NULL DEFAULT '',
  details     TEXT NULL,
  ip          VARCHAR(45)  NOT NULL DEFAULT '',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY ix_audit_date (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Configurações do site e do app (chave → valor JSON). Chaves secretas ficam criptografadas.
CREATE TABLE IF NOT EXISTS settings (
  name       VARCHAR(60) NOT NULL,
  value      MEDIUMTEXT NULL,
  secret     TINYINT(1) NOT NULL DEFAULT 0,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Tarefas do cron (última vez que rodou).
CREATE TABLE IF NOT EXISTS cron_runs (
  task     VARCHAR(40) NOT NULL,
  ran_at   DATETIME NOT NULL,
  result   VARCHAR(500) NOT NULL DEFAULT '',
  PRIMARY KEY (task)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
