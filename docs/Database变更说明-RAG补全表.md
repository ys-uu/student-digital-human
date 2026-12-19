# 数据库变更说明 · 为 RAG 检索补全缺失的表

> 申请人：组员 B
> 日期：2026-12-13
> 涉及：数据库 `ai_tutor`（MySQL 8.0）
> 性质：**只新增表 / 新增列，不修改、不删除任何现有数据**

---

## 一、为什么要改

RAG（检索增强生成）需要按知识库检索向量化的文档片段。调研时发现两件事：

### 1.1 现有代码依赖的表不存在

```
module/file/mapper/FileRecordMapper.java    ← git 已跟踪，已合入
  @Insert("insert into file_record ...")
  @Select("select ... from file_record where id = #{id} ...")
```

```sql
mysql> show tables like 'file_record';
Empty set (0 rows)          ← 表不存在
```

**结果：文件上传模块目前一调用就报表不存在。**

`FileRecord` 实体的 11 个字段与 `v1.3_rag_increment.sql` 中的表定义**完全一致**，说明代码是按该脚本写的，只是脚本没被执行。

### 1.2 v1.3 脚本只被执行了一部分

| 对象 | 脚本位置 | 本机状态 |
|---|---|---|
| `knowledge_base` 表 | v1.3 L37 | ❌ 缺 |
| `file_record` 表 | v1.3 L60 | ❌ 缺 |
| `ai_usage_log` 表 | v1.3 L82 | ✅ 已补建（B 于 12-12 执行） |
| `knowledge_document.kb_id` | v1.3 L109 | ❌ 缺 |
| `knowledge_document.file_id` | v1.3 L118 | ❌ 缺 |
| `knowledge_document.ingest_status` / `ingest_error` | v1.3 L133 | ❌ 缺 |
| `chat_session.kb_id` | v1.3 L143 | ❌ 缺 |

---

## 二、变更内容

### 2.1 新增表（2 张）

#### `knowledge_base` — 知识库表

```sql
CREATE TABLE IF NOT EXISTS `knowledge_base` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识库ID，主键',
  `kb_name` VARCHAR(100) NOT NULL COMMENT '知识库名称',
  `description` VARCHAR(500) NULL DEFAULT NULL COMMENT '知识库描述',
  `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '所有者 sys_user.id',
  `visibility` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '可见范围：1 私有库，2 公共库，3 课程库',
  `course_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 course.id，仅课程库使用',
  `doc_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '文档数量（冗余计数，由应用维护）',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 停用，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_knowledge_base_owner_id` FOREIGN KEY (`owner_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_knowledge_base_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`),
  KEY `idx_owner_id` (`owner_id`),
  KEY `idx_visibility` (`visibility`),
  KEY `idx_course_id` (`course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

**使用者**：组员 E（知识库管理）、组员 B（检索时权限校验）

#### `file_record` — 统一文件元数据表

```sql
CREATE TABLE IF NOT EXISTS `file_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `bucket_name` VARCHAR(64) NOT NULL,
  `object_key` VARCHAR(512) NOT NULL,
  `file_name` VARCHAR(200) NOT NULL,
  `file_type` VARCHAR(20) NULL,
  `file_size` BIGINT UNSIGNED NULL,
  `file_hash` VARCHAR(64) NULL,
  `biz_type` TINYINT UNSIGNED NOT NULL DEFAULT 9,
  `uploader_id` BIGINT UNSIGNED NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_file_record_uploader_id` FOREIGN KEY (`uploader_id`) REFERENCES `sys_user` (`id`),
  KEY `idx_uploader_id` (`uploader_id`),
  KEY `idx_biz_type` (`biz_type`),
  KEY `idx_object_key` (`object_key`(100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

**使用者**：现有 `module/file` 模块（**建表后该模块才能正常工作**）、组员 E

> ⚠️ **这是本次变更对他人最直接的价值**：文件模块的代码已经写好，但因为没有这张表，功能是坏的。

### 2.2 新增列（5 个）

| 表 | 列 | 类型 | 影响 |
|---|---|---|---|
| `knowledge_document` | `kb_id` | BIGINT UNSIGNED NULL | 关联知识库 |
| `knowledge_document` | `file_id` | BIGINT UNSIGNED NULL | 关联统一文件记录 |
| `knowledge_document` | `ingest_status` | TINYINT UNSIGNED DEFAULT 0 | RAG 入库状态 |
| `knowledge_document` | `ingest_error` | VARCHAR(255) NULL | 入库失败原因 |
| `chat_session` | `kb_id` | BIGINT UNSIGNED NULL | 会话挂载的知识库 |

#### `knowledge_document.course_id` 改为可空

```sql
ALTER TABLE `knowledge_document`
  MODIFY COLUMN `course_id` BIGINT UNSIGNED NULL DEFAULT NULL;
