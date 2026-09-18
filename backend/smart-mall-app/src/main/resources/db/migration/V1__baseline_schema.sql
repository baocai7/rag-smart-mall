SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET time_zone = '+00:00';

-- ============================================================
-- 1. Dictionary, identity, RBAC and platform governance
-- ============================================================

CREATE TABLE sys_dict_type (
  id BIGINT UNSIGNED NOT NULL,
  type_code VARCHAR(64) NOT NULL,
  type_name VARCHAR(128) NOT NULL,
  description VARCHAR(500) NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_dict_type_code (type_code),
  CONSTRAINT ck_sys_dict_type_enabled CHECK (enabled IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Dictionary type definitions';

CREATE TABLE sys_dict_item (
  id BIGINT UNSIGNED NOT NULL,
  dict_type_id BIGINT UNSIGNED NOT NULL,
  item_code VARCHAR(64) NOT NULL,
  item_name VARCHAR(128) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  ext_json JSON NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_dict_item_type_code (dict_type_id, item_code),
  KEY idx_sys_dict_item_list (dict_type_id, enabled, sort_order),
  CONSTRAINT ck_sys_dict_item_enabled CHECK (enabled IN (0, 1)),
  CONSTRAINT fk_sys_dict_item_type FOREIGN KEY (dict_type_id)
    REFERENCES sys_dict_type(id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Dictionary items';

CREATE TABLE sys_user (
  id BIGINT UNSIGNED NOT NULL,
  username VARCHAR(64) NOT NULL,
  mobile_cipher VARBINARY(512) NULL,
  mobile_hash BINARY(32) NULL,
  password_hash VARCHAR(100) NOT NULL,
  nickname VARCHAR(64) NOT NULL DEFAULT '',
  avatar_file_id BIGINT UNSIGNED NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  failed_login_count SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  locked_until DATETIME(3) NULL,
  last_login_at DATETIME(3) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_user_username (username),
  UNIQUE KEY uk_sys_user_mobile_hash (mobile_hash),
  KEY idx_sys_user_status_created (status, created_at, id),
  CONSTRAINT ck_sys_user_failed_login CHECK (failed_login_count <= 10),
  CONSTRAINT ck_sys_user_status CHECK
    (status IN ('ACTIVE', 'LOCKED', 'DISABLED', 'PENDING_DELETE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='User accounts; PII is application-encrypted';

CREATE TABLE sys_role (
  id BIGINT UNSIGNED NOT NULL,
  role_code VARCHAR(32) NOT NULL,
  role_name VARCHAR(64) NOT NULL,
  description VARCHAR(500) NULL,
  built_in TINYINT(1) NOT NULL DEFAULT 0,
  status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_role_code (role_code),
  CONSTRAINT ck_sys_role_built_in CHECK (built_in IN (0, 1)),
  CONSTRAINT ck_sys_role_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='RBAC roles';

CREATE TABLE sys_permission (
  id BIGINT UNSIGNED NOT NULL,
  permission_code VARCHAR(64) NOT NULL,
  permission_name VARCHAR(128) NOT NULL,
  resource VARCHAR(64) NOT NULL,
  action VARCHAR(32) NOT NULL,
  description VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_permission_code (permission_code),
  KEY idx_sys_permission_resource_action (resource, action)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Atomic RBAC permissions';

CREATE TABLE sys_user_role (
  user_id BIGINT UNSIGNED NOT NULL,
  role_id BIGINT UNSIGNED NOT NULL,
  assigned_by BIGINT UNSIGNED NULL,
  assigned_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (user_id, role_id),
  KEY idx_sys_user_role_role_user (role_id, user_id),
  CONSTRAINT fk_sys_user_role_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_sys_user_role_role FOREIGN KEY (role_id)
    REFERENCES sys_role(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_sys_user_role_assigner FOREIGN KEY (assigned_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='User-role mapping';

CREATE TABLE sys_role_permission (
  role_id BIGINT UNSIGNED NOT NULL,
  permission_id BIGINT UNSIGNED NOT NULL,
  granted_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (role_id, permission_id),
  KEY idx_sys_role_permission_permission_role (permission_id, role_id),
  CONSTRAINT fk_sys_role_permission_role FOREIGN KEY (role_id)
    REFERENCES sys_role(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_sys_role_permission_permission FOREIGN KEY (permission_id)
    REFERENCES sys_permission(id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Role-permission mapping';

CREATE TABLE sys_auth_session (
  id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  token_family_id CHAR(26) NOT NULL,
  refresh_token_hash BINARY(32) NOT NULL,
  client_ip_hash BINARY(32) NULL,
  user_agent_hash BINARY(32) NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  expires_at DATETIME(3) NOT NULL,
  revoked_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_auth_session_family (token_family_id),
  UNIQUE KEY uk_sys_auth_session_token_hash (refresh_token_hash),
  KEY idx_sys_auth_session_user_status_expiry (user_id, status, expires_at),
  CONSTRAINT ck_sys_auth_session_status CHECK
    (status IN ('ACTIVE', 'ROTATED', 'REVOKED', 'EXPIRED')),
  CONSTRAINT ck_sys_auth_session_expiry CHECK (expires_at > created_at),
  CONSTRAINT fk_sys_auth_session_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Hashed refresh-token sessions';

CREATE TABLE sys_user_address (
  id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  receiver_cipher VARBINARY(512) NOT NULL,
  phone_cipher VARBINARY(512) NOT NULL,
  phone_hash BINARY(32) NOT NULL,
  province_code VARCHAR(16) NOT NULL,
  city_code VARCHAR(16) NOT NULL,
  district_code VARCHAR(16) NOT NULL,
  detail_cipher VARBINARY(1024) NOT NULL,
  address_label VARCHAR(32) NULL,
  is_default TINYINT(1) NOT NULL DEFAULT 0,
  default_user_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN is_default = 1 AND deleted_at IS NULL THEN user_id ELSE NULL END) STORED,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_user_address_default (default_user_guard),
  KEY idx_sys_user_address_owner (user_id, deleted_at),
  CONSTRAINT ck_sys_user_address_default CHECK (is_default IN (0, 1)),
  CONSTRAINT fk_sys_user_address_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Encrypted user shipping addresses';

CREATE TABLE sys_file_object (
  id BIGINT UNSIGNED NOT NULL,
  bucket VARCHAR(63) NOT NULL,
  object_key VARCHAR(512) NOT NULL,
  original_name VARCHAR(255) NOT NULL,
  content_type VARCHAR(128) NOT NULL,
  size_bytes BIGINT UNSIGNED NOT NULL,
  sha256 BINARY(32) NOT NULL,
  biz_type VARCHAR(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  created_by BIGINT UNSIGNED NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_file_object_key (bucket, object_key),
  KEY idx_sys_file_object_sha_biz (sha256, biz_type),
  CONSTRAINT ck_sys_file_object_size CHECK (size_bytes > 0),
  CONSTRAINT ck_sys_file_object_biz_type CHECK
    (biz_type IN ('PRODUCT_MEDIA', 'KNOWLEDGE', 'AFTER_SALE', 'REVIEW',
                  'EXPORT', 'BACKUP')),
  CONSTRAINT ck_sys_file_object_status CHECK
    (status IN ('UPLOADING', 'ACTIVE', 'DELETED', 'FAILED')),
  CONSTRAINT fk_sys_file_object_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Private MinIO object metadata';

ALTER TABLE sys_user
  ADD CONSTRAINT fk_sys_user_avatar_file FOREIGN KEY (avatar_file_id)
    REFERENCES sys_file_object(id) ON DELETE SET NULL ON UPDATE RESTRICT;

CREATE TABLE sys_config (
  id BIGINT UNSIGNED NOT NULL,
  config_key VARCHAR(128) NOT NULL,
  version_no INT UNSIGNED NOT NULL,
  value_json JSON NULL,
  value_cipher VARBINARY(2048) NULL,
  is_sensitive TINYINT(1) NOT NULL DEFAULT 0,
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  active_key_guard VARCHAR(128) GENERATED ALWAYS AS
    (CASE WHEN status = 'ACTIVE' THEN config_key ELSE NULL END) STORED,
  effective_at DATETIME(3) NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_config_version (config_key, version_no),
  UNIQUE KEY uk_sys_config_active (active_key_guard),
  CONSTRAINT ck_sys_config_sensitive CHECK (is_sensitive IN (0, 1)),
  CONSTRAINT ck_sys_config_status CHECK
    (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
  CONSTRAINT ck_sys_config_value CHECK
    ((is_sensitive = 0 AND value_json IS NOT NULL AND value_cipher IS NULL)
     OR (is_sensitive = 1 AND value_json IS NULL AND value_cipher IS NOT NULL)),
  CONSTRAINT fk_sys_config_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Versioned system configuration';

CREATE TABLE sys_audit_log (
  id BIGINT UNSIGNED NOT NULL,
  trace_id CHAR(26) NOT NULL,
  actor_user_id BIGINT UNSIGNED NULL,
  actor_role_code VARCHAR(32) NULL,
  action_code VARCHAR(64) NOT NULL,
  target_type VARCHAR(64) NOT NULL,
  target_id VARCHAR(64) NOT NULL,
  result_code VARCHAR(32) NOT NULL,
  before_json JSON NULL,
  after_json JSON NULL,
  ip_hash BINARY(32) NULL,
  user_agent_hash BINARY(32) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_sys_audit_log_trace (trace_id),
  KEY idx_sys_audit_log_actor_time (actor_user_id, created_at),
  KEY idx_sys_audit_log_target_time (target_type, target_id, created_at),
  KEY idx_sys_audit_log_time (created_at, id),
  CONSTRAINT ck_sys_audit_log_result CHECK
    (result_code IN ('SUCCESS', 'FAILED', 'DENIED')),
  CONSTRAINT fk_sys_audit_log_actor FOREIGN KEY (actor_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Append-only redacted audit records';

-- ============================================================
-- 2. Catalog and search source data
-- ============================================================

CREATE TABLE mall_category (
  id BIGINT UNSIGNED NOT NULL,
  parent_id BIGINT UNSIGNED NULL,
  category_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  level TINYINT UNSIGNED NOT NULL DEFAULT 1,
  path VARCHAR(512) NOT NULL DEFAULT '/',
  sort_order INT NOT NULL DEFAULT 0,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_category_code (category_code),
  KEY idx_mall_category_tree (parent_id, status, sort_order),
  CONSTRAINT ck_mall_category_level CHECK (level BETWEEN 1 AND 5),
  CONSTRAINT ck_mall_category_status CHECK (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT ck_mall_category_not_self CHECK (parent_id IS NULL OR parent_id <> id),
  CONSTRAINT fk_mall_category_parent FOREIGN KEY (parent_id)
    REFERENCES mall_category(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Product category tree';

CREATE TABLE mall_brand (
  id BIGINT UNSIGNED NOT NULL,
  brand_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  logo_file_id BIGINT UNSIGNED NULL,
  description VARCHAR(1000) NULL,
  sort_order INT NOT NULL DEFAULT 0,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_brand_code (brand_code),
  KEY idx_mall_brand_name (name),
  KEY idx_mall_brand_status_sort (status, sort_order),
  CONSTRAINT ck_mall_brand_status CHECK (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT fk_mall_brand_logo FOREIGN KEY (logo_file_id)
    REFERENCES sys_file_object(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Product brands';

CREATE TABLE mall_attribute (
  id BIGINT UNSIGNED NOT NULL,
  attribute_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  value_type VARCHAR(16) NOT NULL DEFAULT 'TEXT',
  unit VARCHAR(32) NULL,
  option_json JSON NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_attribute_code (attribute_code),
  CONSTRAINT ck_mall_attribute_value_type CHECK
    (value_type IN ('TEXT', 'NUMBER', 'BOOLEAN', 'OPTION')),
  CONSTRAINT ck_mall_attribute_status CHECK (status IN ('ENABLED', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Product attribute dictionary';

CREATE TABLE mall_category_attribute (
  category_id BIGINT UNSIGNED NOT NULL,
  attribute_id BIGINT UNSIGNED NOT NULL,
  required_flag TINYINT(1) NOT NULL DEFAULT 0,
  sku_flag TINYINT(1) NOT NULL DEFAULT 0,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (category_id, attribute_id),
  KEY idx_mall_category_attr_attribute (attribute_id, category_id),
  CONSTRAINT ck_mall_category_attr_required CHECK (required_flag IN (0, 1)),
  CONSTRAINT ck_mall_category_attr_sku CHECK (sku_flag IN (0, 1)),
  CONSTRAINT fk_mall_category_attr_category FOREIGN KEY (category_id)
    REFERENCES mall_category(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_category_attr_attribute FOREIGN KEY (attribute_id)
    REFERENCES mall_attribute(id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Category-attribute templates';

CREATE TABLE mall_product (
  id BIGINT UNSIGNED NOT NULL,
  product_no VARCHAR(32) NOT NULL,
  category_id BIGINT UNSIGNED NOT NULL,
  brand_id BIGINT UNSIGNED NULL,
  title VARCHAR(200) NOT NULL,
  subtitle VARCHAR(255) NULL,
  selling_points JSON NULL,
  detail_html MEDIUMTEXT NULL,
  service_policy TEXT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  version INT UNSIGNED NOT NULL DEFAULT 0,
  search_version BIGINT UNSIGNED NOT NULL DEFAULT 0,
  published_at DATETIME(3) NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  updated_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_product_no (product_no),
  KEY idx_mall_product_category_status (category_id, status, id),
  KEY idx_mall_product_brand_status (brand_id, status, id),
  KEY idx_mall_product_status_updated (status, updated_at, id),
  CONSTRAINT ck_mall_product_status CHECK
    (status IN ('DRAFT', 'PENDING_REVIEW', 'ON_SALE', 'OFF_SALE')),
  CONSTRAINT fk_mall_product_category FOREIGN KEY (category_id)
    REFERENCES mall_category(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_brand FOREIGN KEY (brand_id)
    REFERENCES mall_brand(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_updater FOREIGN KEY (updated_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='SPU product source of truth';

CREATE TABLE mall_product_attribute (
  id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NOT NULL,
  attribute_id BIGINT UNSIGNED NOT NULL,
  value_text VARCHAR(512) NULL,
  value_num DECIMAL(18,6) NULL,
  value_bool TINYINT(1) NULL,
  option_code VARCHAR(64) NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mall_product_attr_product (product_id, attribute_id),
  KEY idx_mall_product_attr_attribute (attribute_id),
  CONSTRAINT ck_mall_product_attr_bool CHECK
    (value_bool IS NULL OR value_bool IN (0, 1)),
  CONSTRAINT ck_mall_product_attr_value CHECK
    (value_text IS NOT NULL OR value_num IS NOT NULL OR
     value_bool IS NOT NULL OR option_code IS NOT NULL),
  CONSTRAINT fk_mall_product_attr_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_attr_attribute FOREIGN KEY (attribute_id)
    REFERENCES mall_attribute(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='SPU attribute values';

CREATE TABLE mall_sku (
  id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NOT NULL,
  sku_code VARCHAR(64) NOT NULL,
  barcode VARCHAR(64) NULL,
  spec_json JSON NOT NULL,
  spec_hash BINARY(32) NOT NULL,
  sale_price DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  market_price DECIMAL(12,2) NULL,
  weight_grams INT UNSIGNED NOT NULL DEFAULT 0,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  sort_order INT NOT NULL DEFAULT 0,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_sku_code (sku_code),
  UNIQUE KEY uk_mall_sku_barcode (barcode),
  UNIQUE KEY uk_mall_sku_product_spec (product_id, spec_hash),
  KEY idx_mall_sku_product_status (product_id, status, id),
  CONSTRAINT ck_mall_sku_sale_price CHECK (sale_price >= 0),
  CONSTRAINT ck_mall_sku_market_price CHECK
    (market_price IS NULL OR market_price >= 0),
  CONSTRAINT ck_mall_sku_status CHECK (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT fk_mall_sku_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Sellable SKU source of truth';

CREATE TABLE mall_sku_spec (
  sku_id BIGINT UNSIGNED NOT NULL,
  attribute_id BIGINT UNSIGNED NOT NULL,
  option_code VARCHAR(64) NULL,
  value_text VARCHAR(255) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (sku_id, attribute_id),
  KEY idx_mall_sku_spec_attribute (attribute_id, sku_id),
  CONSTRAINT fk_mall_sku_spec_sku FOREIGN KEY (sku_id)
    REFERENCES mall_sku(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_sku_spec_attribute FOREIGN KEY (attribute_id)
    REFERENCES mall_attribute(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Normalized SKU specification values';

CREATE TABLE mall_product_media (
  id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NOT NULL,
  file_id BIGINT UNSIGNED NOT NULL,
  media_type VARCHAR(16) NOT NULL DEFAULT 'IMAGE',
  is_main TINYINT(1) NOT NULL DEFAULT 0,
  main_product_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN is_main = 1 THEN product_id ELSE NULL END) STORED,
  sort_order INT NOT NULL DEFAULT 0,
  alt_text VARCHAR(255) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_product_media_file (product_id, file_id),
  UNIQUE KEY uk_mall_product_media_main (main_product_guard),
  KEY idx_mall_product_media_list (product_id, media_type, sort_order),
  CONSTRAINT ck_mall_product_media_type CHECK
    (media_type IN ('IMAGE', 'VIDEO', 'DOCUMENT')),
  CONSTRAINT ck_mall_product_media_main CHECK (is_main IN (0, 1)),
  CONSTRAINT fk_mall_product_media_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_media_file FOREIGN KEY (file_id)
    REFERENCES sys_file_object(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Product media associations';

CREATE TABLE mall_product_promotion (
  id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NOT NULL,
  promotion_code VARCHAR(64) NOT NULL,
  title VARCHAR(128) NOT NULL,
  display_text VARCHAR(500) NOT NULL,
  starts_at DATETIME(3) NOT NULL,
  ends_at DATETIME(3) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_product_promotion_code (promotion_code),
  KEY idx_mall_product_promotion_active
    (product_id, status, starts_at, ends_at),
  CONSTRAINT ck_mall_product_promotion_time CHECK (ends_at > starts_at),
  CONSTRAINT ck_mall_product_promotion_status CHECK
    (status IN ('DRAFT', 'ACTIVE', 'ENDED', 'DISABLED')),
  CONSTRAINT fk_mall_product_promotion_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Display-only product promotions';

CREATE TABLE mall_search_term (
  id BIGINT UNSIGNED NOT NULL,
  term VARCHAR(128) NOT NULL,
  term_type VARCHAR(16) NOT NULL,
  target_term VARCHAR(128) NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_search_term_type (term, term_type),
  CONSTRAINT ck_mall_search_term_type CHECK
    (term_type IN ('SYNONYM', 'MODEL', 'BRAND', 'BLOCKED')),
  CONSTRAINT ck_mall_search_term_status CHECK
    (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT fk_mall_search_term_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Search synonym/model/brand/blocklist terms';

CREATE TABLE mall_search_log (
  id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NULL,
  session_hash BINARY(32) NULL,
  query_text VARCHAR(256) NOT NULL,
  normalized_query VARCHAR(256) NOT NULL,
  filters_json JSON NULL,
  hit_count INT UNSIGNED NOT NULL DEFAULT 0,
  latency_ms INT UNSIGNED NOT NULL DEFAULT 0,
  trace_id CHAR(26) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mall_search_log_user_time (user_id, created_at),
  KEY idx_mall_search_log_query_time (normalized_query, created_at),
  KEY idx_mall_search_log_trace (trace_id),
  KEY idx_mall_search_log_time (created_at, id),
  CONSTRAINT fk_mall_search_log_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Redacted product search telemetry';

CREATE TABLE mall_warehouse (
  id BIGINT UNSIGNED NOT NULL,
  warehouse_code VARCHAR(32) NOT NULL,
  name VARCHAR(128) NOT NULL,
  region_code VARCHAR(16) NULL,
  address_cipher VARBINARY(1024) NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_warehouse_code (warehouse_code),
  KEY idx_mall_warehouse_region_status (region_code, status),
  CONSTRAINT ck_mall_warehouse_status CHECK
    (status IN ('ENABLED', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Fulfillment warehouses';

CREATE TABLE sys_user_warehouse (
  user_id BIGINT UNSIGNED NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  assigned_by BIGINT UNSIGNED NULL,
  assigned_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (user_id, warehouse_id),
  KEY idx_sys_user_warehouse_warehouse (warehouse_id, user_id),
  CONSTRAINT fk_sys_user_warehouse_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_sys_user_warehouse_warehouse FOREIGN KEY (warehouse_id)
    REFERENCES mall_warehouse(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_sys_user_warehouse_assigner FOREIGN KEY (assigned_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Warehouse data-scope grants';

-- ============================================================
-- 3. Cart, order, payment, inventory and fulfillment
-- ============================================================

CREATE TABLE mall_cart (
  id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  active_user_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN status = 'ACTIVE' THEN user_id ELSE NULL END) STORED,
  expires_at DATETIME(3) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_cart_active_user (active_user_guard),
  KEY idx_mall_cart_user_status (user_id, status),
  CONSTRAINT ck_mall_cart_status CHECK
    (status IN ('ACTIVE', 'ABANDONED', 'CHECKED_OUT')),
  CONSTRAINT fk_mall_cart_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Versioned user carts';

CREATE TABLE mall_cart_item (
  id BIGINT UNSIGNED NOT NULL,
  cart_id BIGINT UNSIGNED NOT NULL,
  sku_id BIGINT UNSIGNED NOT NULL,
  quantity SMALLINT UNSIGNED NOT NULL DEFAULT 1,
  selected TINYINT(1) NOT NULL DEFAULT 1,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_cart_item_sku (cart_id, sku_id),
  KEY idx_mall_cart_item_selected (cart_id, selected),
  KEY idx_mall_cart_item_sku (sku_id),
  CONSTRAINT ck_mall_cart_item_quantity CHECK (quantity BETWEEN 1 AND 99),
  CONSTRAINT ck_mall_cart_item_selected CHECK (selected IN (0, 1)),
  CONSTRAINT fk_mall_cart_item_cart FOREIGN KEY (cart_id)
    REFERENCES mall_cart(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_cart_item_sku FOREIGN KEY (sku_id)
    REFERENCES mall_sku(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Cart line items';

CREATE TABLE mall_order (
  id BIGINT UNSIGNED NOT NULL,
  order_no VARCHAR(32) NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING_PAYMENT',
  currency CHAR(3) NOT NULL DEFAULT 'CNY',
  subtotal DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  shipping_fee DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  payable_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  idempotency_key VARCHAR(64) NOT NULL,
  request_hash BINARY(32) NOT NULL,
  preview_token_hash BINARY(32) NOT NULL,
  source VARCHAR(32) NOT NULL DEFAULT 'WEB',
  remark VARCHAR(100) NULL,
  cancel_reason VARCHAR(255) NULL,
  paid_at DATETIME(3) NULL,
  completed_at DATETIME(3) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_order_no (order_no),
  UNIQUE KEY uk_mall_order_user_idempotency (user_id, idempotency_key),
  KEY idx_mall_order_user_status_time (user_id, status, created_at, id),
  KEY idx_mall_order_status_time (status, created_at, id),
  CONSTRAINT ck_mall_order_status CHECK
    (status IN ('PENDING_PAYMENT', 'PAID', 'PICKING', 'SHIPPED',
                'COMPLETED', 'CANCELLED', 'AFTER_SALE')),
  CONSTRAINT ck_mall_order_currency CHECK (currency = 'CNY'),
  CONSTRAINT ck_mall_order_amounts CHECK
    (subtotal >= 0 AND discount_amount >= 0 AND shipping_fee >= 0 AND
     payable_amount >= 0 AND paid_amount >= 0 AND
     payable_amount = subtotal - discount_amount + shipping_fee AND
     paid_amount <= payable_amount),
  CONSTRAINT ck_mall_order_source CHECK (source IN ('WEB', 'ASSISTANT', 'ADMIN')),
  CONSTRAINT fk_mall_order_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Order aggregate root';

CREATE TABLE mall_order_address (
  id BIGINT UNSIGNED NOT NULL,
  order_id BIGINT UNSIGNED NOT NULL,
  receiver_cipher VARBINARY(512) NOT NULL,
  phone_cipher VARBINARY(512) NOT NULL,
  phone_hash BINARY(32) NOT NULL,
  province_code VARCHAR(16) NOT NULL,
  city_code VARCHAR(16) NOT NULL,
  district_code VARCHAR(16) NOT NULL,
  detail_cipher VARBINARY(1024) NOT NULL,
  snapshot_hash BINARY(32) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_order_address_order (order_id),
  CONSTRAINT fk_mall_order_address_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Immutable encrypted order-address snapshot';

CREATE TABLE mall_order_item (
  id BIGINT UNSIGNED NOT NULL,
  order_id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NOT NULL,
  sku_id BIGINT UNSIGNED NOT NULL,
  product_no_snapshot VARCHAR(32) NOT NULL,
  sku_code_snapshot VARCHAR(64) NOT NULL,
  title_snapshot VARCHAR(200) NOT NULL,
  spec_snapshot JSON NOT NULL,
  image_object_key_snapshot VARCHAR(512) NULL,
  unit_price DECIMAL(12,2) NOT NULL,
  quantity INT UNSIGNED NOT NULL,
  discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  line_amount DECIMAL(12,2) NOT NULL,
  shipped_qty INT UNSIGNED NOT NULL DEFAULT 0,
  after_sale_qty INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mall_order_item_order (order_id, id),
  KEY idx_mall_order_item_sku_time (sku_id, created_at),
  KEY idx_mall_order_item_product (product_id),
  CONSTRAINT ck_mall_order_item_amounts CHECK
    (unit_price >= 0 AND quantity > 0 AND discount_amount >= 0 AND
     line_amount >= 0 AND
     line_amount = unit_price * quantity - discount_amount),
  CONSTRAINT ck_mall_order_item_shipped CHECK (shipped_qty <= quantity),
  CONSTRAINT ck_mall_order_item_after_sale CHECK (after_sale_qty <= quantity),
  CONSTRAINT fk_mall_order_item_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_order_item_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_order_item_sku FOREIGN KEY (sku_id)
    REFERENCES mall_sku(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Immutable order line snapshots';

CREATE TABLE mall_order_status_log (
  id BIGINT UNSIGNED NOT NULL,
  order_id BIGINT UNSIGNED NOT NULL,
  from_status VARCHAR(32) NULL,
  to_status VARCHAR(32) NOT NULL,
  actor_user_id BIGINT UNSIGNED NULL,
  actor_type VARCHAR(16) NOT NULL DEFAULT 'SYSTEM',
  accepted TINYINT(1) NOT NULL DEFAULT 1,
  reason VARCHAR(500) NULL,
  trace_id CHAR(26) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mall_order_status_log_order (order_id, created_at, id),
  KEY idx_mall_order_status_log_trace (trace_id),
  CONSTRAINT ck_mall_order_status_log_from CHECK
    (from_status IS NULL OR from_status IN
      ('PENDING_PAYMENT', 'PAID', 'PICKING', 'SHIPPED',
       'COMPLETED', 'CANCELLED', 'AFTER_SALE')),
  CONSTRAINT ck_mall_order_status_log_to CHECK
    (to_status IN ('PENDING_PAYMENT', 'PAID', 'PICKING', 'SHIPPED',
                   'COMPLETED', 'CANCELLED', 'AFTER_SALE')),
  CONSTRAINT ck_mall_order_status_log_actor CHECK
    (actor_type IN ('USER', 'STAFF', 'SYSTEM', 'CALLBACK')),
  CONSTRAINT ck_mall_order_status_log_accepted CHECK (accepted IN (0, 1)),
  CONSTRAINT fk_mall_order_status_log_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_order_status_log_actor FOREIGN KEY (actor_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Append-only order state transitions';

CREATE TABLE mall_payment (
  id BIGINT UNSIGNED NOT NULL,
  payment_no VARCHAR(32) NOT NULL,
  order_id BIGINT UNSIGNED NOT NULL,
  method VARCHAR(32) NOT NULL DEFAULT 'MOCK',
  status VARCHAR(32) NOT NULL DEFAULT 'INIT',
  success_order_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN status = 'SUCCESS' THEN order_id ELSE NULL END) STORED,
  amount DECIMAL(12,2) NOT NULL,
  idempotency_key VARCHAR(64) NOT NULL,
  external_txn_no VARCHAR(64) NULL,
  request_hash BINARY(32) NOT NULL,
  response_code VARCHAR(64) NULL,
  paid_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_payment_no (payment_no),
  UNIQUE KEY uk_mall_payment_idempotency (idempotency_key),
  UNIQUE KEY uk_mall_payment_external_txn (external_txn_no),
  UNIQUE KEY uk_mall_payment_success_order (success_order_guard),
  KEY idx_mall_payment_order_status (order_id, status, created_at),
  CONSTRAINT ck_mall_payment_method CHECK (method = 'MOCK'),
  CONSTRAINT ck_mall_payment_status CHECK
    (status IN ('INIT', 'PROCESSING', 'SUCCESS', 'FAILED', 'CANCELLED')),
  CONSTRAINT ck_mall_payment_amount CHECK (amount >= 0),
  CONSTRAINT ck_mall_payment_paid_at CHECK
    ((status = 'SUCCESS' AND paid_at IS NOT NULL) OR status <> 'SUCCESS'),
  CONSTRAINT fk_mall_payment_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Idempotent mock-payment attempts';

CREATE TABLE mall_inventory (
  id BIGINT UNSIGNED NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  sku_id BIGINT UNSIGNED NOT NULL,
  on_hand_qty INT UNSIGNED NOT NULL DEFAULT 0,
  reserved_qty INT UNSIGNED NOT NULL DEFAULT 0,
  available_qty INT UNSIGNED GENERATED ALWAYS AS
    (on_hand_qty - reserved_qty) STORED,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_inventory_warehouse_sku (warehouse_id, sku_id),
  KEY idx_mall_inventory_sku_warehouse (sku_id, warehouse_id),
  KEY idx_mall_inventory_available (warehouse_id, available_qty, sku_id),
  CONSTRAINT ck_mall_inventory_reserved CHECK (reserved_qty <= on_hand_qty),
  CONSTRAINT fk_mall_inventory_warehouse FOREIGN KEY (warehouse_id)
    REFERENCES mall_warehouse(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_inventory_sku FOREIGN KEY (sku_id)
    REFERENCES mall_sku(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Warehouse-SKU stock balances';

CREATE TABLE mall_inventory_log (
  id BIGINT UNSIGNED NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  sku_id BIGINT UNSIGNED NOT NULL,
  order_id BIGINT UNSIGNED NULL,
  biz_type VARCHAR(32) NOT NULL,
  idempotency_key VARCHAR(64) NOT NULL,
  delta_on_hand INT NOT NULL DEFAULT 0,
  delta_reserved INT NOT NULL DEFAULT 0,
  before_on_hand INT UNSIGNED NOT NULL,
  after_on_hand INT UNSIGNED NOT NULL,
  before_reserved INT UNSIGNED NOT NULL,
  after_reserved INT UNSIGNED NOT NULL,
  reason VARCHAR(500) NOT NULL,
  actor_user_id BIGINT UNSIGNED NULL,
  trace_id CHAR(26) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_inventory_log_idempotency (idempotency_key),
  KEY idx_mall_inventory_log_sku_time (sku_id, created_at),
  KEY idx_mall_inventory_log_order_time (order_id, created_at),
  KEY idx_mall_inventory_log_trace (trace_id),
  KEY idx_mall_inventory_log_warehouse (warehouse_id, created_at),
  CONSTRAINT ck_mall_inventory_log_type CHECK
    (biz_type IN ('RESERVE', 'RELEASE', 'SHIP_DEDUCT', 'ADJUST', 'RETURN_IN')),
  CONSTRAINT ck_mall_inventory_log_delta CHECK
    (delta_on_hand <> 0 OR delta_reserved <> 0),
  CONSTRAINT ck_mall_inventory_log_on_hand CHECK
    (CAST(after_on_hand AS SIGNED) =
     CAST(before_on_hand AS SIGNED) + delta_on_hand),
  CONSTRAINT ck_mall_inventory_log_reserved CHECK
    (CAST(after_reserved AS SIGNED) =
     CAST(before_reserved AS SIGNED) + delta_reserved AND
     after_reserved <= after_on_hand),
  CONSTRAINT fk_mall_inventory_log_warehouse FOREIGN KEY (warehouse_id)
    REFERENCES mall_warehouse(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_inventory_log_sku FOREIGN KEY (sku_id)
    REFERENCES mall_sku(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_inventory_log_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_inventory_log_actor FOREIGN KEY (actor_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Append-only inventory ledger';

CREATE TABLE mall_shipment (
  id BIGINT UNSIGNED NOT NULL,
  shipment_no VARCHAR(32) NOT NULL,
  order_id BIGINT UNSIGNED NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'CREATED',
  carrier_code VARCHAR(32) NULL,
  carrier_name VARCHAR(64) NULL,
  tracking_no VARCHAR(64) NULL,
  shipped_at DATETIME(3) NULL,
  delivered_at DATETIME(3) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_shipment_no (shipment_no),
  UNIQUE KEY uk_mall_shipment_tracking (tracking_no),
  KEY idx_mall_shipment_order_status (order_id, status),
  KEY idx_mall_shipment_warehouse_status (warehouse_id, status, created_at),
  CONSTRAINT ck_mall_shipment_status CHECK
    (status IN ('CREATED', 'PICKING', 'SHIPPED', 'IN_TRANSIT',
                'DELIVERED', 'EXCEPTION')),
  CONSTRAINT ck_mall_shipment_times CHECK
    (delivered_at IS NULL OR shipped_at IS NULL OR delivered_at >= shipped_at),
  CONSTRAINT fk_mall_shipment_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_shipment_warehouse FOREIGN KEY (warehouse_id)
    REFERENCES mall_warehouse(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Order shipments';

CREATE TABLE mall_shipment_item (
  shipment_id BIGINT UNSIGNED NOT NULL,
  order_item_id BIGINT UNSIGNED NOT NULL,
  quantity INT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (shipment_id, order_item_id),
  KEY idx_mall_shipment_item_order_item (order_item_id),
  CONSTRAINT ck_mall_shipment_item_quantity CHECK (quantity > 0),
  CONSTRAINT fk_mall_shipment_item_shipment FOREIGN KEY (shipment_id)
    REFERENCES mall_shipment(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_shipment_item_order_item FOREIGN KEY (order_item_id)
    REFERENCES mall_order_item(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Shipment-to-order-item mapping';

CREATE TABLE mall_shipment_event (
  id BIGINT UNSIGNED NOT NULL,
  shipment_id BIGINT UNSIGNED NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  event_time DATETIME(3) NOT NULL,
  location VARCHAR(255) NULL,
  description VARCHAR(500) NOT NULL,
  visible_to_user TINYINT(1) NOT NULL DEFAULT 1,
  source VARCHAR(64) NOT NULL DEFAULT 'MALL',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mall_shipment_event_timeline (shipment_id, event_time, id),
  CONSTRAINT ck_mall_shipment_event_type CHECK
    (event_type IN ('CREATED', 'PICKED', 'SHIPPED', 'TRANSIT',
                    'DELIVERED', 'EXCEPTION')),
  CONSTRAINT ck_mall_shipment_event_visible CHECK (visible_to_user IN (0, 1)),
  CONSTRAINT ck_mall_shipment_event_source CHECK
    (source IN ('MALL', 'MOCK_LOGISTICS', 'MCP')),
  CONSTRAINT fk_mall_shipment_event_shipment FOREIGN KEY (shipment_id)
    REFERENCES mall_shipment(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Append-only shipment timeline';

CREATE TABLE mall_order_exception (
  id BIGINT UNSIGNED NOT NULL,
  order_id BIGINT UNSIGNED NOT NULL,
  exception_type VARCHAR(32) NOT NULL,
  severity VARCHAR(16) NOT NULL DEFAULT 'MEDIUM',
  status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
  description VARCHAR(1000) NOT NULL,
  owner_user_id BIGINT UNSIGNED NULL,
  resolved_at DATETIME(3) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mall_order_exception_order (order_id, status),
  KEY idx_mall_order_exception_queue (status, severity, created_at),
  CONSTRAINT ck_mall_order_exception_type CHECK
    (exception_type IN ('OUT_OF_STOCK', 'ADDRESS_ERROR',
                        'LOGISTICS_FAILURE', 'OTHER')),
  CONSTRAINT ck_mall_order_exception_severity CHECK
    (severity IN ('LOW', 'MEDIUM', 'HIGH')),
  CONSTRAINT ck_mall_order_exception_status CHECK
    (status IN ('OPEN', 'PAUSED', 'RESOLVED', 'CLOSED')),
  CONSTRAINT fk_mall_order_exception_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_order_exception_owner FOREIGN KEY (owner_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Order fulfillment exceptions';

CREATE TABLE mall_after_sale (
  id BIGINT UNSIGNED NOT NULL,
  after_sale_no VARCHAR(32) NOT NULL,
  order_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  type VARCHAR(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'SUBMITTED',
  reason VARCHAR(255) NOT NULL,
  description VARCHAR(2000) NULL,
  requested_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  approved_amount DECIMAL(12,2) NULL,
  reviewed_by BIGINT UNSIGNED NULL,
  reviewed_at DATETIME(3) NULL,
  result_text VARCHAR(1000) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_after_sale_no (after_sale_no),
  KEY idx_mall_after_sale_order_status (order_id, status),
  KEY idx_mall_after_sale_user_status (user_id, status, created_at),
  CONSTRAINT ck_mall_after_sale_type CHECK
    (type IN ('RETURN_REFUND', 'REFUND_ONLY')),
  CONSTRAINT ck_mall_after_sale_status CHECK
    (status IN ('SUBMITTED', 'REVIEWING', 'APPROVED', 'REJECTED',
                'RETURNING', 'RECEIVED', 'REFUND_PLACEHOLDER',
                'COMPLETED', 'CLOSED')),
  CONSTRAINT ck_mall_after_sale_amounts CHECK
    (requested_amount >= 0 AND
     (approved_amount IS NULL OR approved_amount >= 0)),
  CONSTRAINT fk_mall_after_sale_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_after_sale_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_after_sale_reviewer FOREIGN KEY (reviewed_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Simplified after-sale requests';

CREATE TABLE mall_after_sale_item (
  after_sale_id BIGINT UNSIGNED NOT NULL,
  order_item_id BIGINT UNSIGNED NOT NULL,
  quantity INT UNSIGNED NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (after_sale_id, order_item_id),
  KEY idx_mall_after_sale_item_order_item (order_item_id),
  CONSTRAINT ck_mall_after_sale_item_quantity CHECK (quantity > 0),
  CONSTRAINT ck_mall_after_sale_item_amount CHECK (amount >= 0),
  CONSTRAINT fk_mall_after_sale_item_after_sale FOREIGN KEY (after_sale_id)
    REFERENCES mall_after_sale(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_after_sale_item_order_item FOREIGN KEY (order_item_id)
    REFERENCES mall_order_item(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='After-sale order-line mapping';

CREATE TABLE mall_after_sale_attachment (
  id BIGINT UNSIGNED NOT NULL,
  after_sale_id BIGINT UNSIGNED NOT NULL,
  file_id BIGINT UNSIGNED NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_after_sale_attachment_file (after_sale_id, file_id),
  CONSTRAINT fk_mall_after_sale_attachment_sale FOREIGN KEY (after_sale_id)
    REFERENCES mall_after_sale(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_after_sale_attachment_file FOREIGN KEY (file_id)
    REFERENCES sys_file_object(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='After-sale private attachments';

CREATE TABLE mall_after_sale_event (
  id BIGINT UNSIGNED NOT NULL,
  after_sale_id BIGINT UNSIGNED NOT NULL,
  from_status VARCHAR(32) NULL,
  to_status VARCHAR(32) NOT NULL,
  actor_user_id BIGINT UNSIGNED NULL,
  note VARCHAR(1000) NULL,
  trace_id CHAR(26) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mall_after_sale_event_timeline (after_sale_id, created_at, id),
  KEY idx_mall_after_sale_event_trace (trace_id),
  CONSTRAINT ck_mall_after_sale_event_from CHECK
    (from_status IS NULL OR from_status IN
      ('SUBMITTED', 'REVIEWING', 'APPROVED', 'REJECTED', 'RETURNING',
       'RECEIVED', 'REFUND_PLACEHOLDER', 'COMPLETED', 'CLOSED')),
  CONSTRAINT ck_mall_after_sale_event_to CHECK
    (to_status IN ('SUBMITTED', 'REVIEWING', 'APPROVED', 'REJECTED',
                   'RETURNING', 'RECEIVED', 'REFUND_PLACEHOLDER',
                   'COMPLETED', 'CLOSED')),
  CONSTRAINT fk_mall_after_sale_event_sale FOREIGN KEY (after_sale_id)
    REFERENCES mall_after_sale(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_after_sale_event_actor FOREIGN KEY (actor_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Append-only after-sale timeline';

CREATE TABLE mall_product_review (
  id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NOT NULL,
  sku_id BIGINT UNSIGNED NOT NULL,
  order_item_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  rating TINYINT UNSIGNED NOT NULL,
  content VARCHAR(2000) NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  reply_text VARCHAR(1000) NULL,
  replied_by BIGINT UNSIGNED NULL,
  replied_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_product_review_order_item (order_item_id),
  KEY idx_mall_product_review_product (product_id, status, created_at),
  KEY idx_mall_product_review_user (user_id, created_at),
  KEY idx_mall_product_review_sku (sku_id),
  CONSTRAINT ck_mall_product_review_rating CHECK (rating BETWEEN 1 AND 5),
  CONSTRAINT ck_mall_product_review_status CHECK
    (status IN ('PENDING', 'APPROVED', 'REJECTED', 'HIDDEN')),
  CONSTRAINT fk_mall_product_review_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_review_sku FOREIGN KEY (sku_id)
    REFERENCES mall_sku(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_review_order_item FOREIGN KEY (order_item_id)
    REFERENCES mall_order_item(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_review_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_product_review_replier FOREIGN KEY (replied_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Optional verified-purchase reviews';

CREATE TABLE mall_review_media (
  id BIGINT UNSIGNED NOT NULL,
  review_id BIGINT UNSIGNED NOT NULL,
  file_id BIGINT UNSIGNED NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mall_review_media_file (review_id, file_id),
  KEY idx_mall_review_media_sort (review_id, sort_order),
  CONSTRAINT fk_mall_review_media_review FOREIGN KEY (review_id)
    REFERENCES mall_product_review(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mall_review_media_file FOREIGN KEY (file_id)
    REFERENCES sys_file_object(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Optional review media';

-- ============================================================
-- 4. AI model, prompt and MCP registries
-- ============================================================

CREATE TABLE ai_model_profile (
  id BIGINT UNSIGNED NOT NULL,
  profile_code VARCHAR(64) NOT NULL,
  provider VARCHAR(32) NOT NULL DEFAULT 'EXTERNAL_API',
  capability VARCHAR(16) NOT NULL,
  model_name VARCHAR(128) NOT NULL,
  base_url_config_key VARCHAR(128) NULL,
  embedding_dims SMALLINT UNSIGNED NULL,
  context_window INT UNSIGNED NULL,
  options_json JSON NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_model_profile_code (profile_code),
  CONSTRAINT ck_ai_model_profile_provider CHECK (provider IN ('EXTERNAL_API')),
  CONSTRAINT ck_ai_model_profile_capability CHECK
    (capability IN ('CHAT', 'EMBEDDING')),
  CONSTRAINT ck_ai_model_profile_dims CHECK
    ((capability = 'EMBEDDING' AND embedding_dims IS NOT NULL AND embedding_dims > 0) OR
     (capability = 'CHAT' AND embedding_dims IS NULL)),
  CONSTRAINT ck_ai_model_profile_status CHECK
    (status IN ('ACTIVE', 'DISABLED')),
  CONSTRAINT fk_ai_model_profile_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Versioned chat and embedding model profiles';

CREATE TABLE ai_prompt_template (
  id BIGINT UNSIGNED NOT NULL,
  template_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  purpose VARCHAR(500) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_prompt_template_code (template_code),
  CONSTRAINT ck_ai_prompt_template_status CHECK
    (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT fk_ai_prompt_template_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Stable prompt-template identities';

CREATE TABLE ai_prompt_version (
  id BIGINT UNSIGNED NOT NULL,
  template_id BIGINT UNSIGNED NOT NULL,
  version_no INT UNSIGNED NOT NULL,
  content MEDIUMTEXT NOT NULL,
  content_hash BINARY(32) NOT NULL,
  variables_schema JSON NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  active_template_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN status = 'ACTIVE' THEN template_id ELSE NULL END) STORED,
  created_by BIGINT UNSIGNED NOT NULL,
  approved_by BIGINT UNSIGNED NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  activated_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_prompt_version_no (template_id, version_no),
  UNIQUE KEY uk_ai_prompt_version_active (active_template_guard),
  CONSTRAINT ck_ai_prompt_version_status CHECK
    (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
  CONSTRAINT fk_ai_prompt_version_template FOREIGN KEY (template_id)
    REFERENCES ai_prompt_template(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_prompt_version_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_prompt_version_approver FOREIGN KEY (approved_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Immutable prompt versions with one active version';

CREATE TABLE ai_mcp_tool (
  id BIGINT UNSIGNED NOT NULL,
  tool_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  description VARCHAR(1000) NOT NULL,
  readonly_flag TINYINT(1) NOT NULL DEFAULT 1,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_mcp_tool_code (tool_code),
  CONSTRAINT ck_ai_mcp_tool_readonly CHECK (readonly_flag = 1),
  CONSTRAINT ck_ai_mcp_tool_status CHECK (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT fk_ai_mcp_tool_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Read-only MCP tool allowlist';

CREATE TABLE ai_mcp_tool_version (
  id BIGINT UNSIGNED NOT NULL,
  tool_id BIGINT UNSIGNED NOT NULL,
  version_no INT UNSIGNED NOT NULL,
  input_schema JSON NOT NULL,
  output_schema JSON NOT NULL,
  endpoint_code VARCHAR(64) NOT NULL,
  timeout_ms INT UNSIGNED NOT NULL DEFAULT 3000,
  retry_limit TINYINT UNSIGNED NOT NULL DEFAULT 0,
  concurrency_limit SMALLINT UNSIGNED NOT NULL DEFAULT 2,
  cache_ttl_seconds SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  redaction_rules_json JSON NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  active_tool_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN status = 'ACTIVE' THEN tool_id ELSE NULL END) STORED,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  activated_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_mcp_tool_version_no (tool_id, version_no),
  UNIQUE KEY uk_ai_mcp_tool_version_active (active_tool_guard),
  CONSTRAINT ck_ai_mcp_tool_version_timeout CHECK
    (timeout_ms BETWEEN 100 AND 3000),
  CONSTRAINT ck_ai_mcp_tool_version_retry CHECK (retry_limit BETWEEN 0 AND 2),
  CONSTRAINT ck_ai_mcp_tool_version_concurrency CHECK
    (concurrency_limit BETWEEN 1 AND 20),
  CONSTRAINT ck_ai_mcp_tool_version_cache CHECK
    (cache_ttl_seconds BETWEEN 0 AND 300),
  CONSTRAINT ck_ai_mcp_tool_version_status CHECK
    (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
  CONSTRAINT fk_ai_mcp_tool_version_tool FOREIGN KEY (tool_id)
    REFERENCES ai_mcp_tool(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_mcp_tool_version_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Versioned MCP schemas and execution policy';

CREATE TABLE ai_mcp_tool_role (
  tool_id BIGINT UNSIGNED NOT NULL,
  role_id BIGINT UNSIGNED NOT NULL,
  granted_by BIGINT UNSIGNED NOT NULL,
  granted_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (tool_id, role_id),
  KEY idx_ai_mcp_tool_role_role (role_id, tool_id),
  CONSTRAINT fk_ai_mcp_tool_role_tool FOREIGN KEY (tool_id)
    REFERENCES ai_mcp_tool(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_mcp_tool_role_role FOREIGN KEY (role_id)
    REFERENCES sys_role(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_mcp_tool_role_granter FOREIGN KEY (granted_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='MCP tool role allowlist';

-- ============================================================
-- 5. Knowledge, FAQ, RAG sessions and evidence
-- ============================================================

CREATE TABLE ai_knowledge_source (
  id BIGINT UNSIGNED NOT NULL,
  source_code VARCHAR(64) NOT NULL,
  product_id BIGINT UNSIGNED NULL,
  source_type VARCHAR(32) NOT NULL,
  title VARCHAR(255) NOT NULL,
  description VARCHAR(1000) NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  created_by BIGINT UNSIGNED NOT NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_knowledge_source_code (source_code),
  KEY idx_ai_knowledge_source_product (product_id, status),
  CONSTRAINT ck_ai_knowledge_source_type CHECK
    (source_type IN ('MANUAL', 'FAQ', 'PRODUCT_SPEC',
                     'AFTER_SALE_POLICY', 'OTHER')),
  CONSTRAINT ck_ai_knowledge_source_status CHECK
    (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT fk_ai_knowledge_source_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_knowledge_source_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Stable logical knowledge sources';

CREATE TABLE ai_knowledge_version (
  id BIGINT UNSIGNED NOT NULL,
  source_id BIGINT UNSIGNED NOT NULL,
  version_no INT UNSIGNED NOT NULL,
  file_id BIGINT UNSIGNED NOT NULL,
  content_hash BINARY(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'UPLOADED',
  active_source_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN status = 'ACTIVE' THEN source_id ELSE NULL END) STORED,
  parser_version VARCHAR(64) NULL,
  embedding_model_profile_id BIGINT UNSIGNED NULL,
  page_count INT UNSIGNED NOT NULL DEFAULT 0,
  char_count INT UNSIGNED NOT NULL DEFAULT 0,
  chunk_count INT UNSIGNED NOT NULL DEFAULT 0,
  error_code VARCHAR(64) NULL,
  error_message VARCHAR(2000) NULL,
  published_by BIGINT UNSIGNED NULL,
  published_at DATETIME(3) NULL,
  disabled_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_knowledge_version_no (source_id, version_no),
  UNIQUE KEY uk_ai_knowledge_version_hash (source_id, content_hash),
  UNIQUE KEY uk_ai_knowledge_version_active (active_source_guard),
  KEY idx_ai_knowledge_version_status (status, updated_at),
  CONSTRAINT ck_ai_knowledge_version_status CHECK
    (status IN ('UPLOADED', 'PARSING', 'INDEXING', 'ACTIVE', 'FAILED',
                'NEEDS_REVIEW', 'DISABLED')),
  CONSTRAINT fk_ai_knowledge_version_source FOREIGN KEY (source_id)
    REFERENCES ai_knowledge_source(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_knowledge_version_file FOREIGN KEY (file_id)
    REFERENCES sys_file_object(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_knowledge_version_model FOREIGN KEY (embedding_model_profile_id)
    REFERENCES ai_model_profile(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_knowledge_version_publisher FOREIGN KEY (published_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Immutable knowledge-file versions';

CREATE TABLE ai_knowledge_chunk (
  id BIGINT UNSIGNED NOT NULL,
  source_id BIGINT UNSIGNED NOT NULL,
  knowledge_version_id BIGINT UNSIGNED NOT NULL,
  chunk_no INT UNSIGNED NOT NULL,
  es_doc_id VARCHAR(128) NOT NULL,
  page_from INT UNSIGNED NULL,
  page_to INT UNSIGNED NULL,
  token_count INT UNSIGNED NOT NULL DEFAULT 0,
  content_hash BINARY(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'INDEXED',
  indexed_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_knowledge_chunk_version_no (knowledge_version_id, chunk_no),
  UNIQUE KEY uk_ai_knowledge_chunk_es_doc (es_doc_id),
  KEY idx_ai_knowledge_chunk_source (source_id, status),
  KEY idx_ai_knowledge_chunk_hash (content_hash),
  CONSTRAINT ck_ai_knowledge_chunk_pages CHECK
    (page_to IS NULL OR page_from IS NULL OR page_to >= page_from),
  CONSTRAINT ck_ai_knowledge_chunk_status CHECK
    (status IN ('INDEXED', 'DELETED', 'FAILED')),
  CONSTRAINT fk_ai_knowledge_chunk_source FOREIGN KEY (source_id)
    REFERENCES ai_knowledge_source(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_knowledge_chunk_version FOREIGN KEY (knowledge_version_id)
    REFERENCES ai_knowledge_version(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='ES knowledge-chunk identity and provenance only';

CREATE TABLE ai_faq (
  id BIGINT UNSIGNED NOT NULL,
  faq_code VARCHAR(64) NOT NULL,
  product_id BIGINT UNSIGNED NULL,
  title VARCHAR(255) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  created_by BIGINT UNSIGNED NOT NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_faq_code (faq_code),
  KEY idx_ai_faq_product_status (product_id, status),
  CONSTRAINT ck_ai_faq_status CHECK (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT fk_ai_faq_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_faq_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Stable FAQ identities';

CREATE TABLE ai_faq_version (
  id BIGINT UNSIGNED NOT NULL,
  faq_id BIGINT UNSIGNED NOT NULL,
  version_no INT UNSIGNED NOT NULL,
  question VARCHAR(1000) NOT NULL,
  answer TEXT NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  active_faq_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN status = 'ACTIVE' THEN faq_id ELSE NULL END) STORED,
  knowledge_version_id BIGINT UNSIGNED NULL,
  effective_from DATETIME(3) NULL,
  effective_to DATETIME(3) NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  approved_by BIGINT UNSIGNED NULL,
  approved_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_faq_version_no (faq_id, version_no),
  UNIQUE KEY uk_ai_faq_version_active (active_faq_guard),
  CONSTRAINT ck_ai_faq_version_status CHECK
    (status IN ('DRAFT', 'PENDING_REVIEW', 'ACTIVE', 'DISABLED')),
  CONSTRAINT ck_ai_faq_version_time CHECK
    (effective_to IS NULL OR effective_from IS NULL OR
     effective_to > effective_from),
  CONSTRAINT fk_ai_faq_version_faq FOREIGN KEY (faq_id)
    REFERENCES ai_faq(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_faq_version_knowledge FOREIGN KEY (knowledge_version_id)
    REFERENCES ai_knowledge_version(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_faq_version_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_faq_version_approver FOREIGN KEY (approved_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Versioned FAQ question-answer content';

CREATE TABLE ai_chat_session (
  id BIGINT UNSIGNED NOT NULL,
  session_no CHAR(26) NOT NULL,
  user_id BIGINT UNSIGNED NULL,
  guest_key_hash BINARY(32) NULL,
  product_id BIGINT UNSIGNED NULL,
  title VARCHAR(255) NOT NULL DEFAULT 'New session',
  status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  ai_paused TINYINT(1) NOT NULL DEFAULT 0,
  last_message_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  expires_at DATETIME(3) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_chat_session_no (session_no),
  KEY idx_ai_chat_session_user_recent (user_id, last_message_at, id),
  KEY idx_ai_chat_session_product (product_id),
  CONSTRAINT ck_ai_chat_session_owner CHECK
    (user_id IS NOT NULL OR guest_key_hash IS NOT NULL),
  CONSTRAINT ck_ai_chat_session_status CHECK
    (status IN ('ACTIVE', 'CLOSED', 'DELETED')),
  CONSTRAINT ck_ai_chat_session_paused CHECK (ai_paused IN (0, 1)),
  CONSTRAINT fk_ai_chat_session_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_chat_session_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='RAG conversation sessions';

CREATE TABLE ai_chat_message (
  id BIGINT UNSIGNED NOT NULL,
  message_no CHAR(26) NOT NULL,
  session_id BIGINT UNSIGNED NOT NULL,
  sequence_no INT UNSIGNED NOT NULL,
  sender_type VARCHAR(16) NOT NULL,
  sender_user_id BIGINT UNSIGNED NULL,
  content MEDIUMTEXT NOT NULL,
  content_hash BINARY(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'COMPLETED',
  trace_id CHAR(26) NULL,
  token_count INT UNSIGNED NOT NULL DEFAULT 0,
  metadata_json JSON NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_chat_message_no (message_no),
  UNIQUE KEY uk_ai_chat_message_sequence (session_id, sequence_no),
  KEY idx_ai_chat_message_timeline (session_id, created_at, id),
  KEY idx_ai_chat_message_trace (trace_id),
  KEY idx_ai_chat_message_sender (sender_user_id),
  CONSTRAINT ck_ai_chat_message_sender CHECK
    (sender_type IN ('USER', 'ASSISTANT', 'AGENT', 'SYSTEM')),
  CONSTRAINT ck_ai_chat_message_status CHECK
    (status IN ('PENDING', 'STREAMING', 'COMPLETED', 'FAILED', 'CANCELLED')),
  CONSTRAINT fk_ai_chat_message_session FOREIGN KEY (session_id)
    REFERENCES ai_chat_session(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_chat_message_sender FOREIGN KEY (sender_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Conversation message timeline';

CREATE TABLE ai_message_citation (
  id BIGINT UNSIGNED NOT NULL,
  message_id BIGINT UNSIGNED NOT NULL,
  source_id BIGINT UNSIGNED NULL,
  knowledge_version_id BIGINT UNSIGNED NULL,
  chunk_id BIGINT UNSIGNED NULL,
  product_id BIGINT UNSIGNED NULL,
  ordinal SMALLINT UNSIGNED NOT NULL,
  page_no INT UNSIGNED NULL,
  source_title_snapshot VARCHAR(255) NOT NULL,
  source_version_snapshot INT UNSIGNED NULL,
  quote_snapshot TEXT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_message_citation_ordinal (message_id, ordinal),
  KEY idx_ai_message_citation_source (source_id, created_at),
  KEY idx_ai_message_citation_version (knowledge_version_id),
  KEY idx_ai_message_citation_chunk (chunk_id),
  KEY idx_ai_message_citation_product (product_id),
  CONSTRAINT ck_ai_message_citation_ordinal CHECK (ordinal > 0),
  CONSTRAINT fk_ai_message_citation_message FOREIGN KEY (message_id)
    REFERENCES ai_chat_message(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_message_citation_source FOREIGN KEY (source_id)
    REFERENCES ai_knowledge_source(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_message_citation_version FOREIGN KEY (knowledge_version_id)
    REFERENCES ai_knowledge_version(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_message_citation_chunk FOREIGN KEY (chunk_id)
    REFERENCES ai_knowledge_chunk(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_message_citation_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Stable answer citations and short evidence snapshots';

CREATE TABLE ai_message_feedback (
  id BIGINT UNSIGNED NOT NULL,
  message_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NULL,
  guest_key_hash BINARY(32) NULL,
  rating TINYINT NOT NULL,
  reason_code VARCHAR(32) NULL,
  comment VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_message_feedback_message (message_id),
  KEY idx_ai_message_feedback_rating (rating, created_at),
  KEY idx_ai_message_feedback_user (user_id),
  CONSTRAINT ck_ai_message_feedback_owner CHECK
    (user_id IS NOT NULL OR guest_key_hash IS NOT NULL),
  CONSTRAINT ck_ai_message_feedback_rating CHECK (rating IN (-1, 1)),
  CONSTRAINT ck_ai_message_feedback_reason CHECK
    (reason_code IS NULL OR reason_code IN
      ('NOT_RELEVANT', 'FACTUAL_ERROR', 'OUTDATED', 'TOOL_ERROR',
       'UNSAFE', 'OTHER')),
  CONSTRAINT fk_ai_message_feedback_message FOREIGN KEY (message_id)
    REFERENCES ai_chat_message(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_message_feedback_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='One owner feedback record per assistant answer';

CREATE TABLE ai_trace (
  id BIGINT UNSIGNED NOT NULL,
  trace_id CHAR(26) NOT NULL,
  session_id BIGINT UNSIGNED NULL,
  user_id BIGINT UNSIGNED NULL,
  user_message_id BIGINT UNSIGNED NULL,
  assistant_message_id BIGINT UNSIGNED NULL,
  route VARCHAR(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'RECEIVED',
  query_hash BINARY(32) NOT NULL,
  chat_model_profile_id BIGINT UNSIGNED NULL,
  embedding_model_profile_id BIGINT UNSIGNED NULL,
  prompt_version_id BIGINT UNSIGNED NULL,
  index_version VARCHAR(64) NULL,
  retrieval_top_k SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  evidence_count SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  tool_count SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  retrieval_ms INT UNSIGNED NOT NULL DEFAULT 0,
  tool_ms INT UNSIGNED NOT NULL DEFAULT 0,
  first_token_ms INT UNSIGNED NOT NULL DEFAULT 0,
  generation_ms INT UNSIGNED NOT NULL DEFAULT 0,
  total_ms INT UNSIGNED NOT NULL DEFAULT 0,
  input_tokens INT UNSIGNED NOT NULL DEFAULT 0,
  output_tokens INT UNSIGNED NOT NULL DEFAULT 0,
  error_code VARCHAR(64) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  completed_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_trace_id (trace_id),
  KEY idx_ai_trace_user_time (user_id, created_at),
  KEY idx_ai_trace_status_route (status, route, created_at),
  KEY idx_ai_trace_time (created_at, id),
  KEY idx_ai_trace_session (session_id),
  KEY idx_ai_trace_user_message (user_message_id),
  KEY idx_ai_trace_assistant_message (assistant_message_id),
  KEY idx_ai_trace_chat_model (chat_model_profile_id),
  KEY idx_ai_trace_embedding_model (embedding_model_profile_id),
  KEY idx_ai_trace_prompt (prompt_version_id),
  CONSTRAINT ck_ai_trace_route CHECK
    (route IN ('KNOWLEDGE', 'SEARCH', 'REALTIME_PRODUCT', 'ORDER',
               'DELIVERY', 'MIXED', 'HUMAN')),
  CONSTRAINT ck_ai_trace_status CHECK
    (status IN ('RECEIVED', 'RETRIEVING', 'TOOL_CALLING', 'GENERATING',
                'COMPLETED', 'DEGRADED', 'FAILED', 'CANCELLED')),
  CONSTRAINT ck_ai_trace_completion CHECK
    (completed_at IS NULL OR completed_at >= created_at),
  CONSTRAINT fk_ai_trace_session FOREIGN KEY (session_id)
    REFERENCES ai_chat_session(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_trace_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_trace_user_message FOREIGN KEY (user_message_id)
    REFERENCES ai_chat_message(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_trace_assistant_message FOREIGN KEY (assistant_message_id)
    REFERENCES ai_chat_message(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_trace_chat_model FOREIGN KEY (chat_model_profile_id)
    REFERENCES ai_model_profile(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_trace_embedding_model FOREIGN KEY (embedding_model_profile_id)
    REFERENCES ai_model_profile(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_trace_prompt FOREIGN KEY (prompt_version_id)
    REFERENCES ai_prompt_version(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Redacted end-to-end AI request traces';

CREATE TABLE ai_retrieval_hit (
  id BIGINT UNSIGNED NOT NULL,
  trace_pk BIGINT UNSIGNED NOT NULL,
  retriever_type VARCHAR(16) NOT NULL,
  rank_no SMALLINT UNSIGNED NOT NULL,
  chunk_id BIGINT UNSIGNED NULL,
  source_id BIGINT UNSIGNED NULL,
  product_id BIGINT UNSIGNED NULL,
  score DECIMAL(12,8) NOT NULL DEFAULT 0,
  selected_for_prompt TINYINT(1) NOT NULL DEFAULT 0,
  page_no INT UNSIGNED NULL,
  content_hash BINARY(32) NULL,
  metadata_json JSON NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_retrieval_hit_rank (trace_pk, retriever_type, rank_no),
  KEY idx_ai_retrieval_hit_source (source_id, created_at),
  KEY idx_ai_retrieval_hit_chunk (chunk_id),
  KEY idx_ai_retrieval_hit_product (product_id),
  CONSTRAINT ck_ai_retrieval_hit_type CHECK
    (retriever_type IN ('BM25', 'KNN', 'RRF')),
  CONSTRAINT ck_ai_retrieval_hit_rank CHECK (rank_no > 0),
  CONSTRAINT ck_ai_retrieval_hit_selected CHECK
    (selected_for_prompt IN (0, 1)),
  CONSTRAINT fk_ai_retrieval_hit_trace FOREIGN KEY (trace_pk)
    REFERENCES ai_trace(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_retrieval_hit_chunk FOREIGN KEY (chunk_id)
    REFERENCES ai_knowledge_chunk(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_retrieval_hit_source FOREIGN KEY (source_id)
    REFERENCES ai_knowledge_source(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_retrieval_hit_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Per-retriever ranked evidence diagnostics';

CREATE TABLE ai_mcp_call (
  id BIGINT UNSIGNED NOT NULL,
  trace_pk BIGINT UNSIGNED NULL,
  tool_id BIGINT UNSIGNED NOT NULL,
  tool_version_id BIGINT UNSIGNED NOT NULL,
  caller_user_id BIGINT UNSIGNED NULL,
  args_hash BINARY(32) NOT NULL,
  args_redacted_json JSON NULL,
  status VARCHAR(32) NOT NULL,
  result_code VARCHAR(64) NOT NULL,
  result_redacted_json JSON NULL,
  source VARCHAR(64) NULL,
  result_timestamp DATETIME(3) NULL,
  duration_ms INT UNSIGNED NOT NULL DEFAULT 0,
  error_message VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_ai_mcp_call_trace (trace_pk),
  KEY idx_ai_mcp_call_tool_status (tool_id, status, created_at),
  KEY idx_ai_mcp_call_version (tool_version_id),
  KEY idx_ai_mcp_call_caller (caller_user_id),
  KEY idx_ai_mcp_call_time (created_at, id),
  CONSTRAINT ck_ai_mcp_call_status CHECK
    (status IN ('SUCCESS', 'DENIED', 'TIMEOUT', 'INVALID_RESULT',
                'CIRCUIT_OPEN', 'ERROR')),
  CONSTRAINT fk_ai_mcp_call_trace FOREIGN KEY (trace_pk)
    REFERENCES ai_trace(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_mcp_call_tool FOREIGN KEY (tool_id)
    REFERENCES ai_mcp_tool(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_mcp_call_version FOREIGN KEY (tool_version_id)
    REFERENCES ai_mcp_tool_version(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_mcp_call_caller FOREIGN KEY (caller_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Append-only redacted MCP invocation audit';

-- ============================================================
-- 6. Customer service, quality and evaluation
-- ============================================================

CREATE TABLE cs_ticket (
  id BIGINT UNSIGNED NOT NULL,
  ticket_no VARCHAR(32) NOT NULL,
  session_id BIGINT UNSIGNED NOT NULL,
  order_id BIGINT UNSIGNED NULL,
  user_id BIGINT UNSIGNED NULL,
  assignee_id BIGINT UNSIGNED NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
  priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  active_session_guard BIGINT UNSIGNED GENERATED ALWAYS AS
    (CASE WHEN status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS')
          THEN session_id ELSE NULL END) STORED,
  takeover_started_at DATETIME(3) NULL,
  closed_at DATETIME(3) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_cs_ticket_no (ticket_no),
  UNIQUE KEY uk_cs_ticket_active_session (active_session_guard),
  KEY idx_cs_ticket_queue (status, priority, created_at),
  KEY idx_cs_ticket_session (session_id),
  KEY idx_cs_ticket_order (order_id),
  KEY idx_cs_ticket_user (user_id),
  KEY idx_cs_ticket_assignee (assignee_id, status, created_at),
  CONSTRAINT ck_cs_ticket_status CHECK
    (status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
  CONSTRAINT ck_cs_ticket_priority CHECK
    (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
  CONSTRAINT fk_cs_ticket_session FOREIGN KEY (session_id)
    REFERENCES ai_chat_session(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_cs_ticket_order FOREIGN KEY (order_id)
    REFERENCES mall_order(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_cs_ticket_user FOREIGN KEY (user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_cs_ticket_assignee FOREIGN KEY (assignee_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='AI conversation human-takeover tickets';

CREATE TABLE cs_ticket_event (
  id BIGINT UNSIGNED NOT NULL,
  ticket_id BIGINT UNSIGNED NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  actor_user_id BIGINT UNSIGNED NULL,
  message_id BIGINT UNSIGNED NULL,
  note VARCHAR(1000) NULL,
  trace_id CHAR(26) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_cs_ticket_event_timeline (ticket_id, created_at, id),
  KEY idx_cs_ticket_event_trace (trace_id),
  KEY idx_cs_ticket_event_message (message_id),
  CONSTRAINT ck_cs_ticket_event_type CHECK
    (event_type IN ('CREATED', 'TAKEN_OVER', 'REPLIED', 'TRANSFERRED',
                    'RESOLVED', 'CLOSED')),
  CONSTRAINT fk_cs_ticket_event_ticket FOREIGN KEY (ticket_id)
    REFERENCES cs_ticket(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_cs_ticket_event_actor FOREIGN KEY (actor_user_id)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_cs_ticket_event_message FOREIGN KEY (message_id)
    REFERENCES ai_chat_message(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Append-only customer-service ticket events';

CREATE TABLE ai_quality_issue (
  id BIGINT UNSIGNED NOT NULL,
  trace_pk BIGINT UNSIGNED NOT NULL,
  feedback_id BIGINT UNSIGNED NULL,
  source_id BIGINT UNSIGNED NULL,
  category VARCHAR(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
  assigned_to BIGINT UNSIGNED NULL,
  description VARCHAR(2000) NOT NULL,
  resolution VARCHAR(2000) NULL,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_ai_quality_issue_trace (trace_pk),
  KEY idx_ai_quality_issue_queue (category, status, created_at),
  KEY idx_ai_quality_issue_feedback (feedback_id),
  KEY idx_ai_quality_issue_source (source_id),
  KEY idx_ai_quality_issue_assignee (assigned_to, status),
  CONSTRAINT ck_ai_quality_issue_category CHECK
    (category IN ('RETRIEVAL_MISS', 'GENERATION_ERROR', 'STALE_DATA',
                  'TOOL_FAILURE', 'MISSING_KNOWLEDGE')),
  CONSTRAINT ck_ai_quality_issue_status CHECK
    (status IN ('OPEN', 'ASSIGNED', 'RESOLVED', 'CLOSED')),
  CONSTRAINT fk_ai_quality_issue_trace FOREIGN KEY (trace_pk)
    REFERENCES ai_trace(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_quality_issue_feedback FOREIGN KEY (feedback_id)
    REFERENCES ai_message_feedback(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_quality_issue_source FOREIGN KEY (source_id)
    REFERENCES ai_knowledge_source(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_quality_issue_assignee FOREIGN KEY (assigned_to)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Traceable AI quality-improvement issues';

CREATE TABLE ai_eval_dataset (
  id BIGINT UNSIGNED NOT NULL,
  dataset_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  version_no INT UNSIGNED NOT NULL DEFAULT 1,
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  active_dataset_guard VARCHAR(64) GENERATED ALWAYS AS
    (CASE WHEN status = 'ACTIVE' THEN dataset_code ELSE NULL END) STORED,
  description VARCHAR(1000) NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_eval_dataset_version (dataset_code, version_no),
  UNIQUE KEY uk_ai_eval_dataset_active (active_dataset_guard),
  CONSTRAINT ck_ai_eval_dataset_status CHECK
    (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
  CONSTRAINT fk_ai_eval_dataset_creator FOREIGN KEY (created_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Versioned golden evaluation datasets';

CREATE TABLE ai_eval_case (
  id BIGINT UNSIGNED NOT NULL,
  dataset_id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NULL,
  question TEXT NOT NULL,
  expected_answer TEXT NULL,
  requires_mcp TINYINT(1) NOT NULL DEFAULT 0,
  expected_refusal TINYINT(1) NOT NULL DEFAULT 0,
  case_hash BINARY(32) NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_eval_case_hash (dataset_id, case_hash),
  KEY idx_ai_eval_case_product (product_id),
  CONSTRAINT ck_ai_eval_case_requires_mcp CHECK (requires_mcp IN (0, 1)),
  CONSTRAINT ck_ai_eval_case_refusal CHECK (expected_refusal IN (0, 1)),
  CONSTRAINT ck_ai_eval_case_enabled CHECK (enabled IN (0, 1)),
  CONSTRAINT fk_ai_eval_case_dataset FOREIGN KEY (dataset_id)
    REFERENCES ai_eval_dataset(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_case_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Golden RAG questions and expected behavior';

CREATE TABLE ai_eval_case_source (
  case_id BIGINT UNSIGNED NOT NULL,
  source_id BIGINT UNSIGNED NOT NULL,
  required_flag TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (case_id, source_id),
  KEY idx_ai_eval_case_source_source (source_id, case_id),
  CONSTRAINT ck_ai_eval_case_source_required CHECK (required_flag IN (0, 1)),
  CONSTRAINT fk_ai_eval_case_source_case FOREIGN KEY (case_id)
    REFERENCES ai_eval_case(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_case_source_source FOREIGN KEY (source_id)
    REFERENCES ai_knowledge_source(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Expected knowledge sources per evaluation case';

CREATE TABLE ai_eval_run (
  id BIGINT UNSIGNED NOT NULL,
  run_no VARCHAR(32) NOT NULL,
  dataset_id BIGINT UNSIGNED NOT NULL,
  chat_model_profile_id BIGINT UNSIGNED NOT NULL,
  embedding_model_profile_id BIGINT UNSIGNED NOT NULL,
  prompt_version_id BIGINT UNSIGNED NOT NULL,
  index_version VARCHAR(64) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  metrics_json JSON NULL,
  requested_by BIGINT UNSIGNED NOT NULL,
  started_at DATETIME(3) NULL,
  finished_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_eval_run_no (run_no),
  KEY idx_ai_eval_run_dataset_time (dataset_id, created_at),
  KEY idx_ai_eval_run_chat_model (chat_model_profile_id),
  KEY idx_ai_eval_run_embedding_model (embedding_model_profile_id),
  KEY idx_ai_eval_run_prompt (prompt_version_id),
  CONSTRAINT ck_ai_eval_run_status CHECK
    (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED')),
  CONSTRAINT ck_ai_eval_run_time CHECK
    (finished_at IS NULL OR started_at IS NULL OR finished_at >= started_at),
  CONSTRAINT fk_ai_eval_run_dataset FOREIGN KEY (dataset_id)
    REFERENCES ai_eval_dataset(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_run_chat_model FOREIGN KEY (chat_model_profile_id)
    REFERENCES ai_model_profile(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_run_embedding_model FOREIGN KEY (embedding_model_profile_id)
    REFERENCES ai_model_profile(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_run_prompt FOREIGN KEY (prompt_version_id)
    REFERENCES ai_prompt_version(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_run_requester FOREIGN KEY (requested_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Frozen RAG evaluation runs';

CREATE TABLE ai_eval_result (
  id BIGINT UNSIGNED NOT NULL,
  run_id BIGINT UNSIGNED NOT NULL,
  case_id BIGINT UNSIGNED NOT NULL,
  trace_pk BIGINT UNSIGNED NULL,
  generated_answer MEDIUMTEXT NULL,
  retrieved_source_json JSON NULL,
  recall_at_5 DECIMAL(8,6) NULL,
  mrr DECIMAL(8,6) NULL,
  citation_correct TINYINT(1) NULL,
  refusal_correct TINYINT(1) NULL,
  tool_success TINYINT(1) NULL,
  latency_ms INT UNSIGNED NOT NULL DEFAULT 0,
  error_code VARCHAR(64) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_eval_result_run_case (run_id, case_id),
  KEY idx_ai_eval_result_case (case_id),
  KEY idx_ai_eval_result_trace (trace_pk),
  CONSTRAINT ck_ai_eval_result_recall CHECK
    (recall_at_5 IS NULL OR recall_at_5 BETWEEN 0 AND 1),
  CONSTRAINT ck_ai_eval_result_mrr CHECK (mrr IS NULL OR mrr BETWEEN 0 AND 1),
  CONSTRAINT ck_ai_eval_result_citation CHECK
    (citation_correct IS NULL OR citation_correct IN (0, 1)),
  CONSTRAINT ck_ai_eval_result_refusal CHECK
    (refusal_correct IS NULL OR refusal_correct IN (0, 1)),
  CONSTRAINT ck_ai_eval_result_tool CHECK
    (tool_success IS NULL OR tool_success IN (0, 1)),
  CONSTRAINT fk_ai_eval_result_run FOREIGN KEY (run_id)
    REFERENCES ai_eval_run(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_result_case FOREIGN KEY (case_id)
    REFERENCES ai_eval_case(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ai_eval_result_trace FOREIGN KEY (trace_pk)
    REFERENCES ai_trace(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Per-case evaluation results';

-- ============================================================
-- 7. Outbox, index jobs and operations
-- ============================================================

CREATE TABLE ops_outbox_event (
  id BIGINT UNSIGNED NOT NULL,
  event_id CHAR(26) NOT NULL,
  aggregate_type VARCHAR(64) NOT NULL,
  aggregate_id BIGINT UNSIGNED NOT NULL,
  aggregate_version BIGINT UNSIGNED NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  payload_json JSON NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'NEW',
  retry_count SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  next_attempt_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  processed_at DATETIME(3) NULL,
  last_error VARCHAR(2000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ops_outbox_event_id (event_id),
  UNIQUE KEY uk_ops_outbox_aggregate_event
    (aggregate_type, aggregate_id, aggregate_version, event_type),
  KEY idx_ops_outbox_dispatch (status, next_attempt_at, id),
  KEY idx_ops_outbox_time (created_at, id),
  CONSTRAINT ck_ops_outbox_aggregate_type CHECK
    (aggregate_type IN ('PRODUCT', 'KNOWLEDGE')),
  CONSTRAINT ck_ops_outbox_event_type CHECK
    (event_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE',
                    'KNOWLEDGE_PUBLISHED', 'KNOWLEDGE_DISABLED')),
  CONSTRAINT ck_ops_outbox_status CHECK
    (status IN ('NEW', 'PROCESSING', 'PUBLISHED', 'RETRY_WAIT', 'DEAD'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Transactional outbox events';

CREATE TABLE ops_index_job (
  id BIGINT UNSIGNED NOT NULL,
  job_no VARCHAR(32) NOT NULL,
  idempotency_key BINARY(32) NOT NULL,
  job_type VARCHAR(32) NOT NULL,
  product_id BIGINT UNSIGNED NULL,
  knowledge_version_id BIGINT UNSIGNED NULL,
  outbox_event_id BIGINT UNSIGNED NULL,
  stage VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  progress_percent TINYINT UNSIGNED NOT NULL DEFAULT 0,
  retry_count SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  max_retry SMALLINT UNSIGNED NOT NULL DEFAULT 3,
  next_retry_at DATETIME(3) NULL,
  target_version BIGINT UNSIGNED NULL,
  error_code VARCHAR(64) NULL,
  error_message VARCHAR(2000) NULL,
  requested_by BIGINT UNSIGNED NULL,
  started_at DATETIME(3) NULL,
  finished_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ops_index_job_no (job_no),
  UNIQUE KEY uk_ops_index_job_idempotency (idempotency_key),
  KEY idx_ops_index_job_product (product_id, status),
  KEY idx_ops_index_job_knowledge (knowledge_version_id, status),
  KEY idx_ops_index_job_retry (status, next_retry_at, id),
  KEY idx_ops_index_job_outbox (outbox_event_id),
  KEY idx_ops_index_job_requester (requested_by),
  CONSTRAINT ck_ops_index_job_type CHECK
    (job_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE', 'KNOWLEDGE_INDEX',
                  'KNOWLEDGE_DELETE', 'FULL_REBUILD')),
  CONSTRAINT ck_ops_index_job_status CHECK
    (status IN ('PENDING', 'RUNNING', 'RETRY_WAIT', 'SUCCEEDED',
                'FAILED', 'CANCELLED')),
  CONSTRAINT ck_ops_index_job_stage CHECK
    (stage IN ('PENDING', 'PARSE', 'SPLIT', 'EMBED', 'WRITE_ES',
               'VERIFY', 'SWITCH_ALIAS', 'DONE')),
  CONSTRAINT ck_ops_index_job_progress CHECK (progress_percent BETWEEN 0 AND 100),
  CONSTRAINT ck_ops_index_job_target CHECK
    ((job_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE') AND
      product_id IS NOT NULL AND knowledge_version_id IS NULL) OR
     (job_type IN ('KNOWLEDGE_INDEX', 'KNOWLEDGE_DELETE') AND
      product_id IS NULL AND knowledge_version_id IS NOT NULL) OR
     (job_type = 'FULL_REBUILD' AND product_id IS NULL AND
      knowledge_version_id IS NULL)),
  CONSTRAINT ck_ops_index_job_time CHECK
    (finished_at IS NULL OR started_at IS NULL OR finished_at >= started_at),
  CONSTRAINT fk_ops_index_job_product FOREIGN KEY (product_id)
    REFERENCES mall_product(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ops_index_job_knowledge FOREIGN KEY (knowledge_version_id)
    REFERENCES ai_knowledge_version(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ops_index_job_outbox FOREIGN KEY (outbox_event_id)
    REFERENCES ops_outbox_event(id) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_ops_index_job_requester FOREIGN KEY (requested_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Retryable Elasticsearch indexing jobs';

CREATE TABLE ops_maintenance_job (
  id BIGINT UNSIGNED NOT NULL,
  job_no VARCHAR(32) NOT NULL,
  job_type VARCHAR(32) NOT NULL,
  scope_json JSON NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  progress_percent TINYINT UNSIGNED NOT NULL DEFAULT 0,
  requested_by BIGINT UNSIGNED NOT NULL,
  confirmation_hash BINARY(32) NOT NULL,
  result_file_id BIGINT UNSIGNED NULL,
  error_message VARCHAR(2000) NULL,
  started_at DATETIME(3) NULL,
  finished_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ops_maintenance_job_no (job_no),
  KEY idx_ops_maintenance_job_queue (job_type, status, created_at),
  KEY idx_ops_maintenance_job_requester (requested_by),
  CONSTRAINT ck_ops_maintenance_job_type CHECK
    (job_type IN ('BACKUP', 'RESTORE', 'FULL_REINDEX', 'CACHE_CLEAN')),
  CONSTRAINT ck_ops_maintenance_job_status CHECK
    (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED')),
  CONSTRAINT ck_ops_maintenance_job_progress CHECK
    (progress_percent BETWEEN 0 AND 100),
  CONSTRAINT ck_ops_maintenance_job_time CHECK
    (finished_at IS NULL OR started_at IS NULL OR finished_at >= started_at),
  CONSTRAINT fk_ops_maintenance_job_requester FOREIGN KEY (requested_by)
    REFERENCES sys_user(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_ops_maintenance_job_result FOREIGN KEY (result_file_id)
    REFERENCES sys_file_object(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Audited backup, restore, reindex and cache-clean jobs';

CREATE TABLE ops_alert_event (
  id BIGINT UNSIGNED NOT NULL,
  alert_code VARCHAR(64) NOT NULL,
  severity VARCHAR(16) NOT NULL DEFAULT 'WARNING',
  component VARCHAR(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
  metric_value DECIMAL(18,6) NULL,
  threshold_value DECIMAL(18,6) NULL,
  trace_id CHAR(26) NULL,
  summary VARCHAR(500) NOT NULL,
  acknowledged_by BIGINT UNSIGNED NULL,
  acknowledged_at DATETIME(3) NULL,
  closed_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_ops_alert_event_queue (status, severity, created_at),
  KEY idx_ops_alert_event_component (component, created_at),
  KEY idx_ops_alert_event_trace (trace_id),
  CONSTRAINT ck_ops_alert_event_severity CHECK
    (severity IN ('INFO', 'WARNING', 'CRITICAL')),
  CONSTRAINT ck_ops_alert_event_component CHECK
    (component IN ('MYSQL', 'REDIS', 'ES', 'MINIO', 'MODEL_API',
                   'MCP', 'INDEXER')),
  CONSTRAINT ck_ops_alert_event_status CHECK
    (status IN ('OPEN', 'ACKNOWLEDGED', 'CLOSED')),
  CONSTRAINT fk_ops_alert_event_acknowledger FOREIGN KEY (acknowledged_by)
    REFERENCES sys_user(id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Operational alert lifecycle events';

-- ============================================================
-- 8. Complete dictionary baseline
-- ============================================================
