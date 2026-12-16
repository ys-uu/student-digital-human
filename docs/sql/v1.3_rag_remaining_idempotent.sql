-- ============================================================================
-- v1.3 剩余部分 · 幂等补全脚本
--
-- 背景：v1.3_rag_increment.sql 中有部分对象未在当前库执行，导致：
--   1. module/file 模块的 FileRecordMapper 查不到 file_record 表；
--   2. RAG 检索缺少 knowledge_base 与 chat_session.kb_id。
--
-- 本脚本与 v1.3 原脚本的差异：
--   · 原脚本 ALTER 不可重复执行（MySQL 8.0 无 ADD COLUMN IF NOT EXISTS）；
--   · 本脚本用 information_schema 判断后动态执行，**可安全重复运行**。
--   · 表定义与 v1.3 完全一致，不擅自修改结构。
--
-- 作者：组员 B    日期：2026-12-13
-- 执行：mysql -uroot -p --default-character-set=utf8mb4 ai_tutor < <本文件>
-- ============================================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

-- ============================================================================
-- 一、新建表（IF NOT EXISTS，天然幂等）
-- ============================================================================

-- 表36：知识库表（对应 v1.3 L37）
-- 可见范围：1 私有（仅所有者），2 公共（全体登录用户），3 课程（课程成员/任课教师）
CREATE TABLE IF NOT EXISTS `knowledge_base` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识库ID，主键',
  `kb_name` VARCHAR(100) NOT NULL COMMENT '知识库名称',
  `description` VARCHAR(500) NULL DEFAULT NULL COMMENT '知识库描述',
  `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '所有者 sys_user.id',
  `visibility` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '可见范围：1 私有库，2 公共库，3 课程库',
  `course_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 course.id，仅课程库使用',
  `doc_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '文档数量（冗余计数，由应用维护）',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 停用，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_knowledge_base_owner_id` FOREIGN KEY (`owner_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_base_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_owner_id` (`owner_id`),
  KEY `idx_visibility` (`visibility`),
  KEY `idx_course_id` (`course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识库表';

-- 表37：统一文件元数据表（对应 v1.3 L60）
-- 登记 MinIO 中的对象；物理文件存 MinIO，本表只存元数据与对象 key
CREATE TABLE IF NOT EXISTS `file_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '文件ID，主键',
  `bucket_name` VARCHAR(64) NOT NULL COMMENT 'MinIO 桶名',
  `object_key` VARCHAR(512) NOT NULL COMMENT 'MinIO 对象 key',
  `file_name` VARCHAR(200) NOT NULL COMMENT '原始文件名',
  `file_type` VARCHAR(20) NULL DEFAULT NULL COMMENT '文件扩展名：pdf / docx / txt / md 等',
  `file_size` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '文件大小（字节）',
  `file_hash` VARCHAR(64) NULL DEFAULT NULL COMMENT '文件内容哈希（SHA-256，用于去重校验）',
  `biz_type` TINYINT UNSIGNED NOT NULL DEFAULT 9 COMMENT '业务类型：1 知识库文档，2 聊天媒体，3 头像，4 数字人资源，9 其他',
  `uploader_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '上传人 sys_user.id',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间（仅追加）',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_file_record_uploader_id` FOREIGN KEY (`uploader_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_uploader_id` (`uploader_id`),
  KEY `idx_biz_type` (`biz_type`),
  KEY `idx_object_key` (`object_key`(100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='统一文件元数据表';

-- ============================================================================
-- 二、knowledge_document：新增 4 列 + course_id 放宽为可空
-- ============================================================================

-- 2.1 新增 kb_id（对应 v1.3 L109）
SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND column_name = 'kb_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD COLUMN `kb_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT ''关联 knowledge_base.id'' AFTER `chapter_id`',
  'SELECT ''kb_id 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND index_name = 'idx_kb_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD KEY `idx_kb_id` (`kb_id`)',
  'SELECT ''idx_kb_id 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.table_constraints
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND constraint_name = 'fk_knowledge_document_kb_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD CONSTRAINT `fk_knowledge_document_kb_id` FOREIGN KEY (`kb_id`) REFERENCES `knowledge_base` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT',
  'SELECT ''外键已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

-- 2.2 新增 file_id（对应 v1.3 L118）
SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND column_name = 'file_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD COLUMN `file_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT ''关联 file_record.id'' AFTER `file_url`',
  'SELECT ''file_id 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND index_name = 'idx_file_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD KEY `idx_file_id` (`file_id`)',
  'SELECT ''idx_file_id 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.table_constraints
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND constraint_name = 'fk_knowledge_document_file_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD CONSTRAINT `fk_knowledge_document_file_id` FOREIGN KEY (`file_id`) REFERENCES `file_record` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT',
  'SELECT ''外键已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

-- 2.3 course_id 放宽为可空（对应 v1.3 L127）
-- 私有/公共知识库的文档不挂课程，必须允许为空
SET @cur := (SELECT IS_NULLABLE FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
               AND column_name = 'course_id');
SET @ddl := IF(@cur = 'NO',
  'ALTER TABLE `knowledge_document` MODIFY COLUMN `course_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT ''关联 course.id（课程库非空，私有/公共库可空）''',
  'SELECT ''course_id 已可空，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

-- 2.4 新增 ingest_status / ingest_error（对应 v1.3 L133）
SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND column_name = 'ingest_status');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD COLUMN `ingest_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT ''RAG 入库状态：0 待处理，1 处理中，2 成功，3 失败'' AFTER `audit_status`',
  'SELECT ''ingest_status 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND column_name = 'ingest_error');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD COLUMN `ingest_error` VARCHAR(255) NULL DEFAULT NULL COMMENT ''入库失败原因（ingest_status=3 时填写）'' AFTER `ingest_status`',
  'SELECT ''ingest_error 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics
           WHERE table_schema = DATABASE() AND table_name = 'knowledge_document'
             AND index_name = 'idx_ingest_status');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `knowledge_document` ADD KEY `idx_ingest_status` (`ingest_status`)',
  'SELECT ''idx_ingest_status 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

-- ============================================================================
-- 三、chat_session：新增 kb_id（对应 v1.3 L143）
-- 本期一个会话挂一个知识库；将来支持多挂载时新增关联表，Qdrant payload 支持列表过滤
-- ============================================================================

SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'chat_session'
             AND column_name = 'kb_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `chat_session` ADD COLUMN `kb_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT ''挂载的知识库 knowledge_base.id'' AFTER `kp_id`',
  'SELECT ''chat_session.kb_id 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics
           WHERE table_schema = DATABASE() AND table_name = 'chat_session'
             AND index_name = 'idx_kb_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `chat_session` ADD KEY `idx_kb_id` (`kb_id`)',
  'SELECT ''chat_session.idx_kb_id 已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @c := (SELECT COUNT(*) FROM information_schema.table_constraints
           WHERE table_schema = DATABASE() AND table_name = 'chat_session'
             AND constraint_name = 'fk_chat_session_kb_id');
SET @ddl := IF(@c = 0,
  'ALTER TABLE `chat_session` ADD CONSTRAINT `fk_chat_session_kb_id` FOREIGN KEY (`kb_id`) REFERENCES `knowledge_base` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT',
  'SELECT ''外键已存在，跳过'' AS skip_msg');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

-- ============================================================================
-- 四、执行后核对
-- ============================================================================

SELECT '=== 表存在性（应全为 1）===' AS check_item;
SELECT
  (SELECT COUNT(*) FROM information_schema.tables
     WHERE table_schema = DATABASE() AND table_name = 'knowledge_base') AS knowledge_base,
  (SELECT COUNT(*) FROM information_schema.tables
     WHERE table_schema = DATABASE() AND table_name = 'file_record') AS file_record;

SELECT '=== knowledge_document 新增列（应全为 1）===' AS check_item;
SELECT
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
     AND table_name = 'knowledge_document' AND column_name = 'kb_id') AS kb_id,
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
     AND table_name = 'knowledge_document' AND column_name = 'file_id') AS file_id,
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
     AND table_name = 'knowledge_document' AND column_name = 'ingest_status') AS ingest_status,
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
     AND table_name = 'knowledge_document' AND column_name = 'ingest_error') AS ingest_error;

SELECT '=== chat_session.kb_id（应为 1）===' AS check_item;
SELECT COUNT(*) AS chat_session_kb_id FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'chat_session' AND column_name = 'kb_id';

SELECT '=== course_id 可空性（应为 YES）===' AS check_item;
SELECT IS_NULLABLE AS course_id_nullable FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'knowledge_document' AND column_name = 'course_id';

SELECT '=== 外键数量（应为 6）===' AS check_item;
SELECT COUNT(*) AS fk_count FROM information_schema.table_constraints
WHERE table_schema = DATABASE() AND constraint_type = 'FOREIGN KEY'
  AND constraint_name IN (
    'fk_knowledge_base_owner_id', 'fk_knowledge_base_course_id',
    'fk_knowledge_document_kb_id', 'fk_knowledge_document_file_id',
    'fk_chat_session_kb_id', 'fk_file_record_uploader_id');

SELECT '=== 数据未被改动（应有 0 条）===' AS check_item;
SELECT
  (SELECT COUNT(*) FROM knowledge_document) AS knowledge_document_rows,
  (SELECT COUNT(*) FROM knowledge_chunk) AS knowledge_chunk_rows;