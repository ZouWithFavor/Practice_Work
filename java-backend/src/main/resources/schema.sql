SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `fake_news_detection`
DEFAULT CHARACTER SET utf8mb4
DEFAULT COLLATE utf8mb4_unicode_ci;

USE `fake_news_detection`;

CREATE TABLE IF NOT EXISTS `sys_user` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `username` VARCHAR(50) NOT NULL COMMENT 'login username',
  `password_hash` VARCHAR(255) NOT NULL COMMENT 'password hash',
  `real_name` VARCHAR(100) DEFAULT NULL COMMENT 'real name',
  `email` VARCHAR(100) DEFAULT NULL COMMENT 'email',
  `phone` VARCHAR(20) DEFAULT NULL COMMENT 'phone',
  `avatar_url` VARCHAR(255) DEFAULT NULL COMMENT 'avatar url',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1 enabled, 0 disabled',
  `last_login_ip` VARCHAR(64) DEFAULT NULL COMMENT 'last login ip',
  `last_login_at` DATETIME DEFAULT NULL COMMENT 'last login time',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'updated time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`),
  KEY `idx_sys_user_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='system user';

CREATE TABLE IF NOT EXISTS `sys_role` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `role_code` VARCHAR(50) NOT NULL COMMENT 'role code',
  `role_name` VARCHAR(100) NOT NULL COMMENT 'role name',
  `description` VARCHAR(255) DEFAULT NULL COMMENT 'role description',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1 enabled, 0 disabled',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'updated time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='system role';

CREATE TABLE IF NOT EXISTS `sys_user_role` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT 'user id',
  `role_id` BIGINT UNSIGNED NOT NULL COMMENT 'role id',
  `assigned_by` BIGINT UNSIGNED DEFAULT NULL COMMENT 'assigned by user id',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_role` (`user_id`, `role_id`),
  KEY `idx_sys_user_role_role_id` (`role_id`),
  CONSTRAINT `fk_sys_user_role_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_sys_user_role_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`),
  CONSTRAINT `fk_sys_user_role_assigned_by` FOREIGN KEY (`assigned_by`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='user role mapping';

CREATE TABLE IF NOT EXISTS `sys_captcha` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `captcha_key` VARCHAR(64) NOT NULL COMMENT 'captcha key',
  `code_hash` VARCHAR(255) NOT NULL COMMENT 'captcha hash',
  `scene` VARCHAR(50) NOT NULL DEFAULT 'LOGIN' COMMENT 'business scene',
  `client_ip` VARCHAR(64) DEFAULT NULL COMMENT 'client ip',
  `expire_at` DATETIME NOT NULL COMMENT 'expire time',
  `used_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '0 unused, 1 used',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_captcha_key` (`captcha_key`),
  KEY `idx_sys_captcha_scene` (`scene`),
  KEY `idx_sys_captcha_expire_at` (`expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='captcha';

CREATE TABLE IF NOT EXISTS `sys_login_session` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT 'user id',
  `token_id` VARCHAR(128) NOT NULL COMMENT 'token id',
  `login_ip` VARCHAR(64) DEFAULT NULL COMMENT 'login ip',
  `user_agent` VARCHAR(500) DEFAULT NULL COMMENT 'user agent',
  `login_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'login time',
  `expire_at` DATETIME NOT NULL COMMENT 'expire time',
  `logout_time` DATETIME DEFAULT NULL COMMENT 'logout time',
  `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE LOGOUT EXPIRED',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_login_session_token_id` (`token_id`),
  KEY `idx_sys_login_session_user_id` (`user_id`),
  KEY `idx_sys_login_session_status` (`status`),
  CONSTRAINT `fk_sys_login_session_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='login session';

CREATE TABLE IF NOT EXISTS `news_event` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `event_code` VARCHAR(64) NOT NULL COMMENT 'event code',
  `title` VARCHAR(200) DEFAULT NULL COMMENT 'event title',
  `source_type` VARCHAR(20) NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL DATASET API',
  `dataset_name` VARCHAR(50) DEFAULT NULL COMMENT 'dataset name',
  `dataset_index` INT DEFAULT NULL COMMENT 'dataset sample index',
  `creator_user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'creator user id',
  `event_status` VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT DETECTED REVIEWING CLOSED',
  `source_summary` VARCHAR(500) DEFAULT NULL COMMENT 'source post summary',
  `latest_result_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'latest result id without foreign key to avoid cycle',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'updated time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_news_event_code` (`event_code`),
  KEY `idx_news_event_creator_user_id` (`creator_user_id`),
  KEY `idx_news_event_status` (`event_status`),
  CONSTRAINT `fk_news_event_creator_user` FOREIGN KEY (`creator_user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='news event';

CREATE TABLE IF NOT EXISTS `social_account` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `platform_code` VARCHAR(30) NOT NULL DEFAULT 'SOCIAL' COMMENT 'social platform code',
  `platform_account_id` VARCHAR(100) NOT NULL COMMENT 'platform account id or stable account key',
  `screen_name` VARCHAR(100) DEFAULT NULL COMMENT 'screen name',
  `display_name` VARCHAR(100) DEFAULT NULL COMMENT 'display name',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'updated time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_social_account_platform_account` (`platform_code`, `platform_account_id`),
  KEY `idx_social_account_screen_name` (`screen_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='social account';

CREATE TABLE IF NOT EXISTS `event_post` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `event_id` BIGINT UNSIGNED NOT NULL COMMENT 'event id',
  `post_type` VARCHAR(20) NOT NULL COMMENT 'SOURCE or PROPAGATION',
  `platform_post_id` VARCHAR(64) DEFAULT NULL COMMENT 'platform post id',
  `parent_post_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'parent post id',
  `account_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'social account id',
  `text_content` TEXT NOT NULL COMMENT 'post text',
  `post_time` DATETIME DEFAULT NULL COMMENT 'post time',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT 'sort number',
  `raw_json` JSON DEFAULT NULL COMMENT 'raw payload',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_post_event_platform_post` (`event_id`, `platform_post_id`),
  KEY `idx_event_post_post_type` (`post_type`),
  KEY `idx_event_post_event_post_type` (`event_id`, `post_type`),
  KEY `idx_event_post_event_parent` (`event_id`, `parent_post_id`),
  KEY `idx_event_post_account_id` (`account_id`),
  CONSTRAINT `fk_event_post_event` FOREIGN KEY (`event_id`) REFERENCES `news_event` (`id`),
  CONSTRAINT `fk_event_post_account` FOREIGN KEY (`account_id`) REFERENCES `social_account` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='event posts';

CREATE TABLE IF NOT EXISTS `post_user_profile` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `post_id` BIGINT UNSIGNED NOT NULL COMMENT 'event post id',
  `account_id` BIGINT UNSIGNED NOT NULL COMMENT 'social account id',
  `account_description` VARCHAR(500) DEFAULT NULL COMMENT 'account description snapshot',
  `followers_count` INT NOT NULL DEFAULT 0 COMMENT 'followers count snapshot',
  `friends_count` INT NOT NULL DEFAULT 0 COMMENT 'friends count snapshot',
  `statuses_count` INT NOT NULL DEFAULT 0 COMMENT 'statuses count snapshot',
  `verified` TINYINT NOT NULL DEFAULT 0 COMMENT 'verified flag snapshot',
  `geo_enabled` TINYINT NOT NULL DEFAULT 0 COMMENT 'geo flag snapshot',
  `account_created_at` DATETIME DEFAULT NULL COMMENT 'account created time',
  `captured_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'profile captured time',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'updated time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_post_user_profile_post` (`post_id`),
  KEY `idx_post_user_profile_account` (`account_id`),
  CONSTRAINT `fk_post_user_profile_post` FOREIGN KEY (`post_id`) REFERENCES `event_post` (`id`),
  CONSTRAINT `fk_post_user_profile_account` FOREIGN KEY (`account_id`) REFERENCES `social_account` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='post user profile snapshot';

CREATE TABLE IF NOT EXISTS `model_version` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `model_name` VARCHAR(100) NOT NULL COMMENT 'model name',
  `version_code` VARCHAR(100) NOT NULL COMMENT 'version code',
  `algorithm_type` VARCHAR(50) NOT NULL DEFAULT 'GCAN' COMMENT 'algorithm type',
  `language_code` VARCHAR(8) NOT NULL DEFAULT 'en' COMMENT 'model language code',
  `dataset_name` VARCHAR(50) DEFAULT NULL COMMENT 'dataset name',
  `artifact_path` VARCHAR(255) NOT NULL COMMENT 'artifact path',
  `checkpoint_path` VARCHAR(255) DEFAULT NULL COMMENT 'checkpoint path',
  `config_json` JSON DEFAULT NULL COMMENT 'model config',
  `metrics_json` JSON DEFAULT NULL COMMENT 'model metrics',
  `status` VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' COMMENT 'TRAINING AVAILABLE ONLINE OFFLINE DEPRECATED',
  `is_current` TINYINT NOT NULL DEFAULT 0 COMMENT 'current online flag',
  `created_by` BIGINT UNSIGNED DEFAULT NULL COMMENT 'created by user id',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'updated time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_model_version_code` (`version_code`),
  KEY `idx_model_version_status` (`status`),
  KEY `idx_model_version_is_current` (`is_current`),
  CONSTRAINT `fk_model_version_created_by` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='model version';

CREATE TABLE IF NOT EXISTS `training_job` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `job_no` VARCHAR(64) NOT NULL COMMENT 'training job number',
  `job_name` VARCHAR(100) NOT NULL COMMENT 'training job name',
  `model_version_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'model version id',
  `dataset_name` VARCHAR(50) NOT NULL COMMENT 'dataset name',
  `language_code` VARCHAR(8) NOT NULL DEFAULT 'en' COMMENT 'dataset language code',
  `dataset_version` VARCHAR(50) DEFAULT NULL COMMENT 'dataset version',
  `hyper_params_json` JSON DEFAULT NULL COMMENT 'hyper parameters',
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING RUNNING SUCCESS FAILED CANCELED',
  `started_by` BIGINT UNSIGNED DEFAULT NULL COMMENT 'started by user id',
  `started_at` DATETIME DEFAULT NULL COMMENT 'started time',
  `ended_at` DATETIME DEFAULT NULL COMMENT 'ended time',
  `checkpoint_path` VARCHAR(255) DEFAULT NULL COMMENT 'checkpoint path',
  `report_path` VARCHAR(255) DEFAULT NULL COMMENT 'report path',
  `log_path` VARCHAR(255) DEFAULT NULL COMMENT 'log path',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_training_job_no` (`job_no`),
  KEY `idx_training_job_status` (`status`),
  KEY `idx_training_job_started_by` (`started_by`),
  CONSTRAINT `fk_training_job_model_version` FOREIGN KEY (`model_version_id`) REFERENCES `model_version` (`id`),
  CONSTRAINT `fk_training_job_started_by` FOREIGN KEY (`started_by`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='training job';

CREATE TABLE IF NOT EXISTS `detect_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `task_no` VARCHAR(64) NOT NULL COMMENT 'task number',
  `batch_no` VARCHAR(64) DEFAULT NULL COMMENT 'batch number',
  `event_id` BIGINT UNSIGNED NOT NULL COMMENT 'event id',
  `submitter_user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'submitter user id',
  `request_mode` VARCHAR(20) NOT NULL COMMENT 'PREDICT EXPLAIN BATCH',
  `model_version_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'model version id',
  `requested_language` VARCHAR(8) DEFAULT NULL COMMENT 'requested model language',
  `top_k` INT NOT NULL DEFAULT 5 COMMENT 'top k',
  `request_payload_json` JSON DEFAULT NULL COMMENT 'request payload',
  `request_fingerprint` VARCHAR(64) DEFAULT NULL COMMENT 'deduplication fingerprint',
  `task_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING RUNNING SUCCESS FAILED',
  `error_message` VARCHAR(500) DEFAULT NULL COMMENT 'error message',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  `finished_at` DATETIME DEFAULT NULL COMMENT 'finished time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_detect_task_no` (`task_no`),
  KEY `idx_detect_task_batch_no` (`batch_no`),
  KEY `idx_detect_task_event_id` (`event_id`),
  KEY `idx_detect_task_submitter_user_id` (`submitter_user_id`),
  KEY `idx_detect_task_created_at` (`created_at`),
  KEY `idx_detect_task_finished_id` (`finished_at`, `id`),
  KEY `idx_detect_task_created_id` (`created_at`, `id`),
  KEY `idx_detect_task_submitter_created_id` (`submitter_user_id`, `created_at`, `id`),
  KEY `idx_detect_task_status_created_id` (`task_status`, `created_at`, `id`),
  KEY `idx_detect_task_submitter_status_created_id` (`submitter_user_id`, `task_status`, `created_at`, `id`),
  KEY `idx_detect_task_submitter_fingerprint_status_created` (`submitter_user_id`, `request_fingerprint`, `task_status`, `created_at`),
  CONSTRAINT `fk_detect_task_event` FOREIGN KEY (`event_id`) REFERENCES `news_event` (`id`),
  CONSTRAINT `fk_detect_task_submitter_user` FOREIGN KEY (`submitter_user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_detect_task_model_version` FOREIGN KEY (`model_version_id`) REFERENCES `model_version` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='detection task';

CREATE TABLE IF NOT EXISTS `detect_result` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `task_id` BIGINT UNSIGNED NOT NULL COMMENT 'task id',
  `event_id` BIGINT UNSIGNED NOT NULL COMMENT 'event id',
  `label` VARCHAR(50) NOT NULL COMMENT 'predicted label',
  `label_id` INT DEFAULT NULL COMMENT 'numeric label',
  `confidence` DECIMAL(10,6) DEFAULT NULL COMMENT 'confidence',
  `probabilities_json` JSON DEFAULT NULL COMMENT 'class probabilities',
  `artifact_path` VARCHAR(255) DEFAULT NULL COMMENT 'artifact path',
  `need_manual_review` TINYINT NOT NULL DEFAULT 0 COMMENT 'manual review flag',
  `manual_review_reason` VARCHAR(500) DEFAULT NULL COMMENT 'manual review reason',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_detect_result_task_id` (`task_id`),
  KEY `idx_detect_result_event_id` (`event_id`),
  KEY `idx_detect_result_event_created` (`event_id`, `created_at`, `id`),
  KEY `idx_detect_result_label` (`label`),
  KEY `idx_detect_result_need_manual_review` (`need_manual_review`),
  CONSTRAINT `fk_detect_result_task` FOREIGN KEY (`task_id`) REFERENCES `detect_task` (`id`),
  CONSTRAINT `fk_detect_result_event` FOREIGN KEY (`event_id`) REFERENCES `news_event` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='detection result';

CREATE TABLE IF NOT EXISTS `result_explain_token` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `result_id` BIGINT UNSIGNED NOT NULL COMMENT 'result id',
  `token_type` VARCHAR(30) NOT NULL COMMENT 'SOURCE_ATTENTION or TOP_WORD',
  `token` VARCHAR(255) NOT NULL COMMENT 'token text',
  `attention_score` DECIMAL(16,8) DEFAULT NULL COMMENT 'attention score',
  `position` INT DEFAULT NULL COMMENT 'position',
  `rank_no` INT DEFAULT NULL COMMENT 'rank number',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  KEY `idx_result_explain_token_result_id` (`result_id`),
  KEY `idx_result_explain_token_type` (`token_type`),
  KEY `idx_result_explain_token_rank_no` (`rank_no`),
  CONSTRAINT `fk_result_explain_token_result` FOREIGN KEY (`result_id`) REFERENCES `detect_result` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='token explanation';

CREATE TABLE IF NOT EXISTS `result_explain_node` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `result_id` BIGINT UNSIGNED NOT NULL COMMENT 'result id',
  `post_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'post id',
  `screen_name` VARCHAR(100) DEFAULT NULL COMMENT 'screen name',
  `post_preview` VARCHAR(500) DEFAULT NULL COMMENT 'post preview',
  `attention_score` DECIMAL(16,8) DEFAULT NULL COMMENT 'attention score',
  `path_length` INT DEFAULT NULL COMMENT 'distance from source',
  `rank_no` INT DEFAULT NULL COMMENT 'rank number',
  `projection_x` DECIMAL(16,8) DEFAULT NULL COMMENT 'projection x',
  `projection_y` DECIMAL(16,8) DEFAULT NULL COMMENT 'projection y',
  `is_top_node` TINYINT NOT NULL DEFAULT 1 COMMENT 'top node flag',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  KEY `idx_result_explain_node_result_id` (`result_id`),
  KEY `idx_result_explain_node_post_id` (`post_id`),
  KEY `idx_result_explain_node_rank_no` (`rank_no`),
  CONSTRAINT `fk_result_explain_node_result` FOREIGN KEY (`result_id`) REFERENCES `detect_result` (`id`),
  CONSTRAINT `fk_result_explain_node_post` FOREIGN KEY (`post_id`) REFERENCES `event_post` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='node explanation';

CREATE TABLE IF NOT EXISTS `result_graph_edge` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `result_id` BIGINT UNSIGNED NOT NULL COMMENT 'result id',
  `from_post_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'from post id',
  `to_post_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'to post id',
  `from_screen_name` VARCHAR(100) DEFAULT NULL COMMENT 'from screen name',
  `to_screen_name` VARCHAR(100) DEFAULT NULL COMMENT 'to screen name',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  KEY `idx_result_graph_edge_result_id` (`result_id`),
  KEY `idx_result_graph_edge_from_post_id` (`from_post_id`),
  KEY `idx_result_graph_edge_to_post_id` (`to_post_id`),
  CONSTRAINT `fk_result_graph_edge_result` FOREIGN KEY (`result_id`) REFERENCES `detect_result` (`id`),
  CONSTRAINT `fk_result_graph_edge_from_post` FOREIGN KEY (`from_post_id`) REFERENCES `event_post` (`id`),
  CONSTRAINT `fk_result_graph_edge_to_post` FOREIGN KEY (`to_post_id`) REFERENCES `event_post` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='propagation graph edges';

CREATE TABLE IF NOT EXISTS `manual_review_request` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `event_id` BIGINT UNSIGNED NOT NULL COMMENT 'event id',
  `result_id` BIGINT UNSIGNED NOT NULL COMMENT 'result id',
  `applicant_user_id` BIGINT UNSIGNED NOT NULL COMMENT 'applicant user id',
  `apply_reason` VARCHAR(500) DEFAULT NULL COMMENT 'apply reason',
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING ASSIGNED IN_REVIEW FINISHED REJECTED',
  `assigned_admin_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'assigned admin user id',
  `applied_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'applied time',
  `assigned_at` DATETIME DEFAULT NULL COMMENT 'assigned time',
  `finished_at` DATETIME DEFAULT NULL COMMENT 'finished time',
  `final_label` VARCHAR(50) DEFAULT NULL COMMENT 'final review label',
  `final_comment` VARCHAR(500) DEFAULT NULL COMMENT 'final review comment',
  PRIMARY KEY (`id`),
  KEY `idx_manual_review_request_event_id` (`event_id`),
  KEY `idx_manual_review_request_result_id` (`result_id`),
  KEY `idx_manual_review_request_status_admin` (`status`, `assigned_admin_id`),
  KEY `idx_manual_review_request_applicant_user_id` (`applicant_user_id`),
  CONSTRAINT `fk_manual_review_request_event` FOREIGN KEY (`event_id`) REFERENCES `news_event` (`id`),
  CONSTRAINT `fk_manual_review_request_result` FOREIGN KEY (`result_id`) REFERENCES `detect_result` (`id`),
  CONSTRAINT `fk_manual_review_request_applicant_user` FOREIGN KEY (`applicant_user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_manual_review_request_assigned_admin` FOREIGN KEY (`assigned_admin_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='manual review request';

CREATE TABLE IF NOT EXISTS `manual_review_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `review_request_id` BIGINT UNSIGNED NOT NULL COMMENT 'review request id',
  `reviewer_user_id` BIGINT UNSIGNED NOT NULL COMMENT 'reviewer user id',
  `action_type` VARCHAR(20) NOT NULL COMMENT 'CLAIM COMMENT APPROVE REJECT RETURN',
  `action_content` VARCHAR(1000) DEFAULT NULL COMMENT 'action content',
  `before_status` VARCHAR(20) DEFAULT NULL COMMENT 'before status',
  `after_status` VARCHAR(20) DEFAULT NULL COMMENT 'after status',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  KEY `idx_manual_review_record_request_id` (`review_request_id`),
  KEY `idx_manual_review_record_reviewer_user_id` (`reviewer_user_id`),
  CONSTRAINT `fk_manual_review_record_request` FOREIGN KEY (`review_request_id`) REFERENCES `manual_review_request` (`id`),
  CONSTRAINT `fk_manual_review_record_reviewer_user` FOREIGN KEY (`reviewer_user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='manual review record';

CREATE TABLE IF NOT EXISTS `model_switch_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `from_model_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'from model id',
  `to_model_id` BIGINT UNSIGNED NOT NULL COMMENT 'to model id',
  `operator_user_id` BIGINT UNSIGNED NOT NULL COMMENT 'operator user id',
  `switch_reason` VARCHAR(500) DEFAULT NULL COMMENT 'switch reason',
  `switch_status` VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS FAILED',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  KEY `idx_model_switch_log_operator_user_id` (`operator_user_id`),
  KEY `idx_model_switch_log_created_at` (`created_at`),
  CONSTRAINT `fk_model_switch_log_from_model` FOREIGN KEY (`from_model_id`) REFERENCES `model_version` (`id`),
  CONSTRAINT `fk_model_switch_log_to_model` FOREIGN KEY (`to_model_id`) REFERENCES `model_version` (`id`),
  CONSTRAINT `fk_model_switch_log_operator_user` FOREIGN KEY (`operator_user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='model switch log';

CREATE TABLE IF NOT EXISTS `operation_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `operator_user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT 'operator user id',
  `role_code` VARCHAR(50) DEFAULT NULL COMMENT 'role code snapshot',
  `module_name` VARCHAR(50) NOT NULL COMMENT 'module name',
  `operation_name` VARCHAR(100) NOT NULL COMMENT 'operation name',
  `biz_type` VARCHAR(50) DEFAULT NULL COMMENT 'business type',
  `biz_id` VARCHAR(64) DEFAULT NULL COMMENT 'business id',
  `request_method` VARCHAR(10) DEFAULT NULL COMMENT 'http method',
  `request_uri` VARCHAR(255) DEFAULT NULL COMMENT 'request uri',
  `request_params_json` JSON DEFAULT NULL COMMENT 'request params',
  `result_status` VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS FAILED',
  `error_message` VARCHAR(1000) DEFAULT NULL COMMENT 'error message',
  `ip` VARCHAR(64) DEFAULT NULL COMMENT 'request ip',
  `user_agent` VARCHAR(500) DEFAULT NULL COMMENT 'user agent',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  KEY `idx_operation_log_operator_created_at` (`operator_user_id`, `created_at`),
  KEY `idx_operation_log_module_name` (`module_name`),
  KEY `idx_operation_log_biz_type_biz_id` (`biz_type`, `biz_id`),
  CONSTRAINT `fk_operation_log_operator_user` FOREIGN KEY (`operator_user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='operation log';

CREATE TABLE IF NOT EXISTS `system_runtime_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'primary key',
  `service_name` VARCHAR(50) NOT NULL COMMENT 'service name',
  `log_level` VARCHAR(20) NOT NULL COMMENT 'log level',
  `trace_id` VARCHAR(64) DEFAULT NULL COMMENT 'trace id',
  `message` TEXT NOT NULL COMMENT 'log message',
  `stack_trace` MEDIUMTEXT DEFAULT NULL COMMENT 'stack trace',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'created time',
  PRIMARY KEY (`id`),
  KEY `idx_system_runtime_log_service_level` (`service_name`, `log_level`),
  KEY `idx_system_runtime_log_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='runtime log';

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'model_version'
        AND COLUMN_NAME = 'language_code'
    ),
    'SELECT 1',
    'ALTER TABLE `model_version` ADD COLUMN `language_code` VARCHAR(8) NOT NULL DEFAULT ''en'' COMMENT ''model language code'' AFTER `algorithm_type`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'detect_task'
      AND INDEX_NAME = 'idx_detect_task_finished_id'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD INDEX `idx_detect_task_finished_id` (`finished_at`, `id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'event_post'
        AND CONSTRAINT_NAME = 'fk_event_post_parent_post'
    ),
    'ALTER TABLE `event_post` DROP FOREIGN KEY `fk_event_post_parent_post`',
    'SELECT 1'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_task'
        AND INDEX_NAME = 'idx_detect_task_created_id'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD INDEX `idx_detect_task_created_id` (`created_at`, `id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_task'
        AND INDEX_NAME = 'idx_detect_task_submitter_created_id'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD INDEX `idx_detect_task_submitter_created_id` (`submitter_user_id`, `created_at`, `id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_task'
        AND INDEX_NAME = 'idx_detect_task_status_created_id'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD INDEX `idx_detect_task_status_created_id` (`task_status`, `created_at`, `id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_task'
        AND INDEX_NAME = 'idx_detect_task_submitter_status_created_id'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD INDEX `idx_detect_task_submitter_status_created_id` (`submitter_user_id`, `task_status`, `created_at`, `id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'training_job'
        AND COLUMN_NAME = 'dataset_version'
        AND CHARACTER_MAXIMUM_LENGTH >= 100
    ),
    'SELECT 1',
    'ALTER TABLE `training_job` MODIFY COLUMN `dataset_version` VARCHAR(100) DEFAULT NULL COMMENT ''dataset version'''
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'model_version'
        AND COLUMN_NAME = 'dataset_name'
    ),
    'SELECT 1',
    'ALTER TABLE `model_version` ADD COLUMN `dataset_name` VARCHAR(50) DEFAULT NULL COMMENT ''dataset name'' AFTER `language_code`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'training_job'
        AND COLUMN_NAME = 'language_code'
    ),
    'SELECT 1',
    'ALTER TABLE `training_job` ADD COLUMN `language_code` VARCHAR(8) NOT NULL DEFAULT ''en'' COMMENT ''dataset language code'' AFTER `dataset_name`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_task'
        AND COLUMN_NAME = 'requested_language'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD COLUMN `requested_language` VARCHAR(8) DEFAULT NULL COMMENT ''requested model language'' AFTER `model_version_id`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_task'
        AND COLUMN_NAME = 'request_fingerprint'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD COLUMN `request_fingerprint` VARCHAR(64) DEFAULT NULL COMMENT ''deduplication fingerprint'' AFTER `request_payload_json`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_task'
        AND INDEX_NAME = 'idx_detect_task_submitter_fingerprint_status_created'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_task` ADD INDEX `idx_detect_task_submitter_fingerprint_status_created` (`submitter_user_id`, `request_fingerprint`, `task_status`, `created_at`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'event_post'
        AND COLUMN_NAME = 'account_id'
    ),
    'SELECT 1',
    'ALTER TABLE `event_post` ADD COLUMN `account_id` BIGINT UNSIGNED DEFAULT NULL COMMENT ''social account id'' AFTER `parent_post_id`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'event_post'
        AND COLUMN_NAME = 'screen_name'
    ),
    'INSERT INTO `social_account` (`platform_code`, `platform_account_id`, `screen_name`, `display_name`)
     SELECT ''SOCIAL'', COALESCE(NULLIF(`screen_name`, ''''), CONCAT(''post:'', `id`)), NULLIF(`screen_name`, ''''), NULLIF(`display_name`, '''')
     FROM `event_post`
     WHERE `account_id` IS NULL
     ON DUPLICATE KEY UPDATE
       `screen_name` = VALUES(`screen_name`),
       `display_name` = VALUES(`display_name`)',
    'SELECT 1'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'event_post'
        AND COLUMN_NAME = 'screen_name'
    ),
    'UPDATE `event_post` ep
     JOIN `social_account` sa
       ON sa.`platform_code` = ''SOCIAL''
      AND sa.`platform_account_id` = COALESCE(NULLIF(ep.`screen_name`, ''''), CONCAT(''post:'', ep.`id`))
     SET ep.`account_id` = sa.`id`
     WHERE ep.`account_id` IS NULL',
    'SELECT 1'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'detect_result'
        AND INDEX_NAME = 'idx_detect_result_event_created'
    ),
    'SELECT 1',
    'ALTER TABLE `detect_result` ADD INDEX `idx_detect_result_event_created` (`event_id`, `created_at`, `id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'event_post'
        AND INDEX_NAME = 'idx_event_post_account_id'
    ),
    'SELECT 1',
    'ALTER TABLE `event_post` ADD INDEX `idx_event_post_account_id` (`account_id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'event_post'
        AND CONSTRAINT_NAME = 'fk_event_post_account'
    ),
    'SELECT 1',
    'ALTER TABLE `event_post` ADD CONSTRAINT `fk_event_post_account` FOREIGN KEY (`account_id`) REFERENCES `social_account` (`id`)'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'event_post'
        AND COLUMN_NAME = 'account_description'
    ),
    'INSERT INTO `post_user_profile` (`post_id`, `account_id`, `account_description`, `followers_count`, `friends_count`, `statuses_count`, `verified`, `geo_enabled`, `account_created_at`)
     SELECT `id`, `account_id`, `account_description`, COALESCE(`followers_count`, 0), COALESCE(`friends_count`, 0), COALESCE(`statuses_count`, 0), COALESCE(`verified`, 0), COALESCE(`geo_enabled`, 0), `account_created_at`
     FROM `event_post`
     WHERE `account_id` IS NOT NULL
     ON DUPLICATE KEY UPDATE
       `account_id` = VALUES(`account_id`),
       `account_description` = VALUES(`account_description`),
       `followers_count` = VALUES(`followers_count`),
       `friends_count` = VALUES(`friends_count`),
       `statuses_count` = VALUES(`statuses_count`),
       `verified` = VALUES(`verified`),
       `geo_enabled` = VALUES(`geo_enabled`),
       `account_created_at` = VALUES(`account_created_at`)',
    'SELECT 1'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

INSERT INTO `sys_role` (`role_code`, `role_name`, `description`, `status`)
VALUES
  ('USER', 'User', 'submit detection task and request manual review', 1),
  ('ADMIN', 'Admin', 'manage users, review tasks, train model, switch model and view logs', 1),
  ('SUPER_ADMIN', 'SuperAdmin', 'full administration privileges', 1)
ON DUPLICATE KEY UPDATE
  `role_name` = VALUES(`role_name`),
  `description` = VALUES(`description`),
  `status` = VALUES(`status`);