```

**原因**：私有库 / 公共库的文档不属于任何课程，必须允许为空。

---

## 三、影响面评估

### 3.1 对现有代码的影响

| 模块 | 影响 | 说明 |
|---|---|---|
| `module/file`（文件上传） | ✅ **修复** | `FileRecordMapper` 终于能查到表 |
| `module/chat`（B 新建） | ✅ 需要 | `chat_session.kb_id` 供检索使用 |
| `module/course` | 无影响 | 不涉及 |
| `module/privatechat` | 无影响 | 不涉及 |
| 其他模块 | 无影响 | 不涉及这些表 |

### 3.2 对现有数据的影响

| 表 | 当前数据量 | 变更方式 | 风险 |
|---|---|---|---|
| `knowledge_document` | **0 条** | 加列（NULL） | 无 |
| `knowledge_chunk` | **0 条** | 不变 | 无 |
| `chat_session` | 2 条（B 测试数据） | 加列（NULL） | 无 |
| `file_record` | 不存在 | 新建 | 无 |
| `knowledge_base` | 不存在 | 新建 | 无 |

**没有一张表有生产数据，所有变更是纯结构性的。**

### 3.3 与 E 组的职责边界

| 对象 | 归属 | 本次做法 |
|---|---|---|
| `knowledge_base` 表结构 | E | B 按 v1.3 原定义建表，**不改结构** |
| `knowledge_document` 加列 | E | B 按 v1.3 原定义加列，**不改结构** |
| 建库/上传/挂载接口 | E | **B 不做**，仅依赖表存在 |
| 文档入库流水线 | E | **B 不做**，用临时脚本自测 |
| 检索（查 Qdrant） | B | B 实现 |
| 权限校验 `/internal/kb/{id}/access` | E（契约 17.6.3） | B 先写简化版，E 完成后替换 |

**结论：B 只建表结构，不碰 E 的业务实现。**

---

## 四、执行方式

### 4.1 幂等性保证

v1.3 原脚本的 ALTER **不可重复执行**。本次改用**幂等脚本**：

```sql
-- 建表：已含 IF NOT EXISTS，天然幂等
CREATE TABLE IF NOT EXISTS `knowledge_base` (...);

-- 加列：先查 information_schema，不存在才执行
SET @exists := (SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema='ai_tutor' AND table_name='knowledge_document'
                  AND column_name='kb_id');
SET @ddl := IF(@exists = 0, 'ALTER TABLE ... ADD COLUMN `kb_id` ...', 'SELECT 1');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;
```

**可安全重复执行**，不会报错，也不会重复加列。

### 4.2 建议的执行顺序

```
1. 先备份当前表结构
   mysqldump --no-data --skip-comments ai_tutor > schema_backup.sql

2. 执行幂等脚本
   mysql ai_tutor < docs/sql/v1.3_rag_remaining_idempotent.sql

3. 核对
   SHOW COLUMNS FROM knowledge_document LIKE 'kb_id';
   SHOW COLUMNS FROM chat_session LIKE 'kb_id';
   SHOW TABLES LIKE 'knowledge_base';
   SHOW TABLES LIKE 'file_record';
```

### 4.3 回滚方案

```sql
-- 如需回滚（表为空时安全）
ALTER TABLE knowledge_document DROP FOREIGN KEY fk_knowledge_document_kb_id;
ALTER TABLE knowledge_document DROP COLUMN kb_id, DROP COLUMN file_id,
  DROP COLUMN ingest_status, DROP COLUMN ingest_error;
ALTER TABLE chat_session DROP FOREIGN KEY fk_chat_session_kb_id;
ALTER TABLE chat_session DROP COLUMN kb_id;
DROP TABLE IF EXISTS knowledge_base, file_record;
```

---

## 五、验证清单

执行后请逐项确认：

- [ ] `SHOW TABLES LIKE 'knowledge_base'` 返回 1 行
- [ ] `SHOW TABLES LIKE 'file_record'` 返回 1 行
- [ ] `knowledge_document` 有 `kb_id` / `file_id` / `ingest_status` / `ingest_error` 四列
- [ ] `knowledge_document.course_id` 的 `IS_NULLABLE` = `YES`
- [ ] `chat_session` 有 `kb_id` 列
- [ ] 外键约束 3 个都建立（`fk_knowledge_base_owner_id`、`fk_knowledge_base_course_id`、`fk_knowledge_document_kb_id`、`fk_chat_session_kb_id`、`fk_knowledge_document_file_id`、`fk_file_record_uploader_id`）
- [ ] 现有功能回归：登录、文件上传、AI 对话

---

## 六、需要谁确认

| 角色 | 需要确认什么 |
|---|---|
| **组员 E** | 是否同意按 v1.3 原定义建 `knowledge_base` / `knowledge_document` 的列；B 使用这些表做检索是否影响其计划 |
| **文件模块负责人** | 确认 `file_record` 表结构与其代码一致（已比对：`FileRecord` 实体 11 字段完全匹配） |
| **组长 / 组员 A、C、D** | 知悉即可，无代码影响 |

---

## 七、附录：完整幂等脚本

见 `docs/sql/v1.3_rag_remaining_idempotent.sql`

> 该脚本由 B 编写，基于 `v1.3_rag_increment.sql` 的表定义，仅补充幂等保护。
> **不修改原 v1.3 脚本**，避免影响其他人的执行基线。