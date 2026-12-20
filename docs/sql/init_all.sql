-- ===========================================================================
-- AI 数字人助教 —— 数据库统一初始化脚本（答辩版）
-- 生成时间: 2026-12-20 06:54:26
-- 用法: mysql -uroot -p --force < init_all.sql
--
-- 脚本顺序说明：
--   1) ai_tutor.sql / rbac.sql —— 基础表与权限
--   2) v1.8_track_portrait.sql —— 埋点表（v1.12 依赖 track_event）
--   3) v1.10_custom_course.sql —— 自建课表（大量后续脚本外键依赖）
--   4) 其余版本脚本按「数值版本号」升序（注意 v1.10 在 v1.3 之后）
-- 注意：必须加 --force。个别脚本（改列类型、加约束）在重复执行时会报
--       「已存在」，mysql 客户端默认遇错即停，会导致后续脚本不执行。
--       加 --force 后继续执行，最终结构仍然正确。
-- ===========================================================================

SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS `ai_tutor` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `ai_tutor`;


-- ==========================================================================
-- ai_tutor.sql   (版本 0.0)
-- ==========================================================================
USE `ai_tutor`;
-- AI助教系统：依据需求分析说明书表7～表33，27张表（v1.2 扩展为 29 张，见文件末尾表34、表35）。
-- v1.2（2026-11-09）：新增登录方式支持（手机验证码登录 + 模拟扫码登录），
--   共 27 + 2 = 29 张表；sys_user 增加 phone 唯一索引、password_hash 改可空、新增 phone_verified。
--   新增表：login_whitelist（扫码白名单）、auth_login_log（登录审计日志）。
--   说明：短信验证码由阿里云号码认证服务（SendSmsVerifyCode/CheckSmsVerifyCode）托管，不建验证码表；
--        扫码 qr_token 为一次性凭证（TTL 120s），存 Redis / 内存，不建表。
-- v3.0（2026-12-05）：扫码登录已废弃，相关代码与配置已删除；login_whitelist 表停止使用（保留表结构，可手工 DROP）。
-- 适用 MySQL 8.0；UTF-8；InnoDB；utf8mb4_general_ci。
-- 面向新数据库；不删除已有表，不生成虚构账号或业务数据。
-- 已有同名表时 CREATE TABLE 会报错，请勿作为数据库升级脚本使用（升级用文末附录的 ALTER 脚本）。
-- 特殊值约定：chapter.parent_id=0 为顶级章节；avatar_config.user_id=0 为系统模板；
-- study_stat_daily.course_id=0 为跨课程统计。上述三处不建立物理外键，非零引用由业务层校验。
-- 其余外键使用 RESTRICT，逻辑删除和业务级跨表一致性由应用维护。
-- 联合唯一键严格按文档设置；逻辑删除后恢复/更新原记录，避免重复插入。
SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS `ai_tutor` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `ai_tutor`;

-- 表7：用户账号表
-- v1.2 变更：
--   1) password_hash 改为可空 —— 纯手机验证码注册的用户没有密码，NOT NULL 会导致插入失败；
--   2) phone 增加唯一键 uk_phone(phone, is_deleted) —— 验证码登录靠手机号反查账号，必须唯一；
--      采用 (phone, is_deleted) 复合唯一，避免逻辑删除的账号永久占用手机号；
--      MySQL 唯一索引允许多个 NULL，未填手机号的账号不受影响；
--   3) 新增 phone_verified —— 区分教务导入的未验证号码与用户自行验证的号码。
CREATE TABLE `sys_user` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户ID，主键',
  `user_no` VARCHAR(32) NOT NULL COMMENT '登录账号（学号 / 工号），唯一',
  `password_hash` VARCHAR(128) NULL DEFAULT NULL COMMENT '登录密码哈希值（bcrypt 加密，不存明文）；纯手机验证码用户可为空',
  `real_name` VARCHAR(50) NOT NULL COMMENT '真实姓名',
  `role` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '角色：1 学生，2 教师，3 教务管理员',
  `gender` TINYINT UNSIGNED NULL DEFAULT 0 COMMENT '性别：0 未知，1 男，2 女',
  `phone` VARCHAR(20) NULL DEFAULT NULL COMMENT '手机号（验证码登录凭据，唯一；建议加密存储）',
  `phone_verified` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '手机号是否已通过验证码校验：0 否，1 是',
  `email` VARCHAR(100) NULL DEFAULT NULL COMMENT '电子邮箱',
  `avatar_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '头像文件 URL',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '账号状态：0 禁用，1 正常',
  `last_login_at` DATETIME NULL DEFAULT NULL COMMENT '最近一次登录时间',
  `last_login_ip` VARCHAR(45) NULL DEFAULT NULL COMMENT '最近登录 IP（兼容 IPv6）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_no` (`user_no`),
  UNIQUE KEY `uk_phone` (`phone`, `is_deleted`),
  KEY `idx_role` (`role`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户账号表';

-- 表8：学生档案表
-- 注：与 sys_user 为 1:1 关系。
CREATE TABLE `student_profile` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '档案ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 sys_user.id（1:1）',
  `student_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '学号',
  `college` VARCHAR(100) NULL DEFAULT NULL COMMENT '所属学院',
  `major` VARCHAR(100) NULL DEFAULT NULL COMMENT '所学专业',
  `grade` VARCHAR(10) NULL DEFAULT NULL COMMENT '年级，如 2024',
  `class_name` VARCHAR(50) NULL DEFAULT NULL COMMENT '自然班名称',
  `enrollment_year` SMALLINT UNSIGNED NULL DEFAULT NULL COMMENT '入学年份',
  `exam_target` VARCHAR(200) NULL DEFAULT NULL COMMENT '备考目标（考研 / 考证等）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_student_profile_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_user_id` (`user_id`),
  UNIQUE KEY `uk_student_no` (`student_no`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_major` (`major`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='学生档案表';

-- 表9：教师档案表
-- 注：与 sys_user 为 1:1 关系。
CREATE TABLE `teacher_profile` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '档案ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 sys_user.id（1:1）',
  `teacher_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '工号',
  `college` VARCHAR(100) NULL DEFAULT NULL COMMENT '所属学院',
  `department` VARCHAR(100) NULL DEFAULT NULL COMMENT '系 / 教研室',
  `title` VARCHAR(50) NULL DEFAULT NULL COMMENT '职称（教授 / 副教授 / 讲师等）',
  `research_direction` VARCHAR(200) NULL DEFAULT NULL COMMENT '研究方向',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_teacher_profile_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_user_id` (`user_id`),
  UNIQUE KEY `uk_teacher_no` (`teacher_no`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='教师档案表';

-- 表10：班级表
CREATE TABLE `class_info` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '班级ID，主键',
  `class_name` VARCHAR(50) NOT NULL COMMENT '班级名称',
  `class_code` VARCHAR(32) NOT NULL COMMENT '班级编码，唯一',
  `college` VARCHAR(100) NULL DEFAULT NULL COMMENT '所属学院',
  `grade` VARCHAR(10) NULL DEFAULT NULL COMMENT '年级',
  `owner_teacher_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '负责（班主任）教师 user_id',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 停用，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_class_info_owner_teacher_id` FOREIGN KEY (`owner_teacher_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_class_code` (`class_code`),
  KEY `idx_owner_teacher_id` (`owner_teacher_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='班级表';

-- 表11：班级成员表
-- 注：联合唯一键 uk_class_user(class_id, user_id, member_type)，防止同一成员重复加入。
CREATE TABLE `class_member` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '成员记录ID，主键',
  `class_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 class_info.id',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 sys_user.id',
  `member_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '成员类型：1 学生，2 任课教师，3 助教',
  `joined_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入班级时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_class_member_class_id` FOREIGN KEY (`class_id`) REFERENCES `class_info` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_class_member_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_class_user` (`class_id`, `user_id`, `member_type`),
  KEY `idx_class_id` (`class_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='班级成员表';

-- 课程主档可独立存在，由各次开课引用。
CREATE TABLE `course_catalog` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '课程主档ID，主键',
  `course_code` VARCHAR(32) NOT NULL COMMENT '课程编码，唯一',
  `course_name` VARCHAR(100) NOT NULL COMMENT '课程名称',
  `college` VARCHAR(100) NULL DEFAULT NULL COMMENT '开课学院',
  `credit` DECIMAL(3,1) NULL DEFAULT NULL COMMENT '学分',
  `course_category` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '课程类别：1 公共课，2 专业课，3 选修课',
  `subject_type` TINYINT UNSIGNED NULL DEFAULT 6 COMMENT '学科门类：1 理工，2 文史，3 经管，4 艺术，5 教育，6 其他',
  `cover_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '课程封面 URL',
  `intro` TEXT NULL DEFAULT NULL COMMENT '课程简介',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '主档状态：0 停用，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_course_code` (`course_code`),
  KEY `idx_course_name` (`course_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='课程主档表';

-- 表12：开课记录。保留 course.id 作为教学数据的关联键。
CREATE TABLE `course` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '开课记录ID，主键',
  `catalog_id` BIGINT UNSIGNED NOT NULL COMMENT '课程主档 course_catalog.id',
  `academic_term` VARCHAR(32) NULL DEFAULT NULL COMMENT '开课学期，历史记录可为空',
  `class_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '开课班级 class_info.id',
  `teacher_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '主讲教师 user_id',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 停开，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_course_catalog_id` FOREIGN KEY (`catalog_id`) REFERENCES `course_catalog` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_course_class_id` FOREIGN KEY (`class_id`) REFERENCES `class_info` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_course_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_course_catalog_id` (`catalog_id`),
  KEY `idx_class_id` (`class_id`),
  KEY `idx_teacher_id` (`teacher_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='开课记录表';

-- 表13：章节表
-- 注：联合唯一键 uk_course_chapter(course_id, chapter_no)；parent_id 自引用实现多级章节目录。
-- parent_id 的非零值应引用本表id；同时检查父子章节属于同一课程、无目录环。
CREATE TABLE `chapter` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '章节ID，主键',
  `course_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 course.id',
  `chapter_no` VARCHAR(20) NOT NULL COMMENT '章节号，如 1.2、3.1.1',
  `chapter_name` VARCHAR(100) NOT NULL COMMENT '章节名称',
  `parent_id` BIGINT UNSIGNED NULL DEFAULT 0 COMMENT '父章节ID，0 为顶级章节',
  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '同级排序号',
  `suggest_minutes` INT NULL DEFAULT NULL COMMENT '建议学习时长（分钟）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_chapter_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_course_chapter` (`course_id`, `chapter_no`),
  KEY `idx_course_id` (`course_id`),
  KEY `idx_parent_id` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='章节表';

-- 表14：知识点表
CREATE TABLE `knowledge_point` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识点ID，主键',
  `course_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 course.id',
  `chapter_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 chapter.id',
  `kp_code` VARCHAR(32) NULL DEFAULT NULL COMMENT '知识点编码',
  `kp_name` VARCHAR(100) NOT NULL COMMENT '知识点名称',
  `is_key` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否重点：0 否，1 是',
  `is_hard` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否难点：0 否，1 是',
  `is_exam_point` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否考点：0 否，1 是',
  `is_error_prone` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否易错点：0 否，1 是',
  `importance` TINYINT UNSIGNED NOT NULL DEFAULT 3 COMMENT '重要度，取值 1～5',
  `mastery_threshold` TINYINT UNSIGNED NOT NULL DEFAULT 60 COMMENT '掌握达标阈值（0～100 分）',
  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序号',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_knowledge_point_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_point_chapter_id` FOREIGN KEY (`chapter_id`) REFERENCES `chapter` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_course_id` (`course_id`),
  KEY `idx_chapter_id` (`chapter_id`),
  KEY `idx_is_key` (`is_key`),
  KEY `idx_is_hard` (`is_hard`),
  KEY `idx_is_exam_point` (`is_exam_point`),
  KEY `idx_is_error_prone` (`is_error_prone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识点表';

-- 表15：知识文档表
CREATE TABLE `knowledge_document` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '文档ID，主键',
  `course_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 course.id',
  `chapter_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 chapter.id',
  `doc_name` VARCHAR(200) NOT NULL COMMENT '文档名称（教材 / 课件 / 真题等）',
  `doc_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '类型：1 教材，2 课件，3 题库，4 真题，5 教师补充',
  `file_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '原始文件 URL',
  `file_type` VARCHAR(20) NULL DEFAULT NULL COMMENT '文件类型：pdf / ppt / pptx / docx 等',
  `file_size` INT UNSIGNED NULL DEFAULT NULL COMMENT '文件大小（字节）',
  `page_count` INT NULL DEFAULT NULL COMMENT '页数',
  `uploader_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '上传人 user_id',
  `version_no` VARCHAR(20) NOT NULL DEFAULT 'v1.0' COMMENT '版本号',
  `audit_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '审核状态：0 待审核，1 通过，2 驳回',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_knowledge_document_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_document_chapter_id` FOREIGN KEY (`chapter_id`) REFERENCES `chapter` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_document_uploader_id` FOREIGN KEY (`uploader_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_course_id` (`course_id`),
  KEY `idx_chapter_id` (`chapter_id`),
  KEY `idx_doc_type` (`doc_type`),
  KEY `idx_uploader_id` (`uploader_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识文档表';

-- 表16：知识切片表
-- 注：文本向量（embedding）存储于专业向量数据库（如 Milvus），本表仅以 vector_id 关联引用。
CREATE TABLE `knowledge_chunk` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '切片ID，主键',
  `document_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 knowledge_document.id',
  `kp_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 knowledge_point.id',
  `course_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '冗余课程ID，加速检索',
  `chunk_index` INT NOT NULL DEFAULT 0 COMMENT '文档内切片序号',
  `content` TEXT NOT NULL COMMENT '切片正文',
  `content_summary` VARCHAR(500) NULL DEFAULT NULL COMMENT '内容摘要',
  `source_page` INT NULL DEFAULT NULL COMMENT '来源页码',
  `token_count` INT NULL DEFAULT NULL COMMENT '切片 token 数',
  `vector_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '向量库中的向量ID（embedding 引用）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_knowledge_chunk_document_id` FOREIGN KEY (`document_id`) REFERENCES `knowledge_document` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_chunk_kp_id` FOREIGN KEY (`kp_id`) REFERENCES `knowledge_point` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_chunk_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_document_id` (`document_id`),
  KEY `idx_kp_id` (`kp_id`),
  KEY `idx_course_id` (`course_id`),
  KEY `idx_vector_id` (`vector_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识切片表';

-- 表17：数字人配置表
-- user_id 的非零值应引用 sys_user.id；同一学生的默认配置唯一性由应用维护。
CREATE TABLE `avatar_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '配置ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '所属学生 user_id，0 为系统默认模板',
  `config_name` VARCHAR(50) NOT NULL COMMENT '配置名称',
  `avatar_style` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '形象风格：1 学术型，2 活泼型，3 极简型',
  `avatar_image_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '数字人形象 / 模型资源 URL',
  `voice_id` VARCHAR(32) NULL DEFAULT NULL COMMENT 'TTS 音色ID',
  `tone_style` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '语气风格：1 温和，2 活泼，3 严谨',
  `speech_rate` DECIMAL(3,2) NOT NULL DEFAULT 1.00 COMMENT '语速倍率（0.50～2.00）',
  `action_config` JSON NULL DEFAULT NULL COMMENT '动作库与触发条件配置',
  `subject_style` VARCHAR(50) NULL DEFAULT NULL COMMENT '学科风格（数学 / 英语等）',
  `is_default` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否为该学生默认配置：0 否，1 是',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='数字人配置表';

-- 表18：对话会话表
CREATE TABLE `chat_session` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '会话ID，主键',
  `session_no` VARCHAR(32) NOT NULL COMMENT '会话编号（UUID），唯一',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `course_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 course.id',
  `kp_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 knowledge_point.id',
  `scene_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '场景：1 自由答疑，2 拍照搜题，3 作业辅导，4 课堂追问，5 备考',
  `title` VARCHAR(100) NULL DEFAULT NULL COMMENT '会话标题（可由首条问题生成）',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 已结束，1 进行中',
  `message_count` INT NOT NULL DEFAULT 0 COMMENT '会话消息条数',
  `last_message_at` DATETIME NULL DEFAULT NULL COMMENT '最近一条消息时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_chat_session_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_chat_session_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_chat_session_kp_id` FOREIGN KEY (`kp_id`) REFERENCES `knowledge_point` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_session_no` (`session_no`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_course_id` (`course_id`),
  KEY `idx_kp_id` (`kp_id`),
  KEY `idx_scene_type` (`scene_type`),
  KEY `idx_last_message_at` (`last_message_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='对话会话表';

-- 表19：对话消息表
-- 注：消息为仅追加数据，不做物理修改，故只保留 create_time。
CREATE TABLE `chat_message` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '消息ID，主键',
  `session_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 chat_session.id',
  `sender_role` TINYINT UNSIGNED NOT NULL COMMENT '发送方：1 学生，2 数字人，3 系统',
  `msg_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '消息类型：1 文本，2 语音，3 图片，4 文件',
  `content` TEXT NOT NULL COMMENT '消息文本内容（语音为转写文本）',
  `media_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '语音 / 图片 / 文件 URL',
  `voice_duration` INT NULL DEFAULT NULL COMMENT '语音时长（秒）',
  `cited_sources` JSON NULL DEFAULT NULL COMMENT '引用的知识库来源（文档ID + 页码列表）',
  `guide_stage` TINYINT UNSIGNED NULL DEFAULT NULL COMMENT '引导阶段：1 思路，2 步骤，3 提示，4 总结',
  `feedback` TINYINT UNSIGNED NULL DEFAULT 0 COMMENT '学生反馈：0 未评价，1 有用，2 看不懂',
  `reply_duration_ms` INT NULL DEFAULT NULL COMMENT '数字人响应耗时（毫秒）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录生成时间（仅追加，不修改）',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_chat_message_session_id` FOREIGN KEY (`session_id`) REFERENCES `chat_session` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_session_id` (`session_id`),
  KEY `idx_sender_role` (`sender_role`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='对话消息表';

-- 表20：题库题目表
CREATE TABLE `question` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '题目ID，主键',
  `course_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 course.id',
  `kp_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '主考知识点 knowledge_point.id',
  `question_type` TINYINT UNSIGNED NOT NULL COMMENT '题型：1 单选，2 多选，3 判断，4 填空，5 简答，6 计算，7 编程，8 其他',
  `difficulty` TINYINT UNSIGNED NOT NULL DEFAULT 3 COMMENT '难度，取值 1～5',
  `content` TEXT NOT NULL COMMENT '题干（支持 LaTeX 公式与图片占位）',
  `options` JSON NULL DEFAULT NULL COMMENT '选项内容（选择题使用，以 JSON 存储各选项标号与对应文本）',
  `answer` TEXT NULL DEFAULT NULL COMMENT '标准答案',
  `analysis` TEXT NULL DEFAULT NULL COMMENT '答案解析',
  `source_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '来源：1 真题，2 教材习题，3 教师录入，4 AI 生成',
  `source_desc` VARCHAR(200) NULL DEFAULT NULL COMMENT '来源说明（年份 / 学校 / 章节）',
  `author_teacher_id` BIGINT UNSIGNED NULL COMMENT '教师录入题的原作者',
  `shared_origin_id` BIGINT UNSIGNED NULL COMMENT '从全科题库复制的原题',
  `estimated_minutes` INT NULL DEFAULT NULL COMMENT '建议作答用时（分钟）',
  `usage_count` INT NOT NULL DEFAULT 0 COMMENT '被作业 / 练习引用次数',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 下架，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_question_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_question_kp_id` FOREIGN KEY (`kp_id`) REFERENCES `knowledge_point` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_question_author_teacher` FOREIGN KEY (`author_teacher_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_question_shared_origin` FOREIGN KEY (`shared_origin_id`) REFERENCES `question` (`id`),
  UNIQUE KEY `uk_question_course_origin` (`course_id`, `shared_origin_id`),
  KEY `idx_course_id` (`course_id`),
  KEY `idx_kp_id` (`kp_id`),
  KEY `idx_question_type` (`question_type`),
  KEY `idx_difficulty` (`difficulty`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='题库题目表';

-- 表21：作业表
CREATE TABLE `homework` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '作业ID，主键',
  `course_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 course.id',
  `class_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '面向班级 class_info.id',
  `teacher_id` BIGINT UNSIGNED NOT NULL COMMENT '发布教师 user_id',
  `title` VARCHAR(100) NOT NULL COMMENT '作业标题',
  `description` TEXT NULL DEFAULT NULL COMMENT '作业说明 / 要求',
  `homework_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '类型：1 普通作业，2 模拟卷',
  `publish_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
  `deadline` DATETIME NOT NULL COMMENT '提交截止时间',
  `estimated_minutes` INT NULL DEFAULT NULL COMMENT '系统预估完成时长（分钟）',
  `allow_late` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许迟交：0 否，1 是',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 草稿，1 已发布，2 已截止，3 已归档',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_homework_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_homework_class_id` FOREIGN KEY (`class_id`) REFERENCES `class_info` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_homework_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_course_id` (`course_id`),
  KEY `idx_class_id` (`class_id`),
  KEY `idx_teacher_id` (`teacher_id`),
  KEY `idx_deadline` (`deadline`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='作业表';

-- 表22：作业题目关联表
-- 注：联合唯一键 uk_hw_question(homework_id, question_id)，实现作业与题目的多对多关联。
CREATE TABLE `homework_question` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关联ID，主键',
  `homework_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 homework.id',
  `question_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 question.id',
  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '题目在作业中的顺序号',
  `score` DECIMAL(5,1) NOT NULL DEFAULT 0 COMMENT '本题分值',
  `require_guide` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否强制引导式作答：0 否，1 是',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_homework_question_homework_id` FOREIGN KEY (`homework_id`) REFERENCES `homework` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_homework_question_question_id` FOREIGN KEY (`question_id`) REFERENCES `question` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_hw_question` (`homework_id`, `question_id`),
  KEY `idx_homework_id` (`homework_id`),
  KEY `idx_question_id` (`question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='作业题目关联表';

-- 表23：作业提交表
-- 注：联合唯一键 uk_hw_user(homework_id, user_id)，一份作业每名学生仅一条提交记录。
CREATE TABLE `homework_submission` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '提交记录ID，主键',
  `homework_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 homework.id',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `submit_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0 未开始，1 进行中，2 按时提交，3 迟交',
  `start_at` DATETIME NULL DEFAULT NULL COMMENT '开始作答时间',
  `submit_at` DATETIME NULL DEFAULT NULL COMMENT '实际提交时间',
  `used_seconds` INT NULL DEFAULT NULL COMMENT '实际作答用时（秒）',
  `objective_score` DECIMAL(5,1) NULL DEFAULT NULL COMMENT '客观题得分',
  `subjective_score` DECIMAL(5,1) NULL DEFAULT NULL COMMENT '主观题得分',
  `total_score` DECIMAL(5,1) NULL DEFAULT NULL COMMENT '总得分',
  `grade_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '批阅状态：0 待批，1 自动批改完成，2 教师批阅完成',
  `ai_comment` TEXT NULL DEFAULT NULL COMMENT 'AI 评语',
  `teacher_comment` TEXT NULL DEFAULT NULL COMMENT '教师评语',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_homework_submission_homework_id` FOREIGN KEY (`homework_id`) REFERENCES `homework` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_homework_submission_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_hw_user` (`homework_id`, `user_id`),
  KEY `idx_homework_id` (`homework_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_submit_status` (`submit_status`),
  KEY `idx_total_score` (`total_score`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='作业提交表';

-- 表24：作答明细表
-- 注：学情分析的核心事实表，作业、拍照提问、同类题练习、模考等每一次作答均落一条记录。
CREATE TABLE `answer_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '作答记录ID，主键',
  `submission_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联作业提交 homework_submission.id（自由练习为空）',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `question_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 question.id',
  `kp_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '冗余知识点ID，便于薄弱点统计',
  `source_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '来源：1 作业，2 拍照提问，3 同类题练习，4 模考，5 抽背默写',
  `user_answer` TEXT NULL DEFAULT NULL COMMENT '学生作答内容',
  `is_correct` TINYINT UNSIGNED NULL DEFAULT NULL COMMENT '判定：0 错误，1 正确，2 半对，3 待人工判定',
  `score` DECIMAL(5,1) NULL DEFAULT NULL COMMENT '本题得分',
  `used_seconds` INT NULL DEFAULT NULL COMMENT '作答用时（秒）',
  `guide_rounds` INT NOT NULL DEFAULT 0 COMMENT '引导式交互轮次',
  `answer_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '作答时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_answer_record_submission_id` FOREIGN KEY (`submission_id`) REFERENCES `homework_submission` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_answer_record_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_answer_record_question_id` FOREIGN KEY (`question_id`) REFERENCES `question` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_answer_record_kp_id` FOREIGN KEY (`kp_id`) REFERENCES `knowledge_point` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_submission_id` (`submission_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_question_id` (`question_id`),
  KEY `idx_kp_id` (`kp_id`),
  KEY `idx_source_type` (`source_type`),
  KEY `idx_is_correct` (`is_correct`),
  KEY `idx_answer_time` (`answer_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='作答明细表';

-- 表25：错题本表
-- 注：联合唯一键 uk_user_question(user_id, question_id)，同一道题对一名学生只保留一条错题记录，重复错误累加 wrong_count。
CREATE TABLE `wrong_question` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '错题记录ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `question_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 question.id',
  `kp_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联知识点ID',
  `answer_record_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最近一次作答明细 answer_record.id',
  `wrong_reason` VARCHAR(200) NULL DEFAULT NULL COMMENT '错误原因分类（概念不清 / 计算失误等）',
  `wrong_count` INT NOT NULL DEFAULT 1 COMMENT '累计错误次数',
  `mastery_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '掌握状态：0 待掌握，1 复习中，2 已掌握',
  `last_wrong_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次答错时间',
  `resolved_at` DATETIME NULL DEFAULT NULL COMMENT '确认掌握 / 移出错题本时间',
  `guide_record` TEXT NULL DEFAULT NULL COMMENT '引导式讲解过程记录',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_wrong_question_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_wrong_question_question_id` FOREIGN KEY (`question_id`) REFERENCES `question` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_wrong_question_kp_id` FOREIGN KEY (`kp_id`) REFERENCES `knowledge_point` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_wrong_question_answer_record_id` FOREIGN KEY (`answer_record_id`) REFERENCES `answer_record` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_user_question` (`user_id`, `question_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_question_id` (`question_id`),
  KEY `idx_kp_id` (`kp_id`),
  KEY `idx_answer_record_id` (`answer_record_id`),
  KEY `idx_mastery_status` (`mastery_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='错题本表';

-- 表26：学习计划表
CREATE TABLE `study_plan` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '计划ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `course_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 course.id',
  `plan_type` TINYINT UNSIGNED NOT NULL COMMENT '类型：1 预习，2 复习，3 备考',
  `title` VARCHAR(100) NOT NULL COMMENT '计划标题',
  `source_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '来源：1 系统生成，2 手动创建',
  `start_date` DATE NOT NULL COMMENT '开始日期',
  `end_date` DATE NULL DEFAULT NULL COMMENT '结束日期',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0 未开始，1 进行中，2 已完成，3 已过期',
  `progress` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '完成进度（0～100）',
  `item_count` INT NOT NULL DEFAULT 0 COMMENT '计划任务项总数',
  `finished_count` INT NOT NULL DEFAULT 0 COMMENT '已完成任务项数',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_study_plan_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_study_plan_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_user_id` (`user_id`),
  KEY `idx_course_id` (`course_id`),
  KEY `idx_plan_type` (`plan_type`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='学习计划表';

-- 表27：复习提醒表（记忆曲线）
CREATE TABLE `review_reminder` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '提醒ID，主键',
  `plan_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 study_plan.id',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `kp_id` BIGINT UNSIGNED NOT NULL COMMENT '待复习知识点 knowledge_point.id',
  `stage` TINYINT UNSIGNED NOT NULL COMMENT '记忆曲线阶段：1 当天，2 第1天，3 第2天，4 第4天，5 第7天，6 第15天',
  `remind_at` DATETIME NOT NULL COMMENT '计划提醒时间',
  `remind_content` VARCHAR(200) NULL DEFAULT NULL COMMENT '提醒形式：考点抽背 / 概念默写 / 公式速记',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0 待提醒，1 已完成，2 已跳过',
  `finished_at` DATETIME NULL DEFAULT NULL COMMENT '实际完成时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_review_reminder_plan_id` FOREIGN KEY (`plan_id`) REFERENCES `study_plan` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_review_reminder_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_review_reminder_kp_id` FOREIGN KEY (`kp_id`) REFERENCES `knowledge_point` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_plan_id` (`plan_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_kp_id` (`kp_id`),
  KEY `idx_remind_at` (`remind_at`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='复习提醒表（记忆曲线）';

-- 表28：课件与课堂录音表
CREATE TABLE `courseware` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '资料ID，主键',
  `course_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 course.id',
  `chapter_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 chapter.id',
  `teacher_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '上传教师 user_id',
  `ware_type` TINYINT UNSIGNED NOT NULL COMMENT '类型：1 课件 PPT，2 教材，3 课堂录音，4 其他',
  `title` VARCHAR(200) NOT NULL COMMENT '资料标题',
  `file_url` VARCHAR(255) NOT NULL COMMENT '课件文件 / 录音音频 URL',
  `duration_seconds` INT NULL DEFAULT NULL COMMENT '录音时长（秒）',
  `parse_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '解析状态：0 待解析，1 解析中，2 成功，3 失败',
  `structure_note` TEXT NULL DEFAULT NULL COMMENT '课件解析生成的结构化笔记',
  `transcript_text` MEDIUMTEXT NULL DEFAULT NULL COMMENT '课堂录音 ASR 转写文本',
  `key_points` TEXT NULL DEFAULT NULL COMMENT 'AI 提炼的课堂重点',
  `class_at` DATETIME NULL DEFAULT NULL COMMENT '上课时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_courseware_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_courseware_chapter_id` FOREIGN KEY (`chapter_id`) REFERENCES `chapter` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_courseware_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_course_id` (`course_id`),
  KEY `idx_chapter_id` (`chapter_id`),
  KEY `idx_teacher_id` (`teacher_id`),
  KEY `idx_ware_type` (`ware_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='课件与课堂录音表';

-- 表29：真题 / 模拟卷表
CREATE TABLE `exam_paper` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '试卷ID，主键',
  `course_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 course.id',
  `paper_name` VARCHAR(200) NOT NULL COMMENT '试卷名称',
  `paper_type` TINYINT UNSIGNED NOT NULL COMMENT '类型：1 历年真题，2 模拟卷，3 押题卷',
  `year` SMALLINT UNSIGNED NULL DEFAULT NULL COMMENT '考试年份',
  `source_desc` VARCHAR(200) NULL DEFAULT NULL COMMENT '来源说明（院校 / 地区）',
  `total_score` DECIMAL(5,1) NOT NULL DEFAULT 100 COMMENT '试卷总分',
  `duration_minutes` INT NOT NULL DEFAULT 120 COMMENT '考试时长（分钟）',
  `file_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '试卷文件 URL',
  `question_ids` JSON NULL DEFAULT NULL COMMENT '组成题目的 question.id 列表（有序）',
  `analysis_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '配套解析材料 URL',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：0 下架，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_exam_paper_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_course_id` (`course_id`),
  KEY `idx_paper_type` (`paper_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='真题 / 模拟卷表';

-- 表30：每日学习统计表
-- 注：联合唯一键 uk_user_course_date(user_id, course_id, stat_date)，由离线 / 实时统计任务每日聚合生成；course_id 为 0 表示跨课程的通用学习统计。
-- course_id 的非零值应引用 course.id；0 表示跨课程聚合统计。
CREATE TABLE `study_stat_daily` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '统计记录ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `course_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '课程ID，0 表示跨课程通用统计',
  `stat_date` DATE NOT NULL COMMENT '统计日期',
  `effective_minutes` INT NOT NULL DEFAULT 0 COMMENT '有效学习时长（分钟，剔除挂机）',
  `qa_count` INT NOT NULL DEFAULT 0 COMMENT '当日答疑次数',
  `homework_count` INT NOT NULL DEFAULT 0 COMMENT '当日完成作业数',
  `exercise_count` INT NOT NULL DEFAULT 0 COMMENT '当日练习题数',
  `correct_count` INT NOT NULL DEFAULT 0 COMMENT '当日答对题数',
  `focus_score` TINYINT UNSIGNED NULL DEFAULT NULL COMMENT '当日专注度（0～100）',
  `review_finished` INT NOT NULL DEFAULT 0 COMMENT '当日完成复习任务数',
  `avg_answer_seconds` INT NULL DEFAULT NULL COMMENT '平均作答用时（秒）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_study_stat_daily_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_user_course_date` (`user_id`, `course_id`, `stat_date`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_course_id` (`course_id`),
  KEY `idx_stat_date` (`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='每日学习统计表';

-- 表31：知识点掌握度表
-- 注：联合唯一键 uk_user_kp(user_id, kp_id)，由作答明细按知识点定期聚合计算。
CREATE TABLE `knowledge_mastery` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '掌握度记录ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `kp_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 knowledge_point.id',
  `course_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '冗余课程ID',
  `mastery_score` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '掌握度综合得分（0～100）',
  `accuracy_rate` DECIMAL(5,2) NULL DEFAULT NULL COMMENT '练习正确率（百分比）',
  `avg_answer_seconds` INT NULL DEFAULT NULL COMMENT '平均作答用时（秒）',
  `review_completion` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '复习完成度（0～100）',
  `exercise_total` INT NOT NULL DEFAULT 0 COMMENT '累计练习题数',
  `weak_flag` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否标记为薄弱点：0 否，1 是',
  `last_calc_at` DATETIME NULL DEFAULT NULL COMMENT '最近一次计算时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_knowledge_mastery_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_mastery_kp_id` FOREIGN KEY (`kp_id`) REFERENCES `knowledge_point` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_knowledge_mastery_course_id` FOREIGN KEY (`course_id`) REFERENCES `course` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_user_kp` (`user_id`, `kp_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_kp_id` (`kp_id`),
  KEY `idx_course_id` (`course_id`),
  KEY `idx_weak_flag` (`weak_flag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识点掌握度表';

-- 表32：成长报告表
-- 注：联合唯一键 uk_user_period(user_id, report_type, period_start)，每名学生每个周期仅一份报告。
CREATE TABLE `growth_report` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '报告ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `report_type` TINYINT UNSIGNED NOT NULL COMMENT '报告类型：1 周报，2 月报',
  `period_start` DATE NOT NULL COMMENT '统计周期开始日期',
  `period_end` DATE NOT NULL COMMENT '统计周期结束日期',
  `total_minutes` INT NOT NULL DEFAULT 0 COMMENT '周期内总学习时长（分钟）',
  `radar_data` JSON NOT NULL COMMENT '掌握度雷达图五维得分数据',
  `weak_subjects` JSON NULL DEFAULT NULL COMMENT '薄弱学科 / 薄弱知识点列表',
  `trend_data` JSON NULL DEFAULT NULL COMMENT '进步趋势数据（按日 / 周序列）',
  `diagnosis` TEXT NULL DEFAULT NULL COMMENT '学情诊断结论',
  `suggestions` TEXT NULL DEFAULT NULL COMMENT '个性化提升建议',
  `generate_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '生成方式：1 系统生成，2 教师补充',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_growth_report_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_user_period` (`user_id`, `report_type`, `period_start`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='成长报告表';

-- 表33：通知表
CREATE TABLE `notification` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '通知ID，主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '接收人 user_id',
  `biz_type` TINYINT UNSIGNED NOT NULL COMMENT '业务类型：1 作业截止，2 复习提醒，3 疲劳提醒，4 学情预警，5 系统通知',
  `biz_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联业务记录ID（作业ID / 提醒ID等）',
  `title` VARCHAR(100) NOT NULL COMMENT '通知标题',
  `content` VARCHAR(500) NOT NULL COMMENT '通知内容',
  `send_channel` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '发送渠道：1 站内，2 移动推送，3 短信',
  `read_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '阅读状态：0 未读，1 已读',
  `send_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
  `read_at` DATETIME NULL DEFAULT NULL COMMENT '阅读时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录生成时间（仅追加，不修改）',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_notification_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_user_id` (`user_id`),
  KEY `idx_biz_type` (`biz_type`),
  KEY `idx_read_status` (`read_status`),
  KEY `idx_send_at` (`send_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='通知表';

-- ============================================================
-- v1.2 新增（2026-11-09）：登录方式扩展
-- ============================================================

-- 表34：扫码登录白名单表（v3.0 起扫码登录已废弃，本表不再被代码引用，保留结构待清理）
-- 用途：原扫码登录时校验账号是否允许登录（接口 POST /qr/scan，已删除）。
-- 也可先用配置文件 qr.login.whitelist 维护，本表供后台可视化维护时启用。
CREATE TABLE `login_whitelist` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '白名单ID，主键',
  `account` VARCHAR(64) NOT NULL COMMENT '白名单账号（对应 sys_user.user_no，如学号 / 工号）',
  `remark` VARCHAR(128) NULL DEFAULT NULL COMMENT '备注，如：罗鸢-学生 / 2024级软件工程',
  `enabled` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用：0 停用，1 启用',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account` (`account`),
  KEY `idx_enabled` (`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='扫码登录白名单表';

-- 初始化白名单（按需启用；示例账号与演示环境一致）
-- INSERT IGNORE INTO `login_whitelist` (`account`, `remark`) VALUES
--   ('2024100236', '罗鸢-学生'),
--   ('T20001',     '王老师-教师');

-- 表35：登录审计日志表
-- 用途：手机验证码、扫码、密码三种登录方式统一留痕。
-- 说明：sys_user 仅有 last_login_at / last_login_ip 两个字段，无法满足审计要求；
--       本表为追加型日志，不做物理修改。
CREATE TABLE `auth_login_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志ID，主键',
  `user_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '登录用户ID（账号不存在或登录失败时可为空）',
  `account` VARCHAR(64) NULL DEFAULT NULL COMMENT '本次提交的登录账号 / 手机号',
  `login_type` TINYINT UNSIGNED NOT NULL COMMENT '登录方式：1 学号密码，2 工号密码，3 手机号验证码',
  `login_result` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '登录结果：0 失败，1 成功',
  `fail_reason` VARCHAR(200) NULL DEFAULT NULL COMMENT '失败原因：密码错误 / 验证码错误 等',
  `device_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '设备唯一标识（对应请求头 X-Device-Id）',
  `ip` VARCHAR(45) NULL DEFAULT NULL COMMENT '登录 IP（兼容 IPv6）',
  `user_agent` VARCHAR(255) NULL DEFAULT NULL COMMENT '客户端 User-Agent',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路ID（X-Trace-Id，见 v2.2 迁移脚本）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录发生时间（仅追加，不修改）',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_auth_login_log_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
  KEY `idx_user_id` (`user_id`),
  KEY `idx_login_type` (`login_type`),
  KEY `idx_create_time` (`create_time`),
  KEY `idx_login_trace` (`trace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='登录审计日志表';

-- ============================================================
-- 私信模块：会话摘要存 MySQL，消息本体存 MongoDB
-- ------------------------------------------------------------
-- 1) private_conversation 保存会话关系、未读数、已读和送达进度；
-- 2) 消息文档 private_message 与计数器 message_counter 见 docs/mongo/init-private-chat.js；
-- 3) 全局消息 ID 由 MongoDB message_counter 原子自增。
-- ------------------------------------------------------------

-- 表36：私信会话表
-- 约定 user_a_id < user_b_id（应用层归一化），配合 uk_pair 保证一对用户仅一条会话。
CREATE TABLE IF NOT EXISTS `private_conversation` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '会话ID，主键',
  `conversation_no` VARCHAR(32) NOT NULL COMMENT '会话编号（UUID），唯一',
  `user_a_id` BIGINT UNSIGNED NOT NULL COMMENT '对话方A，约定 user_a_id < user_b_id',
  `user_b_id` BIGINT UNSIGNED NOT NULL COMMENT '对话方B',
  `last_message_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后一条消息ID，对应 MongoDB private_message._id',
  `last_message_at` DATETIME NULL DEFAULT NULL COMMENT '最后一条消息时间，会话列表排序依据',
  `last_message_preview` VARCHAR(200) NULL DEFAULT NULL COMMENT '最后一条消息摘要（截断存储）',
  `a_unread_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'A 的未读消息数',
  `b_unread_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'B 的未读消息数',
  `a_last_read_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'A 已读到的最新消息ID（游标）',
  `b_last_read_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'B 已读到的最新消息ID（游标）',
  `a_delivered_seq` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'A 已送达到的最大 seq',
  `b_delivered_seq` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'B 已送达到的最大 seq',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_private_conversation_user_a` FOREIGN KEY (`user_a_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_private_conversation_user_b` FOREIGN KEY (`user_b_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_conversation_no` (`conversation_no`),
  UNIQUE KEY `uk_pair` (`user_a_id`, `user_b_id`),
  KEY `idx_user_a` (`user_a_id`),
  KEY `idx_user_b` (`user_b_id`),
  KEY `idx_last_message_at` (`last_message_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='私信会话表';

-- 导入后核对当前 MySQL 表数量；MongoDB 集合不计入 MySQL 表数量。
SELECT COUNT(*) AS table_count FROM information_schema.tables WHERE table_schema = 'ai_tutor' AND table_type = 'BASE TABLE';

-- ============================================================
-- 附录：已有数据库的升级脚本（新库导入请忽略本节）
-- 说明：本文件主体面向新建数据库；若库已存在，请逐条执行以下语句
--       （MySQL 8.0 不支持 ADD COLUMN IF NOT EXISTS，重复执行会报错，执行前请先确认）。
-- ------------------------------------------------------------
-- ALTER TABLE `sys_user`
--   MODIFY COLUMN `password_hash` VARCHAR(128) NULL DEFAULT NULL
--     COMMENT '登录密码哈希值（bcrypt 加密，不存明文）；纯手机验证码用户可为空';
--
-- ALTER TABLE `sys_user`
--   ADD COLUMN `phone_verified` TINYINT(1) NOT NULL DEFAULT 0
--     COMMENT '手机号是否已通过验证码校验：0 否，1 是' AFTER `phone`;
--
-- -- 建立唯一索引前先检查是否存在重复手机号，否则会执行失败：
-- -- SELECT `phone`, COUNT(*) c FROM `sys_user`
-- --  WHERE `phone` IS NOT NULL AND `is_deleted` = 0 GROUP BY `phone` HAVING c > 1;
-- ALTER TABLE `sys_user` ADD UNIQUE KEY `uk_phone` (`phone`, `is_deleted`);
--
-- -- 新增两张表（直接执行上面的 CREATE TABLE 即可，无外键冲突）
--
-- -- v2.2 登录日志增加链路ID（对应 docs/sql/v2.2_auth_login_log_trace.sql）：
-- ALTER TABLE `auth_login_log`
--   ADD COLUMN `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路ID' AFTER `user_agent`;
-- ALTER TABLE `auth_login_log` ADD INDEX `idx_login_trace` (`trace_id`);
-- ============================================================


-- ==========================================================================
-- rbac.sql   (版本 0.0)
-- ==========================================================================
USE `ai_tutor`;
-- 全局 RBAC 骨架建表与初始化脚本（Spring Security 方法级鉴权）。
-- 依赖：须先执行 ai_tutor.sql 创建 ai_tutor 库与 sys_user 表，本脚本不重建数据库。
-- 内容：sys_role / sys_permission / sys_user_role / sys_role_permission 四张标准 RBAC 表，
--   初始化 3 个角色、通配权限码 *:*、首批权限码，并按 sys_user.role 回填现有用户角色。
-- 约定：SQL 关键字小写；utf8mb4 / utf8mb4_general_ci；InnoDB；逻辑删除 is_deleted。
-- 幂等：建表使用 if not exists，初始化使用 insert ignore，可重复执行。
-- 边界：本脚本只做接口级 / 按钮级权限骨架，不含数据级权限与权限管理后台。
set names utf8mb4;
use `ai_tutor`;

-- ============================================================
-- 一、角色表
-- ============================================================
create table if not exists `sys_role` (
  `id` bigint unsigned not null auto_increment comment '角色id，主键',
  `role_code` varchar(64) not null comment '角色编码，唯一；加载时加 ROLE_ 前缀，如 ROLE_STUDENT',
  `role_name` varchar(64) not null comment '角色名称',
  `data_scope` tinyint unsigned not null default 1 comment '数据范围（预留）：1 全部数据，2 本班/本部门，3 本人；本次不启用',
  `status` tinyint unsigned not null default 1 comment '状态：0 停用，1 启用',
  `remark` varchar(255) null default null comment '备注',
  `create_time` datetime not null default current_timestamp comment '记录创建时间',
  `update_time` datetime not null default current_timestamp on update current_timestamp comment '记录最近更新时间',
  `is_deleted` tinyint(1) not null default 0 comment '逻辑删除标记：0 未删除，1 已删除',
  primary key (`id`),
  unique key `uk_role_code` (`role_code`)
) engine=innodb default charset=utf8mb4 collate=utf8mb4_general_ci comment='角色表';

-- ============================================================
-- 二、权限表
-- ============================================================
create table if not exists `sys_permission` (
  `id` bigint unsigned not null auto_increment comment '权限id，主键',
  `parent_id` bigint unsigned not null default 0 comment '父权限id，0 为顶级；用于菜单树（预留）',
  `perm_code` varchar(128) not null comment '权限码，唯一；格式 资源:动作，如 homework:create；*:* 为通配',
  `perm_name` varchar(128) not null comment '权限名称',
  `perm_type` tinyint unsigned not null default 2 comment '权限类型：1 菜单，2 操作',
  `path` varchar(255) null default null comment '前端路由路径（菜单预留，本次不做动态菜单）',
  `component` varchar(255) null default null comment '前端组件路径（菜单预留）',
  `icon` varchar(64) null default null comment '菜单图标（预留）',
  `status` tinyint unsigned not null default 1 comment '状态：0 停用，1 启用',
  `create_time` datetime not null default current_timestamp comment '记录创建时间',
  `update_time` datetime not null default current_timestamp on update current_timestamp comment '记录最近更新时间',
  `is_deleted` tinyint(1) not null default 0 comment '逻辑删除标记：0 未删除，1 已删除',
  primary key (`id`),
  unique key `uk_perm_code` (`perm_code`),
  key `idx_parent_id` (`parent_id`),
  key `idx_perm_type` (`perm_type`)
) engine=innodb default charset=utf8mb4 collate=utf8mb4_general_ci comment='权限表';

-- ============================================================
-- 三、用户-角色关联表（当前一人一角色）
-- ============================================================
create table if not exists `sys_user_role` (
  `id` bigint unsigned not null auto_increment comment '主键id',
  `user_id` bigint unsigned not null comment '用户id，关联 sys_user.id',
  `role_id` bigint unsigned not null comment '角色id，关联 sys_role.id',
  `create_time` datetime not null default current_timestamp comment '记录创建时间',
  primary key (`id`),
  unique key `uk_user_role` (`user_id`, `role_id`) comment '联合唯一：同一用户不重复绑定同一角色',
  unique key `uk_user_id` (`user_id`) comment 'user_id 唯一：强制一人一角色；后续放开多角色时删除本索引',
  constraint `fk_user_role_user_id` foreign key (`user_id`) references `sys_user` (`id`) on delete restrict on update restrict,
  constraint `fk_user_role_role_id` foreign key (`role_id`) references `sys_role` (`id`) on delete restrict on update restrict
) engine=innodb default charset=utf8mb4 collate=utf8mb4_general_ci comment='用户角色关联表';

-- ============================================================
-- 四、角色-权限关联表
-- ============================================================
create table if not exists `sys_role_permission` (
  `id` bigint unsigned not null auto_increment comment '主键id',
  `role_id` bigint unsigned not null comment '角色id，关联 sys_role.id',
  `permission_id` bigint unsigned not null comment '权限id，关联 sys_permission.id',
  primary key (`id`),
  unique key `uk_role_permission` (`role_id`, `permission_id`) comment '同一角色不重复绑定同一权限',
  constraint `fk_role_permission_role_id` foreign key (`role_id`) references `sys_role` (`id`) on delete restrict on update restrict,
  constraint `fk_role_permission_permission_id` foreign key (`permission_id`) references `sys_permission` (`id`) on delete restrict on update restrict
) engine=innodb default charset=utf8mb4 collate=utf8mb4_general_ci comment='角色权限关联表';

-- ============================================================
-- 五、初始化三个角色（id 与 sys_user.role 数字对齐：1 学生 / 2 教师 / 3 教务）
-- ============================================================
insert ignore into `sys_role` (`id`, `role_code`, `role_name`, `data_scope`, `remark`) values
  (1, 'student', '学生', 3, '学生角色，默认仅本人相关数据'),
  (2, 'teacher', '教师', 2, '教师角色，数据范围以本班/任课为主（数据级过滤本次不启用）'),
  (3, 'admin',   '教务', 1, '教务角色，持有通配权限码 *:*，默认拥有全部权限');

-- ============================================================
-- 六、初始化权限：id=1 通配码；2~6 菜单（预留）；7 起为操作权限
-- ============================================================
insert ignore into `sys_permission`
  (`id`, `parent_id`, `perm_code`, `perm_name`, `perm_type`, `path`, `component`, `icon`)
values
  -- 通配权限：教务持有，命中即放行，新增接口默认无需逐个授权
  (1,  0, '*:*',             '全部权限通配', 2, null, null, null),
  -- 菜单型权限（动态菜单本次不做，仅预留字段与类型）
  (2,  0, 'menu:homework',   '作业管理菜单', 1, '/homework', 'homework/index', 'document'),
  (3,  0, 'menu:course',     '课程中心菜单', 1, '/course',   'course/index',   'reading'),
  (4,  0, 'menu:question',   '题库菜单',     1, '/question', 'question/index', 'collection'),
  (5,  0, 'menu:chat',       '智能答疑菜单', 1, '/chat',     'chat/index',     'chat-dot-round'),
  (6,  0, 'menu:exam',       '考试试卷菜单', 1, '/exam',     'exam/index',     'tickets'),
  -- 作业模块操作
  (7,  2, 'homework:list',   '作业列表',   2, null, null, null),
  (8,  2, 'homework:view',   '作业详情',   2, null, null, null),
  (9,  2, 'homework:create', '发布作业',   2, null, null, null),
  (10, 2, 'homework:update', '修改作业',   2, null, null, null),
  (11, 2, 'homework:delete', '删除作业',   2, null, null, null),
  (12, 2, 'homework:submit', '提交作业',   2, null, null, null),
  (13, 2, 'homework:grade',  '批阅作业',   2, null, null, null),
  -- 课程模块操作
  (14, 3, 'course:list',     '课程列表',   2, null, null, null),
  (15, 3, 'course:view',     '课程详情',   2, null, null, null),
  (16, 3, 'course:create',   '新建课程',   2, null, null, null),
  (17, 3, 'course:update',   '编辑课程',   2, null, null, null),
  -- 题库模块操作
  (18, 4, 'question:list',   '题目列表',   2, null, null, null),
  (19, 4, 'question:view',   '题目详情',   2, null, null, null),
  (20, 4, 'question:create', '录入题目',   2, null, null, null),
  -- 答疑 / 考试 / 个人信息操作
  (21, 5, 'chat:send',       '发送对话',   2, null, null, null),
  (22, 6, 'exam:list',       '试卷列表',   2, null, null, null),
  (23, 6, 'exam:view',       '试卷详情',   2, null, null, null),
  (24, 0, 'profile:view',    '查看个人信息', 2, null, null, null),
  (25, 0, 'profile:update',  '更新个人信息', 2, null, null, null);

-- ============================================================
-- 七、角色-权限初始化
-- ============================================================
-- 教务：仅绑定通配码，*:* 命中后全部放行，后续新增接口无需在此追加
insert ignore into `sys_role_permission` (`role_id`, `permission_id`)
select 3, `id` from `sys_permission` where `perm_code` = '*:*';

-- 教师：作业全流程（含发布/批阅，不含学生提交）、课程与题目维护、答疑、考试、个人信息
insert ignore into `sys_role_permission` (`role_id`, `permission_id`)
select 2, p.`id`
from `sys_permission` p
where p.`perm_code` in (
  'menu:homework', 'menu:course', 'menu:question', 'menu:chat', 'menu:exam',
  'homework:list', 'homework:view', 'homework:create', 'homework:update',
  'homework:delete', 'homework:grade',
  'course:list', 'course:view', 'course:create', 'course:update',
  'question:list', 'question:view', 'question:create',
  'chat:send', 'exam:list', 'exam:view', 'profile:view', 'profile:update'
);

-- 学生：作业查看与提交、课程/题目只读、答疑、考试只读、个人信息
insert ignore into `sys_role_permission` (`role_id`, `permission_id`)
select 1, p.`id`
from `sys_permission` p
where p.`perm_code` in (
  'menu:homework', 'menu:course', 'menu:question', 'menu:chat', 'menu:exam',
  'homework:list', 'homework:view', 'homework:submit',
  'course:list', 'course:view',
  'question:list', 'question:view',
  'chat:send', 'exam:list', 'exam:view', 'profile:view', 'profile:update'
);

-- ============================================================
-- 八、按 sys_user.role 回填现有用户角色（一人一角色，user_id 唯一索引兜底）
-- ============================================================
insert ignore into `sys_user_role` (`user_id`, `role_id`)
select u.`id`,
       case u.`role` when 1 then 1 when 2 then 2 when 3 then 3 else 1 end
from `sys_user` u
where u.`is_deleted` = 0;

-- ============================================================
-- 九、权限管理类操作权限（角色/权限/用户授权；教务凭 *:* 自动拥有，无需单独授权）
-- ============================================================
insert ignore into `sys_permission`
  (`id`, `parent_id`, `perm_code`, `perm_name`, `perm_type`, `path`, `component`, `icon`)
values
  (26, 0, 'system:role:list',       '角色列表',     2, null, null, null),
  (27, 0, 'system:role:save',       '新增角色',     2, null, null, null),
  (28, 0, 'system:role:update',     '编辑角色',     2, null, null, null),
  (29, 0, 'system:role:delete',     '删除角色',     2, null, null, null),
  (30, 0, 'system:role:assign',     '角色分配权限', 2, null, null, null),
  (31, 0, 'system:permission:tree', '权限树查询',   2, null, null, null),
  (32, 0, 'system:user:list',       '用户列表',     2, null, null, null),
  (33, 0, 'system:user:assign',     '用户分配角色', 2, null, null, null);

-- ============================================================
-- 十、导入后核对
-- ============================================================
select 'sys_role' as `table_name`, count(*) as `rows` from `sys_role`
union all
select 'sys_permission', count(*) from `sys_permission`
union all
select 'sys_user_role', count(*) from `sys_user_role`
union all
select 'sys_role_permission', count(*) from `sys_role_permission`;


-- ==========================================================================
-- v1.8_track_portrait.sql   (版本 1.8)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- v1.8 埋点 + 实时特征 + 用户画像 + 学习提醒（迁移脚本）
-- 说明：本脚本幂等，可重复执行
-- 目标库：ai_tutor（MySQL 3306）
-- 内容：
--   1) track_event        埋点原始事件流水（已存在则跳过）
--   2) user_portrait_tag  用户画像标签（已存在则跳过）
--   3) notification.uk_biz 幂等唯一键（不存在时添加）
SET NAMES utf8mb4;
-- 备注：review_reminder / notification / knowledge_point / study_plan 已存在，无需重建
-- ============================================================
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `track_event` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL                COMMENT '用户ID，取自 JWT，不信任前端传值',
  `event_type`  VARCHAR(20)     NOT NULL                COMMENT '事件类型：click/like/favorite/share/stay',
  `target_type` VARCHAR(30)     DEFAULT NULL            COMMENT '目标对象类型：course/homework/question',
  `target_id`   BIGINT UNSIGNED DEFAULT NULL            COMMENT '目标对象ID',
  `page_path`   VARCHAR(200)    DEFAULT NULL            COMMENT '页面路径',
  `stay_ms`     INT UNSIGNED    DEFAULT NULL            COMMENT '停留时长(ms)，仅 stay 事件使用',
  `client_ts`   BIGINT UNSIGNED DEFAULT NULL            COMMENT '客户端时间戳(ms)，用于校正上报延迟',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '服务端接收时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_time`   (`user_id`, `create_time`)   COMMENT '按用户查时间区间：实时特征/画像聚合',
  KEY `idx_type_time`   (`event_type`, `create_time`) COMMENT '按事件类型统计：活跃度分档',
  KEY `idx_target`      (`target_type`, `target_id`)  COMMENT '按目标对象统计：内容热度'
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci
  COMMENT = '埋点原始事件流水';

CREATE TABLE IF NOT EXISTS `user_portrait_tag` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`         BIGINT UNSIGNED NOT NULL                COMMENT '用户ID，唯一',
  `active_level`    VARCHAR(10)     NOT NULL DEFAULT 'LOW'  COMMENT '活跃档位：LOW/MID/HIGH',
  `pref_type`       VARCHAR(20)     NOT NULL DEFAULT 'viewer' COMMENT '偏好类型：like/favorite/share/viewer',
  `avg_stay_ms`     BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '近窗口平均停留时长(ms)',
  `total_events`    INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口总事件数',
  `click_count`     INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口点击数',
  `like_count`      INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口点赞数',
  `favorite_count`  INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口收藏数',
  `share_count`     INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口分享数',
  `stat_date`       DATE            NOT NULL                COMMENT '统计窗口截止日期（含当天前 N 天）',
  `window_days`     INT UNSIGNED    NOT NULL DEFAULT 7      COMMENT '聚合窗口天数',
  `update_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`),
  KEY `idx_active_level` (`active_level`) COMMENT '按活跃档位筛选用户',
  KEY `idx_stat_date` (`stat_date`)       COMMENT '按统计日期排查补算'
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci
  COMMENT = '用户画像标签（离线聚合结果）';

-- notification 幂等唯一键：仅当不存在且无重复数据时添加
SET @idx_exists := (SELECT COUNT(*) FROM information_schema.statistics
                    WHERE table_schema = DATABASE() AND table_name = 'notification' AND index_name = 'uk_biz');
SET @dup_count := (SELECT COUNT(*) FROM (SELECT biz_type, biz_id FROM notification WHERE biz_id IS NOT NULL GROUP BY biz_type, biz_id HAVING COUNT(*) > 1) t);
SET @ddl := IF(@idx_exists = 0 AND @dup_count = 0,
               'ALTER TABLE `notification` ADD UNIQUE KEY `uk_biz` (`biz_type`,`biz_id`)',
               'SELECT 1');
PREPARE s FROM @ddl;
EXECUTE s;
DEALLOCATE PREPARE s;


-- ==========================================================================
-- v1.10_custom_course.sql   (版本 1.10)
-- ==========================================================================
USE `ai_tutor`;
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `teacher_custom_course` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `teacher_id` BIGINT UNSIGNED NOT NULL,
  `request_id` CHAR(36) NOT NULL,
  `source_catalog_id` BIGINT UNSIGNED DEFAULT NULL,
  `course_name` VARCHAR(100) NOT NULL,
  `subject_type` TINYINT UNSIGNED NOT NULL,
  `college` VARCHAR(100) DEFAULT NULL,
  `credit` DECIMAL(3,1) DEFAULT NULL,
  `intro` TEXT DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_custom_course_request` (`teacher_id`, `request_id`),
  KEY `idx_custom_course_source` (`source_catalog_id`),
  FOREIGN KEY (`teacher_id`) REFERENCES `sys_user` (`id`),
  FOREIGN KEY (`source_catalog_id`) REFERENCES `course_catalog` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;


-- ==========================================================================
-- v1.3_rag_increment.sql   (版本 1.3)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- AI助教系统 v1.3 增量脚本：RAG 知识库 / 文件元数据 / AI 用量日志
-- ============================================================
-- 版本：v1.3（2026-11-12）
-- 适用：MySQL 8.0；InnoDB；utf8mb4 / utf8mb4_general_ci。
-- 前置：已执行 docs/sql/ai_tutor.sql（表7～表35）与 docs/sql/rbac.sql（4 张 RBAC 表）。
--
-- 变更清单：
--   一、新增 3 张表
--     表36 knowledge_base  知识库表（私有/公共/课程三种可见范围）
--     表37 file_record     统一文件元数据表（MinIO 对象登记）
--     表38 ai_usage_log    AI 调用用量日志表（成本统计与审计）
--   二、ALTER 既有 2 张表
--     1) knowledge_document：新增 kb_id / file_id / ingest_status / ingest_error，
--        course_id 由 NOT NULL 放宽为可空（私有/公共库文档不挂课程）；
--     2) chat_session：新增 kb_id（会话挂载的知识库，本期一个会话挂一个）。
--
-- 执行路径：
--   · 已有数据库：直接执行本文件即可（CREATE TABLE 带 IF NOT EXISTS 语义保护见下，
--     ALTER 语句不可重复执行，MySQL 8.0 不支持 ADD COLUMN IF NOT EXISTS，
--     执行前请确认列与索引不存在，重复执行会报错）；
--   · 全新数据库：先执行 ai_tutor.sql、rbac.sql，再执行本文件。
--
-- 约定沿用：BIGINT UNSIGNED 主键；逻辑删除 is_deleted；外键默认 RESTRICT；
--   仅日志类表的 user 外键使用 ON DELETE SET NULL 保留审计记录。
-- ============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

-- ============================================================
-- 一、新增表
-- ============================================================

-- 表36：知识库表
-- 可见范围：1 私有（仅所有者），2 公共（全体登录用户），3 课程（课程成员/任课教师）。
-- visibility=3 时 course_id 必须非空，该约束由应用层校验，与现有库风格一致不建 CHECK。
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

-- 表37：统一文件元数据表
-- 登记 MinIO 中的对象；物理文件存 MinIO，本表只存元数据与对象 key。
-- 业务类型：1 知识库文档，2 聊天媒体，3 头像，4 数字人资源，9 其他。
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
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除；对象清理由应用处理',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_file_record_uploader_id` FOREIGN KEY (`uploader_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  KEY `idx_uploader_id` (`uploader_id`),
  KEY `idx_biz_type` (`biz_type`),
  KEY `idx_object_key` (`object_key`(100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='统一文件元数据表';

-- 表38：AI 调用用量日志表
-- 仅追加的审计数据，用于成本分析、配额核对与故障排查；用户删除时保留日志，外键置空。
-- session_id / kb_id 不建物理外键：会话与知识库删除不得阻断日志写入，引用有效性由应用保证。
CREATE TABLE IF NOT EXISTS `ai_usage_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志ID，主键',
  `user_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '调用用户 sys_user.id',
  `session_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 chat_session.id（不建物理外键）',
  `kb_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '关联 knowledge_base.id（不建物理外键）',
  `model_name` VARCHAR(50) NOT NULL COMMENT '模型名称，如 deepseek-v4-flash',
  `scene_type` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '场景：1 自由答疑，2 拍照搜题，3 作业辅导，4 课堂追问，5 备考',
  `prompt_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输入 token 数',
  `completion_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输出 token 数',
  `total_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '总 token 数',
  `duration_ms` INT UNSIGNED NULL DEFAULT NULL COMMENT '响应耗时（毫秒）',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '调用结果：0 失败，1 成功',
  `fail_reason` VARCHAR(200) NULL DEFAULT NULL COMMENT '失败原因（状态=0 时填写）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '调用发生时间（仅追加）',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_ai_usage_log_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
  KEY `idx_user_id` (`user_id`),
  KEY `idx_create_time` (`create_time`),
  KEY `idx_model_name` (`model_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='AI 调用用量日志表';

-- ============================================================
-- 二、ALTER 既有表（升级执行，不可重复执行，执行前先确认列不存在）
-- ============================================================

-- 2.1 knowledge_document：接入知识库实体与统一文件登记，并补充 RAG 入库状态
-- 2.1.1 新增 kb_id（关联知识库）
ALTER TABLE `knowledge_document`
  ADD COLUMN `kb_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '关联 knowledge_base.id' AFTER `chapter_id`,
  ADD CONSTRAINT `fk_knowledge_document_kb_id`
    FOREIGN KEY (`kb_id`) REFERENCES `knowledge_base` (`id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  ADD KEY `idx_kb_id` (`kb_id`);

-- 2.1.2 新增 file_id（关联统一文件元数据；原 file_url 等字段保留兼容）
ALTER TABLE `knowledge_document`
  ADD COLUMN `file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '关联 file_record.id' AFTER `file_url`,
  ADD CONSTRAINT `fk_knowledge_document_file_id`
    FOREIGN KEY (`file_id`) REFERENCES `file_record` (`id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  ADD KEY `idx_file_id` (`file_id`);

-- 2.1.3 course_id 放宽为可空：私有/公共知识库的文档不挂课程
ALTER TABLE `knowledge_document`
  MODIFY COLUMN `course_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '关联 course.id（课程库非空，私有/公共库可空）';

-- 2.1.4 新增 RAG 入库处理状态：0 待处理，1 处理中，2 成功，3 失败
-- 注意与 audit_status（人工审核状态）区分，二者互不替代。
ALTER TABLE `knowledge_document`
  ADD COLUMN `ingest_status` TINYINT UNSIGNED NOT NULL DEFAULT 0
    COMMENT 'RAG 入库状态：0 待处理，1 处理中，2 成功，3 失败' AFTER `audit_status`,
  ADD COLUMN `ingest_error` VARCHAR(255) NULL DEFAULT NULL
    COMMENT '入库失败原因（ingest_status=3 时填写）' AFTER `ingest_status`,
  ADD KEY `idx_ingest_status` (`ingest_status`);

-- 2.2 chat_session：新增挂载知识库
-- 本期一个会话挂一个知识库；未来支持多挂载时按架构文档新增会话-知识库关联表，
-- Qdrant 的 payload 过滤原生支持 kb_id 列表，无需改动向量结构。
ALTER TABLE `chat_session`
  ADD COLUMN `kb_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '挂载的知识库 knowledge_base.id' AFTER `kp_id`,
  ADD CONSTRAINT `fk_chat_session_kb_id`
    FOREIGN KEY (`kb_id`) REFERENCES `knowledge_base` (`id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  ADD KEY `idx_kb_id` (`kb_id`);

-- ============================================================
-- 三、执行后核对：应为 36 张表（原 33 张 + 本次 3 张）
-- ============================================================
SELECT COUNT(*) AS table_count
FROM information_schema.tables
WHERE table_schema = 'ai_tutor' AND table_type = 'BASE TABLE';

-- 列核对（应分别返回 1）：
-- SELECT COUNT(*) FROM information_schema.columns
--   WHERE table_schema='ai_tutor' AND table_name='knowledge_document' AND column_name='ingest_status';
-- SELECT COUNT(*) FROM information_schema.columns
--   WHERE table_schema='ai_tutor' AND table_name='chat_session' AND column_name='kb_id';


-- ==========================================================================
-- v1.3_rag_remaining_idempotent.sql   (版本 1.3)
-- ==========================================================================
USE `ai_tutor`;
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


-- ==========================================================================
-- v1.4_dashboard_demo.sql   (版本 1.4)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- 数据大屏演示数据（v1.4）
-- 依赖：ai_tutor.sql、rbac.sql、v1.3_rag_increment.sql 已执行
-- 说明：本脚本仅用于演示，可重复执行（第二次执行自动跳过）
--       生成 3 个班级、3 门课程、12 名学生、近 30 天学习与 AI 调用数据
-- 执行：mysql -uroot -p123456 --default-character-set=utf8mb4 < v1.4_dashboard_demo.sql
-- ============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `demo_seed_log` (
  `seed_key` VARCHAR(64) NOT NULL COMMENT '种子标识',
  `applied_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '执行时间',
  PRIMARY KEY (`seed_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='演示数据执行记录';

DROP PROCEDURE IF EXISTS `seed_dashboard_demo`;

DELIMITER $$

CREATE PROCEDURE `seed_dashboard_demo`()
BEGIN
  -- 演示账号统一密码：12345678（BCrypt $2a$10，与项目 BCryptPasswordEncoder 兼容）
  DECLARE v_pwd VARCHAR(72) DEFAULT '$2a$10$74OJ41Bimth0csaIfX6wYO3fjBSj9/Z4jdC2mpglWrvHPB4AH5sjm';
  DECLARE v_t1 BIGINT DEFAULT 0;
  DECLARE v_t2 BIGINT DEFAULT 0;
  DECLARE v_t3 BIGINT DEFAULT 0;
  DECLARE v_c1 BIGINT DEFAULT 0;
  DECLARE v_c2 BIGINT DEFAULT 0;
  DECLARE v_c3 BIGINT DEFAULT 0;
  DECLARE v_ch BIGINT DEFAULT 0;
  DECLARE v_cls1 BIGINT DEFAULT 0;
  DECLARE v_cls2 BIGINT DEFAULT 0;
  DECLARE v_cls3 BIGINT DEFAULT 0;
  DECLARE v_d INT DEFAULT 0;
  DECLARE v_date DATE;
  DECLARE v_uid BIGINT DEFAULT 0;

  IF EXISTS (SELECT 1 FROM `demo_seed_log` WHERE `seed_key` = 'dashboard_v1') THEN
    SELECT '演示数据已存在，跳过' AS message;
  ELSE
    -- ---------- 教师 ----------
    INSERT IGNORE INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`)
    VALUES ('T20002', v_pwd, '李老师', 2, 1), ('T20003', v_pwd, '赵老师', 2, 1);
    SET v_t2 = (SELECT `id` FROM `sys_user` WHERE `user_no` = 'T20002');
    SET v_t3 = (SELECT `id` FROM `sys_user` WHERE `user_no` = 'T20003');
    -- T20001 是历史演示账号，全新库上并不存在；缺失时回退到 T20002，
    -- 否则 course.teacher_id（NOT NULL）会因取到 NULL 而中断整个种子过程
    SET v_t1 = COALESCE((SELECT `id` FROM `sys_user` WHERE `user_no` = 'T20001'), v_t2);
    INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`) VALUES (v_t2, 2), (v_t3, 2);
    INSERT INTO `teacher_profile` (`user_id`, `teacher_no`, `college`, `department`, `title`)
    VALUES (v_t2, 'T20002', '计算机学院', '英语教研室', '讲师'),
           (v_t3, 'T20003', '数学学院', '高等数学教研室', '副教授');

    -- ---------- 班级 ----------
    INSERT INTO `class_info` (`class_name`, `class_code`, `college`, `grade`, `owner_teacher_id`, `status`)
    VALUES ('软件工程2401', 'SE2401', '计算机学院', '2024', v_t1, 1),
           ('软件工程2402', 'SE2402', '计算机学院', '2024', v_t2, 1),
           ('计算机科学2401', 'CS2401', '计算机学院', '2024', v_t3, 1);
    SET v_cls1 = (SELECT `id` FROM `class_info` WHERE `class_code` = 'SE2401');
    SET v_cls2 = (SELECT `id` FROM `class_info` WHERE `class_code` = 'SE2402');
    SET v_cls3 = (SELECT `id` FROM `class_info` WHERE `class_code` = 'CS2401');

    -- ---------- 课程 ----------
    INSERT INTO `course_catalog` (`course_code`, `course_name`, `college`, `credit`, `course_category`, `subject_type`, `intro`)
    VALUES ('CS101', '数据结构', '计算机学院', 4.0, 2, 1, '线性表、树、图与常用算法'),
           ('EN201', '大学英语', '外国语学院', 3.0, 1, 2, '综合英语能力训练'),
           ('MA301', '高等数学', '数学学院', 5.0, 1, 1, '极限、导数、积分与级数');
    INSERT INTO `course` (`catalog_id`, `class_id`, `teacher_id`)
    VALUES ((SELECT `id` FROM `course_catalog` WHERE `course_code` = 'CS101'), v_cls1, v_t1);
    SET v_c1 = LAST_INSERT_ID();
    INSERT INTO `course` (`catalog_id`, `class_id`, `teacher_id`)
    VALUES ((SELECT `id` FROM `course_catalog` WHERE `course_code` = 'EN201'), v_cls2, v_t2);
    SET v_c2 = LAST_INSERT_ID();
    INSERT INTO `course` (`catalog_id`, `class_id`, `teacher_id`)
    VALUES ((SELECT `id` FROM `course_catalog` WHERE `course_code` = 'MA301'), v_cls3, v_t3);
    SET v_c3 = LAST_INSERT_ID();

    -- ---------- 学生 ----------
    INSERT INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`) VALUES
      ('S2024001', v_pwd, '陈子昂', 1, 1), ('S2024002', v_pwd, '林清越', 1, 1),
      ('S2024003', v_pwd, '周雨桐', 1, 1), ('S2024004', v_pwd, '许明轩', 1, 1),
      ('S2024005', v_pwd, '吴佳宁', 1, 1), ('S2024006', v_pwd, '郑一鸣', 1, 1),
      ('S2024007', v_pwd, '孙悦然', 1, 1), ('S2024008', v_pwd, '黄思远', 1, 1),
      ('S2024009', v_pwd, '刘书瑶', 1, 1), ('S2024010', v_pwd, '张子墨', 1, 1),
      ('S2024011', v_pwd, '徐若彤', 1, 1), ('S2024012', v_pwd, '何嘉树', 1, 1);

    INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`)
    SELECT `id`, 1 FROM `sys_user` WHERE `user_no` LIKE 'S2024%';

    INSERT INTO `student_profile` (`user_id`, `student_no`, `college`, `major`, `grade`, `class_name`, `enrollment_year`)
    SELECT u.`id`, u.`user_no`, '计算机学院',
           CASE WHEN u.`user_no` <= 'S2024004' THEN '软件工程'
                WHEN u.`user_no` <= 'S2024008' THEN '软件工程'
                ELSE '计算机科学与技术' END,
           '2024',
           CASE WHEN u.`user_no` <= 'S2024004' THEN '软件工程2401'
                WHEN u.`user_no` <= 'S2024008' THEN '软件工程2402'
                ELSE '计算机科学2401' END,
           2024
    FROM `sys_user` u WHERE u.`user_no` LIKE 'S2024%';

    INSERT INTO `class_member` (`class_id`, `user_id`, `member_type`)
    SELECT CASE WHEN u.`user_no` <= 'S2024004' THEN v_cls1
                WHEN u.`user_no` <= 'S2024008' THEN v_cls2
                ELSE v_cls3 END,
           u.`id`, 1
    FROM `sys_user` u WHERE u.`user_no` LIKE 'S2024%';

    -- ---------- 章节 ----------
    INSERT INTO `chapter` (`course_id`, `chapter_no`, `chapter_name`, `sort_order`, `suggest_minutes`) VALUES
      (v_c1, '1', '线性结构', 1, 180), (v_c1, '2', '树与图', 2, 240),
      (v_c2, '1', '阅读理解', 1, 150), (v_c2, '2', '写作与翻译', 2, 150),
      (v_c3, '1', '极限与导数', 1, 200), (v_c3, '2', '积分与级数', 2, 220);

    SET v_ch = (SELECT `id` FROM `chapter` WHERE `course_id` = v_c1 AND `chapter_no` = '1');
    INSERT INTO `knowledge_point` (`course_id`, `chapter_id`, `kp_code`, `kp_name`, `is_key`, `is_hard`, `mastery_threshold`) VALUES
      (v_c1, v_ch, 'CS101-01', '顺序表与链表', 1, 0, 60),
      (v_c1, v_ch, 'CS101-02', '栈与队列', 1, 0, 60),
      (v_c1, v_ch, 'CS101-03', '串与数组', 0, 0, 60),
      (v_c1, v_ch, 'CS101-04', '递归与分治', 1, 1, 65);
    SET v_ch = (SELECT `id` FROM `chapter` WHERE `course_id` = v_c1 AND `chapter_no` = '2');
    INSERT INTO `knowledge_point` (`course_id`, `chapter_id`, `kp_code`, `kp_name`, `is_key`, `is_hard`, `mastery_threshold`) VALUES
      (v_c1, v_ch, 'CS101-05', '二叉树遍历', 1, 1, 65),
      (v_c1, v_ch, 'CS101-06', '图的存储结构', 1, 1, 65),
      (v_c1, v_ch, 'CS101-07', '最短路径算法', 1, 1, 70),
      (v_c1, v_ch, 'CS101-08', '拓扑排序', 0, 0, 60);
    SET v_ch = (SELECT `id` FROM `chapter` WHERE `course_id` = v_c2 AND `chapter_no` = '1');
    INSERT INTO `knowledge_point` (`course_id`, `chapter_id`, `kp_code`, `kp_name`, `is_key`, `is_hard`, `mastery_threshold`) VALUES
      (v_c2, v_ch, 'EN201-01', '主旨大意题', 1, 0, 60),
      (v_c2, v_ch, 'EN201-02', '细节理解题', 1, 0, 60),
      (v_c2, v_ch, 'EN201-03', '词义猜测题', 0, 1, 60),
      (v_c2, v_ch, 'EN201-04', '推理判断题', 1, 1, 65);
    SET v_ch = (SELECT `id` FROM `chapter` WHERE `course_id` = v_c2 AND `chapter_no` = '2');
    INSERT INTO `knowledge_point` (`course_id`, `chapter_id`, `kp_code`, `kp_name`, `is_key`, `is_hard`, `mastery_threshold`) VALUES
      (v_c2, v_ch, 'EN201-05', '应用文写作', 1, 0, 60),
      (v_c2, v_ch, 'EN201-06', '长难句翻译', 1, 1, 65),
      (v_c2, v_ch, 'EN201-07', '篇章衔接', 0, 0, 60),
      (v_c2, v_ch, 'EN201-08', '学术表达', 0, 1, 65);
    SET v_ch = (SELECT `id` FROM `chapter` WHERE `course_id` = v_c3 AND `chapter_no` = '1');
    INSERT INTO `knowledge_point` (`course_id`, `chapter_id`, `kp_code`, `kp_name`, `is_key`, `is_hard`, `mastery_threshold`) VALUES
      (v_c3, v_ch, 'MA301-01', '极限的计算', 1, 0, 60),
      (v_c3, v_ch, 'MA301-02', '连续性判定', 1, 0, 60),
      (v_c3, v_ch, 'MA301-03', '导数公式', 1, 0, 60),
      (v_c3, v_ch, 'MA301-04', '洛必达法则', 1, 1, 65);
    SET v_ch = (SELECT `id` FROM `chapter` WHERE `course_id` = v_c3 AND `chapter_no` = '2');
    INSERT INTO `knowledge_point` (`course_id`, `chapter_id`, `kp_code`, `kp_name`, `is_key`, `is_hard`, `mastery_threshold`) VALUES
      (v_c3, v_ch, 'MA301-05', '定积分应用', 1, 1, 65),
      (v_c3, v_ch, 'MA301-06', '级数收敛判定', 1, 1, 70),
      (v_c3, v_ch, 'MA301-07', '泰勒展开', 1, 1, 70),
      (v_c3, v_ch, 'MA301-08', '微分方程初步', 0, 0, 60);

    -- ---------- 题库 ----------
    INSERT INTO `question` (`course_id`, `kp_id`, `question_type`, `difficulty`, `content`, `answer`, `source_type`, `estimated_minutes`)
    SELECT kp.`course_id`, kp.`id`, 1, 3 - (kp.`is_hard`),
           CONCAT(kp.`kp_name`, ' 基础练习第 1 题'), 'A', 2, 5
    FROM `knowledge_point` kp;
    INSERT INTO `question` (`course_id`, `kp_id`, `question_type`, `difficulty`, `content`, `answer`, `source_type`, `estimated_minutes`)
    SELECT kp.`course_id`, kp.`id`, 1, 3 + (kp.`is_hard`),
           CONCAT(kp.`kp_name`, ' 进阶练习第 2 题'), 'B', 2, 8
    FROM `knowledge_point` kp;

    -- ---------- 作业 ----------
    INSERT INTO `homework` (`course_id`, `class_id`, `teacher_id`, `title`, `homework_type`, `publish_at`, `deadline`, `status`)
    VALUES (v_c1, v_cls1, v_t1, '数据结构 第 1 章作业', 1, DATE_SUB(NOW(), INTERVAL 10 DAY), DATE_ADD(NOW(), INTERVAL 5 DAY), 1),
           (v_c1, v_cls1, v_t1, '数据结构 第 2 章作业', 1, DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), 2),
           (v_c2, v_cls2, v_t2, '大学英语 阅读理解训练', 1, DATE_SUB(NOW(), INTERVAL 8 DAY), DATE_ADD(NOW(), INTERVAL 7 DAY), 1),
           (v_c2, v_cls2, v_t2, '大学英语 写作练习', 1, DATE_SUB(NOW(), INTERVAL 18 DAY), DATE_SUB(NOW(), INTERVAL 4 DAY), 2),
           (v_c3, v_cls3, v_t3, '高等数学 极限专项', 1, DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_ADD(NOW(), INTERVAL 9 DAY), 1),
           (v_c3, v_cls3, v_t3, '高等数学 积分专项', 1, DATE_SUB(NOW(), INTERVAL 16 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), 2);

    INSERT INTO `homework_question` (`homework_id`, `question_id`, `sort_order`, `score`)
    SELECT h.`id`, q.`id`, 1, 10
    FROM `homework` h
    JOIN `question` q ON q.`course_id` = h.`course_id`
    WHERE q.`content` LIKE '%基础练习第 1 题';

    -- ---------- 近 30 天明细数据 ----------
    SET v_d = 0;
    WHILE v_d < 30 DO
      SET v_date = DATE_SUB(CURDATE(), INTERVAL v_d DAY);

      -- 每日学习统计：每名学生 × 每门课程
      INSERT IGNORE INTO `study_stat_daily`
        (`user_id`, `course_id`, `stat_date`, `effective_minutes`, `qa_count`, `homework_count`,
         `exercise_count`, `correct_count`, `focus_score`, `review_finished`, `avg_answer_seconds`)
      SELECT u.`id`, c.`id`, v_date,
             30 + ((u.`id` * 13 + c.`id` * 7 + DAY(v_date) * 11) % 95),
             (u.`id` + c.`id` + DAY(v_date)) % 5,
             (u.`id` + DAY(v_date)) % 2,
             15,
             8 + ((u.`id` * 5 + c.`id` * 3 + DAY(v_date)) % 7),
             58 + ((u.`id` + DAY(v_date) * 3) % 38),
             (u.`id` + DAY(v_date)) % 3,
             40 + ((u.`id` + DAY(v_date) * 2) % 70)
      FROM `sys_user` u
      CROSS JOIN `course` c
      WHERE u.`user_no` LIKE 'S2024%' AND c.`id` IN (v_c1, v_c2, v_c3);

      -- 作答明细：每名学生每天约 6 条
      INSERT INTO `answer_record`
        (`user_id`, `question_id`, `kp_id`, `source_type`, `is_correct`, `score`, `used_seconds`, `answer_time`, `create_time`)
      SELECT u.`id`, q.`id`, q.`kp_id`, 1,
             IF((u.`id` + q.`id` + v_d) % 3 = 0, 0, 1),
             IF((u.`id` + q.`id` + v_d) % 3 = 0, 0, 10),
             30 + ((u.`id` * 7 + q.`id` * 3 + v_d * 5) % 150),
             TIMESTAMP(v_date, SEC_TO_TIME(8 * 3600 + ((u.`id` * 7 + q.`id` * 3 + v_d * 5) % 720) * 60)),
             TIMESTAMP(v_date, SEC_TO_TIME(8 * 3600 + ((u.`id` * 7 + q.`id` * 3 + v_d * 5) % 720) * 60))
      FROM `sys_user` u
      JOIN (SELECT `id`, `kp_id` FROM `question` WHERE `id` % 8 = 0) q
      WHERE u.`user_no` LIKE 'S2024%';

      -- AI 调用日志：每名学生每天 2 次
      INSERT INTO `ai_usage_log`
        (`user_id`, `model_name`, `scene_type`, `prompt_tokens`, `completion_tokens`, `total_tokens`,
         `duration_ms`, `status`, `create_time`)
      SELECT u.`id`, 'deepseek-v4-flash',
             1 + ((u.`id` + v_d * 2) % 5),
             280 + ((u.`id` * 7 + v_d * 13) % 520),
             140 + ((u.`id` * 11 + v_d * 17) % 420),
             420 + ((u.`id` * 7 + v_d * 13) % 520) + ((u.`id` * 11 + v_d * 17) % 420),
             700 + ((u.`id` * 13 + v_d * 19) % 2300),
             IF((u.`id` + v_d) % 23 = 0, 0, 1),
             TIMESTAMP(v_date, SEC_TO_TIME(9 * 3600 + ((u.`id` * 5 + v_d * 7) % 600) * 60))
      FROM `sys_user` u WHERE u.`user_no` LIKE 'S2024%';

      INSERT INTO `ai_usage_log`
        (`user_id`, `model_name`, `scene_type`, `prompt_tokens`, `completion_tokens`, `total_tokens`,
         `duration_ms`, `status`, `create_time`)
      SELECT u.`id`, 'deepseek-v4-flash',
             1 + ((u.`id` + v_d * 3) % 5),
             320 + ((u.`id` * 9 + v_d * 11) % 480),
             160 + ((u.`id` * 13 + v_d * 7) % 380),
             480 + ((u.`id` * 9 + v_d * 11) % 480) + ((u.`id` * 13 + v_d * 7) % 380),
             650 + ((u.`id` * 17 + v_d * 11) % 2500),
             1,
             TIMESTAMP(v_date, SEC_TO_TIME(14 * 3600 + ((u.`id` * 11 + v_d * 3) % 540) * 60))
      FROM `sys_user` u WHERE u.`user_no` LIKE 'S2024%';

      -- 答疑会话
      INSERT INTO `chat_session`
        (`session_no`, `user_id`, `course_id`, `scene_type`, `title`, `status`, `message_count`, `last_message_at`, `create_time`)
      SELECT CONCAT('DEMO-', u.`id`, '-', v_d), u.`id`, v_c1,
             1 + ((u.`id` + v_d) % 5),
             '关于知识点的答疑', 0, 3,
             TIMESTAMP(v_date, SEC_TO_TIME(10 * 3600 + ((u.`id` * 3 + v_d * 5) % 600) * 60)),
             TIMESTAMP(v_date, SEC_TO_TIME(10 * 3600 + ((u.`id` * 3 + v_d * 5) % 600) * 60))
      FROM `sys_user` u WHERE u.`user_no` LIKE 'S2024%';

      INSERT INTO `chat_message`
        (`session_id`, `sender_role`, `msg_type`, `content`, `reply_duration_ms`, `create_time`)
      SELECT s.`id`, r.`sender_role`, 1,
             CASE r.`sender_role` WHEN 1 THEN '这个概念我不太理解，能再讲讲吗？' ELSE '我们从定义入手，先看一个具体例子。' END,
             IF(r.`sender_role` = 2, 800 + (s.`id` % 1500), NULL),
             DATE_ADD(s.`create_time`, INTERVAL r.`seq` MINUTE)
      FROM `chat_session` s
      JOIN (SELECT 1 AS `seq`, 1 AS `sender_role`
            UNION ALL SELECT 2, 2
            UNION ALL SELECT 3, 1) r
      WHERE s.`session_no` LIKE 'DEMO-%';

      SET v_d = v_d + 1;
    END WHILE;

    -- ---------- 作业提交 ----------
    INSERT INTO `homework_submission`
      (`homework_id`, `user_id`, `submit_status`, `submit_at`, `used_seconds`, `objective_score`, `total_score`, `grade_status`)
    SELECT h.`id`, cm.`user_id`,
           IF((h.`id` + cm.`user_id`) % 9 = 0, 0, 2),
           IF((h.`id` + cm.`user_id`) % 9 = 0, NULL, DATE_SUB(NOW(), INTERVAL ((h.`id` + cm.`user_id`) % 7) DAY)),
           600 + ((h.`id` * 31 + cm.`user_id` * 17) % 2400),
           IF((h.`id` + cm.`user_id`) % 9 = 0, NULL, 6 + ((h.`id` + cm.`user_id`) % 5)),
           IF((h.`id` + cm.`user_id`) % 9 = 0, NULL, 60 + ((h.`id` * 7 + cm.`user_id` * 3) % 40)),
           IF((h.`id` + cm.`user_id`) % 9 = 0, 0, 2)
    FROM `homework` h
    JOIN `class_member` cm ON cm.`class_id` = h.`class_id` AND cm.`member_type` = 1;

    -- ---------- 知识点掌握度 ----------
    INSERT INTO `knowledge_mastery`
      (`user_id`, `kp_id`, `course_id`, `mastery_score`, `accuracy_rate`, `avg_answer_seconds`,
       `review_completion`, `exercise_total`, `weak_flag`, `last_calc_at`)
    SELECT u.`id`, kp.`id`, kp.`course_id`,
           32 + ((u.`id` * 17 + kp.`id` * 23) % 64),
           35 + ((u.`id` * 13 + kp.`id` * 29) % 60),
           40 + ((u.`id` + kp.`id` * 7) % 90),
           40 + ((u.`id` * 3 + kp.`id` * 11) % 60),
           20 + ((u.`id` + kp.`id`) % 80),
           IF(32 + ((u.`id` * 17 + kp.`id` * 23) % 64) < kp.`mastery_threshold`, 1, 0),
           NOW()
    FROM `sys_user` u
    CROSS JOIN `knowledge_point` kp
    WHERE u.`user_no` LIKE 'S2024%';

    -- ---------- 当日实时数据（保证大屏首屏有值） ----------
    INSERT IGNORE INTO `ai_usage_log`
      (`user_id`, `model_name`, `scene_type`, `prompt_tokens`, `completion_tokens`, `total_tokens`,
       `duration_ms`, `status`, `create_time`)
    SELECT u.`id`, 'deepseek-v4-flash', 1, 420, 210, 630,
           900 + (u.`id` % 800), 1, NOW()
    FROM `sys_user` u WHERE u.`user_no` LIKE 'S2024%';

    INSERT INTO `demo_seed_log` (`seed_key`) VALUES ('dashboard_v1');
    SELECT '演示数据生成完成' AS message;
  END IF;
END$$

DELIMITER ;

CALL `seed_dashboard_demo`();
DROP PROCEDURE IF EXISTS `seed_dashboard_demo`;


-- ==========================================================================
-- v1.5_dashboard_daily.sql   (版本 1.5)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- 数据大屏当日数据补齐（v1.5）
-- 用途：演示数据按天生成，跨天后“今日”指标会归零，执行本脚本补齐当天数据
-- 特性：幂等，可每天重复执行，不会产生重复数据
-- 执行：mysql -uroot -p123456 --default-character-set=utf8mb4 < v1.5_dashboard_daily.sql
-- ============================================================
USE `ai_tutor`;

-- 1. 当天学习统计（唯一键 uk_user_course_date 保证幂等）
INSERT IGNORE INTO `study_stat_daily`
  (`user_id`, `course_id`, `stat_date`, `effective_minutes`, `qa_count`, `homework_count`,
   `exercise_count`, `correct_count`, `focus_score`, `review_finished`, `avg_answer_seconds`)
SELECT u.`id`, c.`id`, CURDATE(),
       30 + ((u.`id` * 13 + c.`id` * 7 + DAY(CURDATE()) * 11) % 95),
       (u.`id` + c.`id` + DAY(CURDATE())) % 5,
       (u.`id` + DAY(CURDATE())) % 2,
       15,
       8 + ((u.`id` * 5 + c.`id` * 3 + DAY(CURDATE())) % 7),
       58 + ((u.`id` + DAY(CURDATE()) * 3) % 38),
       (u.`id` + DAY(CURDATE())) % 3,
       40 + ((u.`id` + DAY(CURDATE()) * 2) % 70)
FROM `sys_user` u
CROSS JOIN (
  SELECT MIN(c.`id`) AS `id`
  FROM `course` c JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
  WHERE cc.`course_code` IN ('CS101', 'EN201', 'MA301') AND c.`is_deleted` = 0
  GROUP BY cc.`id`
) c
WHERE u.`user_no` LIKE 'S2024%';

-- 2. 当天 AI 调用日志（当天已有记录的用户跳过）
INSERT INTO `ai_usage_log`
  (`user_id`, `model_name`, `scene_type`, `prompt_tokens`, `completion_tokens`, `total_tokens`,
   `duration_ms`, `status`, `create_time`)
SELECT u.`id`, 'deepseek-v4-flash',
       1 + (u.`id` % 5),
       280 + ((u.`id` * 7) % 520),
       140 + ((u.`id` * 11) % 420),
       420 + ((u.`id` * 7) % 520) + ((u.`id` * 11) % 420),
       700 + ((u.`id` * 13) % 2300),
       1,
       NOW()
FROM `sys_user` u
WHERE u.`user_no` LIKE 'S2024%'
  AND NOT EXISTS (
    SELECT 1 FROM `ai_usage_log` a
    WHERE a.`user_id` = u.`id` AND a.`create_time` >= CURDATE()
  );

-- 3. 当天答疑会话（会话号带日期，天然幂等）
INSERT INTO `chat_session`
  (`session_no`, `user_id`, `course_id`, `scene_type`, `title`, `status`, `message_count`,
   `last_message_at`, `create_time`)
SELECT CONCAT('DEMO-T-', u.`id`, '-', DATE_FORMAT(CURDATE(), '%Y%m%d')),
       u.`id`, c.`id`, 1 + (u.`id` % 5), '关于知识点的答疑', 0, 0, NOW(), NOW()
FROM `sys_user` u
CROSS JOIN (
  SELECT MIN(c.`id`) AS `id`
  FROM `course` c JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
  WHERE cc.`course_code` = 'CS101' AND c.`is_deleted` = 0
  GROUP BY cc.`id`
) c
WHERE u.`user_no` LIKE 'S2024%'
  AND NOT EXISTS (
    SELECT 1 FROM `chat_session` s
    WHERE s.`session_no` = CONCAT('DEMO-T-', u.`id`, '-', DATE_FORMAT(CURDATE(), '%Y%m%d'))
  );

-- 4. 当天作答明细（大屏不直接使用，供后续扩展）
INSERT INTO `answer_record`
  (`user_id`, `question_id`, `kp_id`, `source_type`, `is_correct`, `score`, `used_seconds`,
   `answer_time`, `create_time`)
SELECT u.`id`, q.`id`, q.`kp_id`, 1,
       IF((u.`id` + q.`id`) % 3 = 0, 0, 1),
       IF((u.`id` + q.`id`) % 3 = 0, 0, 10),
       30 + ((u.`id` * 7 + q.`id` * 3) % 150),
       NOW(), NOW()
FROM `sys_user` u
JOIN (SELECT `id`, `kp_id` FROM `question` WHERE `id` % 8 = 0) q
WHERE u.`user_no` LIKE 'S2024%'
  AND NOT EXISTS (
    SELECT 1 FROM `answer_record` r
    WHERE r.`user_id` = u.`id` AND r.`answer_time` >= CURDATE()
  );

-- 校验输出
SELECT DATE(CURDATE()) AS `date`,
       (SELECT COUNT(*) FROM `study_stat_daily` WHERE `stat_date` = CURDATE()) AS `stat_rows`,
       (SELECT COUNT(*) FROM `ai_usage_log` WHERE `create_time` >= CURDATE()) AS `ai_rows`,
       (SELECT COUNT(*) FROM `chat_session` WHERE `create_time` >= CURDATE()) AS `session_rows`;


-- ==========================================================================
-- v1.7_private_demo.sql   (版本 1.7)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- AI助教系统 v1.7 演示数据：WebSocket 1对1实时对话（私信）
-- ============================================================
-- 版本：v1.7（2026-11-21）
-- 依赖：ai_tutor.sql、rbac.sql、v1.3_rag_increment.sql 已执行
-- 执行：mysql -uroot -p123456 --default-character-set=utf8mb4 < v1.7_private_demo.sql
--
-- 用途：
--   既有种子数据（v1.4）只创建了学生成员的 class_member 记录，
--   没有任何教师被加入班级，导致"同老师 + 同课程"的师生私信关系一条也建立不起来。
--   本脚本补充教师成员记录，使师生私信可演示。
--
-- 变更清单（仅追加，不修改任何既有数据）：
--   1) class_member：补充 2 条教师成员记录
--        · 李老师(id=1) → 软件工程2402(class_id=2)，对应课程 EN201 大学英语
--        · 赵老师(id=2) → 计算机科学2401(class_id=3)，对应课程 MA301 高等数学
--
-- 明确不做的事：
--   · 不修改 course.teacher_id（CS101 数据结构仍为 NULL，该课程本期无师生私信）
--   · 不修改任何 sys_user.role（teacher 账号仍保持原角色）
--   · 不删除、不更新任何既有行
--
-- 幂等说明：
--   class_member 已有唯一键 uk_class_user(class_id, user_id, member_type)，
--   配合 INSERT IGNORE 可重复执行，重复执行不会报错也不会产生重复数据。
--
-- 执行后预期私信关系：
--   学生 ↔ 学生：同班级学生之间可互发（按课程口径，同班即同课程）
--   学生 ↔ 教师：
--     · 吴佳宁/郑一鸣/孙悦然/黄思远  ↔ 李老师（EN201 大学英语）
--     · 刘书瑶/张子墨/徐若彤/何嘉树  ↔ 赵老师（MA301 高等数学）
--     · 陈子昂/林清越/周雨桐/许明轩  ↔ 无对应教师（CS101 未配置 teacher_id）
-- ============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

-- ------------------------------------------------------------
-- 1. 补充教师班级成员记录
--    member_type = 2 表示任课教师（1 学生 / 2 任课教师 / 3 助教）
--    使用 SELECT ... WHERE EXISTS 方式，保证用户与班级存在时才插入，
--    避免因种子数据缺失导致外键报错。
-- ------------------------------------------------------------

-- 1.1 李老师（工号 T20002）加入 软件工程2402（班级编码 SE2402）—— 对应 EN201 大学英语
--     按工号 + 班级编码定位，避免换库后硬编码 id 对不上导致静默不插入
INSERT IGNORE INTO `class_member` (`class_id`, `user_id`, `member_type`, `joined_at`)
SELECT ci.`id`, u.`id`, 2, NOW()
FROM `sys_user` u
JOIN `class_info` ci ON ci.`class_code` = 'SE2402' AND ci.`is_deleted` = 0
WHERE u.`user_no` = 'T20002' AND u.`is_deleted` = 0 AND u.`role` = 2;

-- 1.2 赵老师（工号 T20003）加入 计算机科学2401（班级编码 CS2401）—— 对应 MA301 高等数学
INSERT IGNORE INTO `class_member` (`class_id`, `user_id`, `member_type`, `joined_at`)
SELECT ci.`id`, u.`id`, 2, NOW()
FROM `sys_user` u
JOIN `class_info` ci ON ci.`class_code` = 'CS2401' AND ci.`is_deleted` = 0
WHERE u.`user_no` = 'T20003' AND u.`is_deleted` = 0 AND u.`role` = 2;

-- ============================================================
-- 验证语句（执行后手工核对）
-- ============================================================

-- 2.1 各班级的师生构成
SELECT
    ci.`id` AS 班级ID,
    ci.`class_code` AS 班级编码,
    ci.`class_name` AS 班级名称,
    GROUP_CONCAT(DISTINCT CASE WHEN cm.`member_type` = 1 THEN u.`real_name` END SEPARATOR ', ') AS 学生,
    GROUP_CONCAT(DISTINCT CASE WHEN cm.`member_type` IN (2, 3) THEN u.`real_name` END SEPARATOR ', ') AS 教师
FROM `class_info` ci
LEFT JOIN `class_member` cm ON cm.`class_id` = ci.`id` AND cm.`is_deleted` = 0
LEFT JOIN `sys_user` u ON u.`id` = cm.`user_id` AND u.`is_deleted` = 0
WHERE ci.`is_deleted` = 0
GROUP BY ci.`id`, ci.`class_code`, ci.`class_name`
ORDER BY ci.`id`;

-- 2.2 可用的师生私信关系（按"同老师 + 同课程"口径推导）
--     条件：course.teacher_id 非空；学生在 course.class_id 对应班级中；
--           且该教师也在同一班级（member_type in 2,3）。
SELECT
    c.`id` AS 课程ID,
    cc.`course_code` AS 课程编码,
    cc.`course_name` AS 课程名称,
    t.`real_name` AS 教师,
    s.`real_name` AS 学生
FROM `course` c
JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
JOIN `sys_user` t ON t.`id` = c.`teacher_id` AND t.`is_deleted` = 0
JOIN `class_member` cmt ON cmt.`class_id` = c.`class_id`
                       AND cmt.`user_id` = c.`teacher_id`
                       AND cmt.`member_type` IN (2, 3)
                       AND cmt.`is_deleted` = 0
JOIN `class_member` cms ON cms.`class_id` = c.`class_id`
                       AND cms.`member_type` = 1
                       AND cms.`is_deleted` = 0
JOIN `sys_user` s ON s.`id` = cms.`user_id` AND s.`is_deleted` = 0
WHERE c.`is_deleted` = 0
  AND c.`status` = 1
ORDER BY c.`id`, s.`id`;

-- ============================================================
-- 附：本次明确不处理的数据问题（留待后续按需修正）
-- ============================================================
-- 1) course.id = 1（CS101 数据结构）的 teacher_id 为 NULL，
--    该课程没有任何师生私信关系；如需启用，另行执行：
--      UPDATE course SET teacher_id = 1 WHERE id = 1;
-- 2) sys_user.user_no = 'teacher'（id=16）的 role 为 1（学生），
--    该账号登录后进入学生端；如需作为教师账号使用，另行执行：
--      UPDATE sys_user SET role = 2 WHERE user_no = 'teacher';
-- 3) 上述两条均会修改既有数据，本期按要求不执行。
-- ============================================================


-- ==========================================================================
-- v1.8_class_enrollment.sql   (版本 1.8)
-- ==========================================================================
USE `ai_tutor`;
-- MySQL 8.0. 在 ai_tutor.sql 和 RBAC 初始化后执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `class_join_request` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `class_id` BIGINT UNSIGNED NOT NULL,
  `student_id` BIGINT UNSIGNED NOT NULL,
  `status` VARCHAR(10) NOT NULL DEFAULT 'PENDING',
  `requested_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `reviewer_id` BIGINT UNSIGNED NULL,
  `reviewed_at` DATETIME NULL,
  PRIMARY KEY (`id`),
  KEY `idx_join_student_class` (`student_id`, `class_id`, `id`),
  KEY `idx_join_class_status` (`class_id`, `status`, `id`),
  CONSTRAINT `fk_join_class` FOREIGN KEY (`class_id`) REFERENCES `class_info` (`id`),
  CONSTRAINT `fk_join_student` FOREIGN KEY (`student_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_join_reviewer` FOREIGN KEY (`reviewer_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `chk_join_request_status` CHECK (`status` IN ('PENDING', 'APPROVED', 'REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;


-- ==========================================================================
-- v1.9_course_catalog_cleanup.sql   (版本 1.9)
-- ==========================================================================
USE `ai_tutor`;
-- MySQL 8.0. 新版应用已完成课程读写验证后执行。可重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

DROP PROCEDURE IF EXISTS `cleanup_course_catalog`;
DELIMITER $$
CREATE PROCEDURE `cleanup_course_catalog`()
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'course' AND column_name = 'course_code') THEN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'course'
                     AND column_name = 'catalog_id' AND is_nullable = 'NO') THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Run course catalog expansion first';
    END IF;

    ALTER TABLE `course`
      DROP INDEX `uk_course_code`, DROP INDEX `idx_course_name`,
      DROP COLUMN `course_code`, DROP COLUMN `course_name`, DROP COLUMN `college`, DROP COLUMN `credit`,
      DROP COLUMN `course_category`, DROP COLUMN `subject_type`, DROP COLUMN `cover_url`, DROP COLUMN `intro`,
      COMMENT = '开课记录表';
  END IF;
END$$
DELIMITER ;
CALL `cleanup_course_catalog`();
DROP PROCEDURE `cleanup_course_catalog`;


-- ==========================================================================
-- v1.9_course_catalog_expand.sql   (版本 1.9)
-- ==========================================================================
USE `ai_tutor`;
-- MySQL 8.0. 停止旧版写入后执行，再启动新版应用。
-- 可重复执行。保留 course.id 和历史关联，旧列允许为空以便新版写入。
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `course_catalog` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '课程主档ID，主键',
  `course_code` VARCHAR(32) NOT NULL COMMENT '课程编码，唯一',
  `course_name` VARCHAR(100) NOT NULL COMMENT '课程名称',
  `college` VARCHAR(100) NULL DEFAULT NULL COMMENT '开课学院',
  `credit` DECIMAL(3,1) NULL DEFAULT NULL COMMENT '学分',
  `course_category` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '课程类别：1 公共课，2 专业课，3 选修课',
  `subject_type` TINYINT UNSIGNED NULL DEFAULT 6 COMMENT '学科门类：1 理工，2 文史，3 经管，4 艺术，5 教育，6 其他',
  `cover_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '课程封面 URL',
  `intro` TEXT NULL DEFAULT NULL COMMENT '课程简介',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '主档状态：0 停用，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_course_code` (`course_code`),
  KEY `idx_course_name` (`course_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='课程主档表';

DROP PROCEDURE IF EXISTS `expand_course_catalog`;
DELIMITER $$
CREATE PROCEDURE `expand_course_catalog`()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                 WHERE table_schema = DATABASE() AND table_name = 'course' AND column_name = 'catalog_id') THEN
    ALTER TABLE `course`
      ADD COLUMN `catalog_id` BIGINT UNSIGNED NULL COMMENT '课程主档 course_catalog.id' AFTER `id`,
      ADD COLUMN `academic_term` VARCHAR(32) NULL DEFAULT NULL COMMENT '开课学期，历史记录可为空' AFTER `catalog_id`;
  END IF;

  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'course' AND column_name = 'course_code') THEN
    INSERT INTO `course_catalog` (`course_code`, `course_name`, `college`, `credit`, `course_category`,
                                  `subject_type`, `cover_url`, `intro`, `create_time`, `update_time`, `is_deleted`)
    SELECT c.`course_code`, c.`course_name`, c.`college`, c.`credit`, c.`course_category`,
           c.`subject_type`, c.`cover_url`, c.`intro`, c.`create_time`, c.`update_time`, c.`is_deleted`
    FROM `course` c
    LEFT JOIN `course_catalog` cc ON cc.`course_code` = c.`course_code`
    WHERE c.`catalog_id` IS NULL AND cc.`id` IS NULL;

    UPDATE `course` c JOIN `course_catalog` cc ON cc.`course_code` = c.`course_code`
    SET c.`catalog_id` = cc.`id`, c.`update_time` = c.`update_time`
    WHERE c.`catalog_id` IS NULL;

    IF EXISTS (SELECT 1 FROM `course` WHERE `catalog_id` IS NULL) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Course catalog backfill is incomplete';
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'course'
                 AND column_name = 'course_code' AND is_nullable = 'NO') THEN
      ALTER TABLE `course`
        MODIFY COLUMN `catalog_id` BIGINT UNSIGNED NOT NULL COMMENT '课程主档 course_catalog.id',
        MODIFY COLUMN `course_code` VARCHAR(32) NULL DEFAULT NULL COMMENT '旧课程编码，待清理',
        MODIFY COLUMN `course_name` VARCHAR(100) NULL DEFAULT NULL COMMENT '旧课程名称，待清理',
        ADD KEY `idx_course_catalog_id` (`catalog_id`),
        ADD CONSTRAINT `fk_course_catalog_id` FOREIGN KEY (`catalog_id`) REFERENCES `course_catalog` (`id`)
          ON DELETE RESTRICT ON UPDATE RESTRICT;
    END IF;
  END IF;
END$$
DELIMITER ;
CALL `expand_course_catalog`();
DROP PROCEDURE `expand_course_catalog`;


-- ==========================================================================
-- v1.11_custom_course_discovery.sql   (版本 1.11)
-- ==========================================================================
USE `ai_tutor`;
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @custom_course_publication_ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'teacher_custom_course' AND column_name = 'published_at'),
  'DO 0',
  'ALTER TABLE teacher_custom_course ADD COLUMN published_at DATETIME DEFAULT NULL, ADD KEY idx_custom_course_publication (published_at)'
);
PREPARE custom_course_publication_stmt FROM @custom_course_publication_ddl;
EXECUTE custom_course_publication_stmt;
DEALLOCATE PREPARE custom_course_publication_stmt;

CREATE TABLE IF NOT EXISTS `student_custom_course_action` (
  `student_id` BIGINT UNSIGNED NOT NULL,
  `course_id` BIGINT UNSIGNED NOT NULL,
  `reaction_type` VARCHAR(8) NOT NULL,
  `active` TINYINT(1) NOT NULL DEFAULT 0,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`student_id`, `course_id`, `reaction_type`),
  KEY `idx_custom_course_action_type` (`reaction_type`, `active`, `update_time`),
  KEY `idx_custom_course_action_course` (`course_id`),
  FOREIGN KEY (`student_id`) REFERENCES `sys_user` (`id`),
  FOREIGN KEY (`course_id`) REFERENCES `teacher_custom_course` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;


-- ==========================================================================
-- v1.12_course_recommendation_events.sql   (版本 1.12)
-- ==========================================================================
USE `ai_tutor`;
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @recommendation_event_ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'track_event' AND column_name = 'session_id'),
  'DO 0',
  'ALTER TABLE track_event ADD COLUMN session_id CHAR(36) DEFAULT NULL'
);
PREPARE recommendation_event_stmt FROM @recommendation_event_ddl;
EXECUTE recommendation_event_stmt;
DEALLOCATE PREPARE recommendation_event_stmt;

SET @recommendation_window_index_ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'track_event' AND index_name = 'idx_track_target_time'),
  'DO 0',
  'ALTER TABLE track_event ADD KEY idx_track_target_time (target_type, create_time, id)'
);
PREPARE recommendation_window_index_stmt FROM @recommendation_window_index_ddl;
EXECUTE recommendation_window_index_stmt;
DEALLOCATE PREPARE recommendation_window_index_stmt;


-- ==========================================================================
-- v2.0_log_management.sql   (版本 2.0)
-- ==========================================================================
USE `ai_tutor`;
-- 日志管理增量脚本（v2.0）
-- 依赖：须先执行 ai_tutor.sql 与 rbac.sql。
-- 内容：
--   1. sys_operation_log 操作日志表，追加型，不做修改与逻辑删除；
--   2. sys_permission 增加 system:log:list 权限码（教务凭 *:* 通配自动放行，无需单独授权）。
-- 约定：SQL 关键字小写；utf8mb4 / utf8mb4_general_ci；InnoDB；幂等可重复执行。
set names utf8mb4;
use `ai_tutor`;

-- ============================================================
-- 一、操作日志表
-- ============================================================
create table if not exists `sys_operation_log` (
  `id` bigint unsigned not null auto_increment comment '主键id',
  `title` varchar(64) not null comment '操作标题，如 新增用户',
  `business_type` tinyint unsigned not null default 5 comment '业务类型：1新增 2修改 3删除 4导出 5其他',
  `request_url` varchar(255) not null comment '请求地址',
  `request_method` varchar(10) not null comment 'HTTP 方法',
  `trace_id` varchar(64) null comment '链路ID，与响应头 X-Trace-Id 对齐',
  `request_param` text null comment '请求参数 JSON',
  `user_id` bigint unsigned null comment '操作人id，未登录场景为空',
  `ip` varchar(45) null comment '操作 IP',
  `status` tinyint unsigned not null default 1 comment '操作结果：0异常 1正常',
  `error_msg` text null comment '异常消息',
  `cost_time` bigint unsigned not null default 0 comment '接口耗时（毫秒）',
  `create_time` datetime not null default current_timestamp comment '操作时间',
  primary key (`id`),
  key `idx_user_id` (`user_id`),
  key `idx_create_time` (`create_time`),
  key `idx_business_type` (`business_type`),
  key `idx_operation_trace` (`trace_id`)
) engine=innodb default charset=utf8mb4 collate=utf8mb4_general_ci comment='操作日志表';

-- ============================================================
-- 二、日志查询权限码
-- ============================================================
insert ignore into `sys_permission`
  (`parent_id`, `perm_code`, `perm_name`, `perm_type`, `path`, `component`, `icon`)
values
  (0, 'system:log:list', '日志查询', 2, null, null, null);

-- ============================================================
-- 三、导入后核对
-- ============================================================
select 'sys_operation_log' as `table_name`, count(*) as `rows` from `sys_operation_log`
union all
select 'sys_permission', count(*) from `sys_permission`;


-- ==========================================================================
-- v2.1_operation_log_trace.sql   (版本 2.1)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- v2.1 操作日志增加 trace_id（迁移脚本）
-- 依赖：须先执行 v2.0_log_management.sql（sys_operation_log 建表）
-- 说明：本脚本幂等，可重复执行
-- 目标库：ai_tutor（MySQL 3306）
-- 内容：
--   1) sys_operation_log 增加 trace_id 列（位于 request_method 之后）；
--   2) 增加 trace_id 普通索引，支持按链路精确查询；
--   3) 导入后核对。
-- 备注：列允许 NULL，历史记录保持为空，页面以 “-” 展示，不做历史回填。
-- ============================================================
set names utf8mb4;
use `ai_tutor`;

-- ------------------------------------------------------------
-- 一、trace_id 列：不存在时添加
-- ------------------------------------------------------------
set @col_exists := (
  select count(*) from information_schema.columns
  where table_schema = database()
    and table_name = 'sys_operation_log'
    and column_name = 'trace_id');
set @ddl := if(
  @col_exists = 0,
  'alter table `sys_operation_log` add column `trace_id` varchar(64) null comment ''链路ID'' after `request_method`',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 二、trace_id 索引：不存在时添加
-- ------------------------------------------------------------
set @idx_exists := (
  select count(*) from information_schema.statistics
  where table_schema = database()
    and table_name = 'sys_operation_log'
    and index_name = 'idx_operation_trace');
set @ddl := if(
  @idx_exists = 0,
  'alter table `sys_operation_log` add index `idx_operation_trace` (`trace_id`)',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 三、导入后核对
-- ------------------------------------------------------------
select
  (select count(*) from information_schema.columns
     where table_schema = database() and table_name = 'sys_operation_log' and column_name = 'trace_id')
  as `trace_id_column`,
  (select count(*) from information_schema.statistics
     where table_schema = database() and table_name = 'sys_operation_log' and index_name = 'idx_operation_trace')
  as `trace_id_index`;


-- ==========================================================================
-- v2.1_user_activation.sql   (版本 2.1)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- v2.1 用户激活制
-- 账号不再允许自助注册：由管理员手动新增或 Excel 批量导入产生，
-- 初始状态为「待激活」，学生/教师凭学号/工号 + 初始密码激活后设置新密码。
-- ============================================================

ALTER TABLE `sys_user`
  MODIFY COLUMN `status` TINYINT UNSIGNED NOT NULL DEFAULT 1
  COMMENT '账号状态：0 禁用，1 正常，2 待激活';

-- 存量账号保持原状态，不强制重新激活。


-- ==========================================================================
-- v2.2_auth_login_log_trace.sql   (版本 2.2)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- v2.2 登录日志增加 trace_id（迁移脚本）
-- 依赖：须先执行 v2.0_log_management.sql（含 auth_login_log 建表）
-- 说明：本脚本幂等，可重复执行
-- 目标库：ai_tutor（MySQL 3306）
-- 内容：
--   1) auth_login_log 增加 trace_id 列（位于 user_agent 之后）；
--   2) 增加 trace_id 普通索引，支持按链路精确查询；
--   3) 导入后核对。
-- 备注：列允许 NULL，历史记录保持为空，页面以 “—” 展示，不做历史回填。
--       写入点唯一：AuthServiceImpl.recordLog(...)，取当前请求的 TraceContext.get()。
-- ============================================================
set names utf8mb4;
use `ai_tutor`;

-- ------------------------------------------------------------
-- 一、trace_id 列：不存在时添加
-- ------------------------------------------------------------
set @col_exists := (
  select count(*) from information_schema.columns
  where table_schema = database()
    and table_name = 'auth_login_log'
    and column_name = 'trace_id');
set @ddl := if(
  @col_exists = 0,
  'alter table `auth_login_log` add column `trace_id` varchar(64) null comment ''链路ID'' after `user_agent`',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 二、trace_id 索引：不存在时添加
-- ------------------------------------------------------------
set @idx_exists := (
  select count(*) from information_schema.statistics
  where table_schema = database()
    and table_name = 'auth_login_log'
    and index_name = 'idx_login_trace');
set @ddl := if(
  @idx_exists = 0,
  'alter table `auth_login_log` add index `idx_login_trace` (`trace_id`)',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 三、导入后核对
-- ------------------------------------------------------------
select
  (select count(*) from information_schema.columns
     where table_schema = database() and table_name = 'auth_login_log' and column_name = 'trace_id')
  as `trace_id_column`,
  (select count(*) from information_schema.statistics
     where table_schema = database() and table_name = 'auth_login_log' and index_name = 'idx_login_trace')
  as `trace_id_index`;


-- ==========================================================================
-- v2.2_log_query_index.sql   (版本 2.2)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- v2.2 日志审计查询索引
-- 目的：支撑「某天、某人、某结果」的审计查询与 traceId 精确定位。
-- 适用：MySQL 8.0，库名 ai_tutor。
-- 幂等：MySQL 不支持 ADD INDEX IF NOT EXISTS，这里用 information_schema
--       判断后动态拼 ALTER，重复执行不会报 Duplicate key name。
-- ============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

-- ---------- sys_operation_log ----------
SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_create_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_create_time (create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_user_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_user_time (user_id, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_status_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_status_time (status, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_business_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_business_time (business_type, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_trace'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_trace (trace_id)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

-- ---------- auth_login_log ----------
SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'auth_login_log' AND index_name = 'idx_login_create_time'),
  'SELECT 1', 'ALTER TABLE auth_login_log ADD INDEX idx_login_create_time (create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'auth_login_log' AND index_name = 'idx_login_ip_time'),
  'SELECT 1', 'ALTER TABLE auth_login_log ADD INDEX idx_login_ip_time (ip, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'auth_login_log' AND index_name = 'idx_login_trace'),
  'SELECT 1', 'ALTER TABLE auth_login_log ADD INDEX idx_login_trace (trace_id)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;


-- ==========================================================================
-- v2.3_log_monthly_archive.sql   (版本 2.3)
-- ==========================================================================
USE `ai_tutor`;
-- =====================================================================
-- v2.3 审计日志按月归档
--
-- 背景：sys_operation_log / auth_login_log 只增不删，长期运行后单表膨胀，
-- 拖慢分页查询并占用空间。归档表与主表结构一致，把超过保留期的行
-- 分批搬到 *_archive 表，主表保持小而快；归档表只做低频追溯查询。
--
-- 执行方式：用 mysql 客户端执行本脚本（存储过程依赖 DELIMITER 语法）。
-- 归档动作需人工或运维定时调用，不默认自动执行，避免误删审计数据。
-- =====================================================================

-- 归档表：结构与主表完全一致（含索引），重复执行不报错
CREATE TABLE IF NOT EXISTS sys_operation_log_archive LIKE sys_operation_log;
CREATE TABLE IF NOT EXISTS auth_login_log_archive LIKE auth_login_log;

DELIMITER $$

-- 操作日志归档：把 create_time 早于 cutoff 的行分批搬迁
DROP PROCEDURE IF EXISTS archive_sys_operation_logs$$
CREATE PROCEDURE archive_sys_operation_logs(IN cutoff DATETIME)
BEGIN
    DECLARE rows_deleted INT DEFAULT 1;

    WHILE rows_deleted > 0 DO
        -- 先插入归档表；INSERT IGNORE 保证重复执行时主键冲突不报错
        INSERT IGNORE INTO sys_operation_log_archive
        SELECT *
        FROM sys_operation_log
        WHERE create_time < cutoff
        LIMIT 1000;

        -- 再删除主表同批数据，每批 1000 行，避免大事务长时间锁表
        DELETE FROM sys_operation_log
        WHERE create_time < cutoff
        LIMIT 1000;

        SET rows_deleted = ROW_COUNT();
    END WHILE;
END$$

-- 登录日志归档，逻辑同上
DROP PROCEDURE IF EXISTS archive_auth_login_logs$$
CREATE PROCEDURE archive_auth_login_logs(IN cutoff DATETIME)
BEGIN
    DECLARE rows_deleted INT DEFAULT 1;

    WHILE rows_deleted > 0 DO
        INSERT IGNORE INTO auth_login_log_archive
        SELECT *
        FROM auth_login_log
        WHERE create_time < cutoff
        LIMIT 1000;

        DELETE FROM auth_login_log
        WHERE create_time < cutoff
        LIMIT 1000;

        SET rows_deleted = ROW_COUNT();
    END WHILE;
END$$

DELIMITER ;

-- =====================================================================
-- 手动调用示例：归档 6 个月前的数据（保留窗口可按团队策略调整）
-- =====================================================================
-- CALL archive_sys_operation_logs(DATE_SUB(CURDATE(), INTERVAL 6 MONTH));
-- CALL archive_auth_login_logs(DATE_SUB(CURDATE(), INTERVAL 6 MONTH));

-- =====================================================================
-- 可选：MySQL 事件调度，每月 1 号凌晨自动归档 6 个月前数据。
-- 启用前提：SET GLOBAL event_scheduler = ON;
-- =====================================================================
-- CREATE EVENT IF NOT EXISTS evt_monthly_archive_operation
--     ON SCHEDULE EVERY 1 MONTH STARTS DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 1 MONTH), '%Y-%m-01 02:00:00')
--     DO CALL archive_sys_operation_logs(DATE_SUB(NOW(), INTERVAL 6 MONTH));
--
-- CREATE EVENT IF NOT EXISTS evt_monthly_archive_login
--     ON SCHEDULE EVERY 1 MONTH STARTS DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 1 MONTH), '%Y-%m-01 02:00:00')
--     DO CALL archive_auth_login_logs(DATE_SUB(NOW(), INTERVAL 6 MONTH));

-- 归档后查询示例（直接查归档表，或 UNION 两表）
-- SELECT * FROM sys_operation_log_archive WHERE trace_id = 'xxxx';


-- ==========================================================================
-- v2.4_shared_question_bank.sql   (版本 2.4)
-- ==========================================================================
USE `ai_tutor`;
-- 全科题库。可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE ai_tutor;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'question' AND column_name = 'author_teacher_id'
), 'SELECT 1',
   'ALTER TABLE question ADD COLUMN author_teacher_id BIGINT UNSIGNED NULL,
      ADD CONSTRAINT fk_question_author_teacher FOREIGN KEY (author_teacher_id) REFERENCES sys_user(id)');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'question' AND column_name = 'shared_origin_id'
), 'SELECT 1',
   'ALTER TABLE question ADD COLUMN shared_origin_id BIGINT UNSIGNED NULL,
      ADD UNIQUE KEY uk_question_course_origin (course_id, shared_origin_id),
      ADD CONSTRAINT fk_question_shared_origin FOREIGN KEY (shared_origin_id) REFERENCES question(id)');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'question' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE question MODIFY course_id BIGINT UNSIGNED NULL,
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL,
      ADD CONSTRAINT fk_question_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id),
      ADD UNIQUE KEY uk_question_custom_origin (custom_course_id, shared_origin_id),
      ADD CONSTRAINT ck_question_one_course CHECK ((course_id IS NULL) <> (custom_course_id IS NULL))');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

-- 历史教师录入题没有作者字段，使用原课程的任课教师。
UPDATE question q
JOIN course c ON c.id = q.course_id
SET q.author_teacher_id = c.teacher_id
WHERE q.source_type = 3 AND q.author_teacher_id IS NULL AND q.shared_origin_id IS NULL;

-- 下架不完整的选择题，保留已发布作业中的题目、答题和错题记录。
UPDATE question
SET status = 0
WHERE status = 1 AND is_deleted = 0 AND question_type IN (1, 2)
  AND (options IS NULL OR JSON_TYPE(options) NOT IN ('OBJECT', 'ARRAY') OR JSON_LENGTH(options) < 2);


-- ==========================================================================
-- v2.5_catalog_teacher.sql   (版本 2.5)
-- ==========================================================================
USE `ai_tutor`;
USE ai_tutor;
-- 在课程主档迁移后执行。保留已有开课的任教资格。
CREATE TABLE IF NOT EXISTS course_catalog_teacher (
  catalog_id BIGINT UNSIGNED NOT NULL,
  teacher_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (catalog_id, teacher_id),
  KEY idx_teacher_catalog (teacher_id, catalog_id),
  FOREIGN KEY (catalog_id) REFERENCES course_catalog(id),
  FOREIGN KEY (teacher_id) REFERENCES sys_user(id)
) ENGINE=InnoDB;

INSERT INTO course_catalog_teacher (catalog_id, teacher_id)
SELECT DISTINCT c.catalog_id, c.teacher_id FROM course c
JOIN sys_user u ON u.id = c.teacher_id AND u.role = 2
JOIN course_catalog cc ON cc.id = c.catalog_id
WHERE c.is_deleted = 0
ON DUPLICATE KEY UPDATE teacher_id = course_catalog_teacher.teacher_id;


-- ==========================================================================
-- v2.5_custom_course_knowledge.sql   (版本 2.5)
-- ==========================================================================
USE `ai_tutor`;
-- 自建课知识点维护（14.5 / 14.6）：章节与知识点支持绑定自建课。可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE ai_tutor;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'chapter' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE chapter MODIFY course_id BIGINT UNSIGNED NULL,
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER course_id,
      ADD UNIQUE KEY uk_chapter_custom_course (custom_course_id, chapter_no),
      ADD CONSTRAINT fk_chapter_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id),
      ADD CONSTRAINT ck_chapter_one_course CHECK ((course_id IS NULL) <> (custom_course_id IS NULL))');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'knowledge_point' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE knowledge_point MODIFY course_id BIGINT UNSIGNED NULL,
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER course_id,
      ADD KEY idx_kp_custom_course_id (custom_course_id),
      ADD CONSTRAINT fk_knowledge_point_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id),
      ADD CONSTRAINT ck_knowledge_point_one_course CHECK ((course_id IS NULL) <> (custom_course_id IS NULL))');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;


-- ==========================================================================
-- v2.5_growth_report_task.sql   (版本 2.5)
-- ==========================================================================
USE `ai_tutor`;
-- =============================================================
-- v2.5 成长报告生成任务表（成员D：学情统计与报告）
-- 依据：《学情统计口径基线(成员D)》5.4 节
-- 说明：
--   1) growth_report 只有唯一键 uk_user_period，没有生成过程状态，
--      前端提交生成后无法感知“计算中/成功/失败”，故补本表。
--   2) status 对齐接口文档 4.9 节：0 待处理，1 处理中，2 成功，3 失败。
--   3) task_no 是返回给前端的 task_id（字符串），主键 id 仅内部使用。
-- =============================================================
CREATE TABLE IF NOT EXISTS `growth_report_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '任务ID，主键',
  `task_no` VARCHAR(32) NOT NULL COMMENT '任务编号（UUID 简写），返回给前端的 task_id',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `report_type` TINYINT UNSIGNED NOT NULL COMMENT '报告类型：1 周报，2 月报',
  `period_start` DATE NOT NULL COMMENT '统计周期开始日期',
  `period_end` DATE NOT NULL COMMENT '统计周期结束日期',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0 待处理，1 处理中，2 成功，3 失败',
  `report_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '成功后关联 growth_report.id',
  `error_msg` VARCHAR(500) NULL DEFAULT NULL COMMENT '失败原因（仅失败时写入）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '任务创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '任务最近更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_growth_report_task_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_user_status` (`user_id`, `status`),
  KEY `idx_report_id` (`report_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='成长报告生成任务表';


-- ==========================================================================
-- v2.6_operation_log_operator.sql   (版本 2.6)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- v2.6 操作日志增加操作人账号（迁移脚本）
-- 依赖：须先执行 v2.0_log_management.sql（sys_operation_log 建表）
-- 说明：本脚本幂等，可重复执行
-- 目标库：ai_tutor（MySQL 3307）
--
-- 背景：sys_operation_log 原来只有 user_id，排查时得先查 sys_user 才知道是谁；
--       用户被删除后 user_id 变成悬挂引用，永久丢失「是谁操作的」。
--
-- 设计：user_id 保留为关联键，新增 operator_account 作可读标识，两者并存：
--       1) user_id 供程序关联与统计；
--       2) operator_account 存学号/工号，供人工排查，且用户行删除后仍可追溯；
--       3) 匿名接口（如账号激活）由业务方通过 OperationContext.putOperator 写入。
--
-- 内容：
--   1) sys_operation_log 增加 operator_account 列（位于 user_id 之后）；
--   2) 增加普通索引，支持按账号查询；
--   3) 导入后核对。
-- 备注：列允许 NULL，历史记录保持为空，页面以 “-” 展示，不做历史回填。
-- ============================================================
set names utf8mb4;
use `ai_tutor`;

-- ------------------------------------------------------------
-- 一、operator_account 列：不存在时添加
-- ------------------------------------------------------------
set @col_exists := (
  select count(*) from information_schema.columns
  where table_schema = database()
    and table_name = 'sys_operation_log'
    and column_name = 'operator_account');
set @ddl := if(
  @col_exists = 0,
  'alter table `sys_operation_log` add column `operator_account` varchar(64) null comment ''操作人账号（学号/工号），匿名接口由业务方写入'' after `user_id`',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 二、operator_account 索引：不存在时添加
-- ------------------------------------------------------------
set @idx_exists := (
  select count(*) from information_schema.statistics
  where table_schema = database()
    and table_name = 'sys_operation_log'
    and index_name = 'idx_operation_operator');
set @ddl := if(
  @idx_exists = 0,
  'alter table `sys_operation_log` add index `idx_operation_operator` (`operator_account`)',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 三、导入后核对
-- ------------------------------------------------------------
select
  (select count(*) from information_schema.columns
     where table_schema = database() and table_name = 'sys_operation_log'
       and column_name = 'operator_account')
  as `operator_account_column`,
  (select count(*) from information_schema.statistics
     where table_schema = database() and table_name = 'sys_operation_log'
       and index_name = 'idx_operation_operator')
  as `operator_account_index`;


-- ==========================================================================
-- v2.7_catalog_teacher.sql   (版本 2.7)
-- ==========================================================================
USE `ai_tutor`;
USE ai_tutor;
-- 在课程主档迁移后执行。保留已有开课的任教资格。
CREATE TABLE IF NOT EXISTS course_catalog_teacher (
  catalog_id BIGINT UNSIGNED NOT NULL,
  teacher_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (catalog_id, teacher_id),
  KEY idx_teacher_catalog (teacher_id, catalog_id),
  FOREIGN KEY (catalog_id) REFERENCES course_catalog(id),
  FOREIGN KEY (teacher_id) REFERENCES sys_user(id)
) ENGINE=InnoDB;

INSERT INTO course_catalog_teacher (catalog_id, teacher_id)
SELECT DISTINCT c.catalog_id, c.teacher_id FROM course c
JOIN sys_user u ON u.id = c.teacher_id AND u.role = 2
JOIN course_catalog cc ON cc.id = c.catalog_id
WHERE c.is_deleted = 0
ON DUPLICATE KEY UPDATE teacher_id = course_catalog_teacher.teacher_id;


-- ==========================================================================
-- v2.7_kb_ingest_task.sql   (版本 2.7)
-- ==========================================================================
USE `ai_tutor`;
-- =============================================================
-- v2.7 知识库文档入库任务表（成员 E：知识库管理与资料入库）
-- 依据：《知识库与资料入库开发文档(成员E)》2.7 节、接口文档 4.9 / 17.4.2
-- 说明：
--   1) 接口文档 4.9 的异步任务进度查询 status 口径：0 待处理，1 处理中，2 成功，3 失败；
--   2) task_no 是返回给前端的 task_id（字符串），主键 id 仅内部使用；
--   3) 与成员 D 的 growth_report_task 分表维护，口径一致、互不冲突；
--   4) 需要先执行 docs/sql/ai_tutor.sql 与 v1.3_rag_increment.sql（knowledge_base /
--      knowledge_document / knowledge_chunk 就绪）。
-- 执行：mysql -uroot -p123456 --default-character-set=utf8mb4 < v2.7_kb_ingest_task.sql
-- =============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `kb_ingest_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '任务ID，主键',
  `task_no` VARCHAR(32) NOT NULL COMMENT '任务编号（返回给前端的 task_id）',
  `document_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 knowledge_document.id',
  `kb_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 knowledge_base.id',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '触发人 sys_user.id（任务归属校验）',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0 待处理，1 处理中，2 成功，3 失败',
  `progress` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '进度百分比 0~100',
  `msg` VARCHAR(255) NULL DEFAULT NULL COMMENT '进度说明 / 失败原因',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '任务创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '任务最近更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_document_id` (`document_id`),
  KEY `idx_kb_id` (`kb_id`),
  KEY `idx_user_id` (`user_id`),
  CONSTRAINT `fk_kb_ingest_task_document_id` FOREIGN KEY (`document_id`) REFERENCES `knowledge_document` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_kb_ingest_task_kb_id` FOREIGN KEY (`kb_id`) REFERENCES `knowledge_base` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_kb_ingest_task_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识库文档入库任务表';


-- ==========================================================================
-- v2.8_custom_course_class.sql   (版本 2.8)
-- ==========================================================================
USE `ai_tutor`;
-- 自建课与班级关联：教师自建课归属教师，通过班级组织学生；
-- 学生凭班级号（class_code）申请加入班级，审批通过后即加入对应课程。可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'class_info' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE class_info
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER owner_teacher_id,
      ADD KEY idx_class_custom_course (custom_course_id),
      ADD CONSTRAINT fk_class_info_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id)'
);
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;


-- ==========================================================================
-- v2.9_study_plan_custom_course.sql   (版本 2.9)
-- ==========================================================================
USE `ai_tutor`;
-- 学习计划关联课程：除正式开课记录 course.id 外，支持关联教师自建课 teacher_custom_course.id。
-- 可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'study_plan' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE study_plan
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER course_id,
      ADD KEY idx_study_plan_custom_course (custom_course_id),
      ADD CONSTRAINT fk_study_plan_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id)'
);
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;


-- ==========================================================================
-- v2.10_custom_course_code.sql   (版本 2.10)
-- ==========================================================================
USE `ai_tutor`;
-- 自建课程号：每门教师自建课分配唯一课程号（6 位数字），学生可按课程号或课程名称查找课程并申请加入对应班级。
-- 可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'teacher_custom_course' AND column_name = 'course_code'
), 'SELECT 1',
   'ALTER TABLE teacher_custom_course ADD COLUMN course_code VARCHAR(32) NULL AFTER teacher_id'
);
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

-- 为历史自建课回填唯一课程号（6 位数字，700000 + id）
UPDATE teacher_custom_course
SET course_code = LPAD(700000 + id, 6, '0')
WHERE course_code IS NULL OR course_code = '';

SET @idx = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'teacher_custom_course' AND index_name = 'uk_custom_course_code'
), 'SELECT 1',
   'ALTER TABLE teacher_custom_course MODIFY COLUMN course_code VARCHAR(32) NOT NULL, ADD UNIQUE KEY uk_custom_course_code (course_code)'
);
PREPARE statement_handle FROM @idx;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;


-- ==========================================================================
-- v2.11_chat_message_media_url_widen.sql   (版本 2.11)
-- ==========================================================================
USE `ai_tutor`;
-- =====================================================================
-- v2.11_chat_message_media_url_widen.sql
--
-- 背景：FR-03「图片搜题」需要把图片存进消息，供历史回看。
--       图片地址是 MinIO 预签名 URL，实测长度约 348 字符
--       （含 X-Amz-Credential / X-Amz-Signature 等参数），
--       而 chat_message.media_url 原本是 varchar(255)，写入时报
--       「Data too long」→ 被 DbExceptionClassifier 翻译成
--       「输入内容超长，请精简后重试」，导致图片消息整条落库失败。
--
-- 处理：把 media_url 放宽到 varchar(1024)，足够容纳签名 URL 与后续
--       可能出现的多参数地址；同时补注释说明用途。
--
-- 幂等：重复执行安全（MODIFY COLUMN 可重复执行）。
-- =====================================================================

USE ai_tutor;

ALTER TABLE `chat_message`
    MODIFY COLUMN `media_url` VARCHAR(1024) NULL COMMENT '媒体文件地址（图片/音频/文件，含预签名参数）';

-- 验证：应显示 varchar(1024)
-- SHOW COLUMNS FROM chat_message LIKE 'media_url';


-- ==========================================================================
-- v2.12_private_message_tables.sql   (版本 2.12)
-- ==========================================================================
USE `ai_tutor`;
-- ===========================================================================
-- 私信功能表结构补齐（B 组 FR-01 师生私信）
--
-- 背景：private_message 与 message_id_seq 早期是手工建在生产库里的，
--       脚本库里一直没有对应的建表语句。换机器部署（答辩环境）时
--       这两个表不会被创建，师生私信会直接报「表不存在」。
--
-- 本脚本把它们正式纳入版本管理，可重复执行。
-- ===========================================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

-- ---------------------------------------------------------------------------
-- 1) 私信消息表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `private_message` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '消息ID，主键，兼作游标分页的游标',
  `conversation_id` bigint unsigned NOT NULL COMMENT '关联 private_conversation.id',
  `seq` bigint unsigned NOT NULL COMMENT '会话内单调递增序号，由 Redis INCR 发号，从 1 开始连续',
  `sender_id` bigint unsigned NOT NULL COMMENT '发送者 user_id',
  `receiver_id` bigint unsigned NOT NULL COMMENT '接收者 user_id（冗余，便于补拉）',
  `content` text COLLATE utf8mb4_general_ci NOT NULL COMMENT '消息文本内容',
  `msg_type` tinyint unsigned NOT NULL DEFAULT '1' COMMENT '消息类型：1 文本，2 图片，3 文件',
  `media_url` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '图片/文件 URL（msg_type != 1 时使用）',
  `client_msg_id` varchar(64) COLLATE utf8mb4_general_ci NOT NULL COMMENT '客户端生成的幂等ID（UUID）',
  `delivered_at` datetime DEFAULT NULL COMMENT '送达时间（在线推送成功时回写）',
  `read_at` datetime DEFAULT NULL COMMENT '已读时间',
  `recall_status` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '撤回状态：0 正常，1 已撤回（预留）',
  `report_status` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '举报状态：0 无，1 已举报（预留）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录生成时间（仅追加，不修改）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_client` (`sender_id`,`client_msg_id`),
  UNIQUE KEY `uk_conv_seq` (`conversation_id`,`seq`),
  KEY `idx_conv_id` (`conversation_id`,`id`),
  KEY `idx_receiver_unread` (`receiver_id`,`read_at`),
  KEY `idx_sender_id` (`sender_id`),
  KEY `idx_conv_seq` (`conversation_id`,`seq`),
  CONSTRAINT `fk_private_message_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `private_conversation` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_private_message_receiver` FOREIGN KEY (`receiver_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_private_message_sender` FOREIGN KEY (`sender_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_seq_positive` CHECK ((`seq` >= 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='私信消息表';

-- ---------------------------------------------------------------------------
-- 2) 全局消息ID序列（供 MongoDB 消息主键使用）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `message_id_seq` (
  `id` tinyint unsigned NOT NULL COMMENT '固定为 1，保证单行',
  `current_id` bigint unsigned NOT NULL DEFAULT '0' COMMENT '已分配到的最大消息ID',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='全局消息ID序列（供 MongoDB 消息主键使用）';

-- 初始化单行（重复执行不会产生第二行）
INSERT IGNORE INTO `message_id_seq` (`id`, `current_id`) VALUES (1, 0);


-- ==========================================================================
-- private_chat_demo_data.sql   (版本 0.0)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- 私信功能演示数据
-- ============================================================
-- 用途：建立“班级—课程—学生成员”关系，使私信联系人列表可正常展示。
-- 特点：可重复执行，不会重复插入成员。
-- 执行：
--   docker exec -i aitutor-mysql mysql -uroot -p123456 --default-character-set=utf8mb4 ai_tutor < docs/sql/private_chat_demo_data.sql
-- ============================================================

SET NAMES utf8mb4;
USE `ai_tutor`;

START TRANSACTION;

-- 1. 创建演示班级
-- 班主任不再硬编码 id：优先取工号 T10001，否则回退到任意一名未删除教师，
-- 避免换库后 owner_teacher_id 指向不存在的用户而触发外键失败
INSERT INTO `class_info` (
    `class_name`, `class_code`, `college`, `grade`,
    `owner_teacher_id`, `status`, `is_deleted`
)
SELECT '软件工程演示班', 'DEMO-SE-2024', '软件学院', '2024', u.`id`, 1, 0
FROM `sys_user` u
WHERE u.`role` = 2 AND u.`is_deleted` = 0
ORDER BY (u.`user_no` = 'T10001') DESC, u.`id`
LIMIT 1
ON DUPLICATE KEY UPDATE
    `class_name` = VALUES(`class_name`),
    `college` = VALUES(`college`),
    `grade` = VALUES(`grade`),
    `owner_teacher_id` = VALUES(`owner_teacher_id`),
    `status` = 1,
    `is_deleted` = 0;

-- 2. 定位演示班级
SELECT @class_id := `id`
FROM `class_info`
WHERE `class_code` = 'DEMO-SE-2024';

-- 3. 定位每门课程的第一条开课记录，作为旧版演示数据的开课记录。
SELECT MIN(CASE WHEN cc.`course_code` = 'CS101' THEN c.`id` END),
       MIN(CASE WHEN cc.`course_code` = 'EN201' THEN c.`id` END),
       MIN(CASE WHEN cc.`course_code` = 'MA301' THEN c.`id` END)
INTO @demo_cs101_id, @demo_en201_id, @demo_ma301_id
FROM `course` c JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
WHERE cc.`course_code` IN ('CS101', 'EN201', 'MA301');

UPDATE `course`
SET `class_id` = @class_id,
    `status` = 1,
    `is_deleted` = 0
WHERE `id` IN (@demo_cs101_id, @demo_en201_id, @demo_ma301_id) AND @class_id IS NOT NULL;

-- 3.1 让工号 T10001 的教师真正承担 CS101
--     教师端联系人按「我任课班级的学生」推导，若该教师没有任何课程，登录后联系人列表为空。
--     v1.4 造的 T20002/T20003 密码哈希未知、无法登录，因此把 CS101 归到 T10001 名下。
UPDATE `course` c
JOIN `sys_user` u ON u.`user_no` = 'T10001' AND u.`is_deleted` = 0 AND u.`role` = 2
SET c.`teacher_id` = u.`id`
WHERE c.`id` = @demo_cs101_id;

-- 4. 将现有学生加入演示班级（按角色筛选，不再硬编码用户 id）
INSERT INTO `class_member` (
    `class_id`, `user_id`, `member_type`, `joined_at`
)
SELECT @class_id, u.`id`, 1, NOW()
FROM `sys_user` u
WHERE @class_id IS NOT NULL
  AND u.`role` = 1
  AND u.`status` = 1
  AND u.`is_deleted` = 0
ON DUPLICATE KEY UPDATE
    `is_deleted` = 0;

COMMIT;

-- 5. 验证数据
SELECT `id`, `class_name`, `class_code`, `owner_teacher_id`, `status`, `is_deleted`
FROM `class_info`
WHERE `class_code` = 'DEMO-SE-2024';

SELECT c.`id`, cc.`course_code`, cc.`course_name`, c.`class_id`, c.`teacher_id`, c.`status`, c.`is_deleted`
FROM `course` c JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
WHERE c.`id` IN (@demo_cs101_id, @demo_en201_id, @demo_ma301_id)
ORDER BY c.`id`;

SELECT cm.`class_id`, cm.`user_id`, u.`user_no`, u.`real_name`,
       cm.`member_type`, cm.`is_deleted`
FROM `class_member` cm
JOIN `sys_user` u ON u.`id` = cm.`user_id`
WHERE cm.`class_id` = @class_id
ORDER BY cm.`member_type`, cm.`user_id`;


-- ==========================================================================
-- zz_demo_private_chat_setup.sql   (版本 0.0)
-- ==========================================================================
USE `ai_tutor`;
-- ============================================================
-- 私信功能最小演示数据
-- 目的：建立「班级 - 学生 - 老师 - 课程」关系，让私信联系人可见
-- 关系链：
--   T20002（李老师，role=2）＝ 授课老师
--   S001 / S002（学生，role=1）同班，且都选了 T20002 的课
-- 结果：
--   S001 ↔ S002     可私信（同学）
--   S001 ↔ T20002   可私信（学生 → 我的老师）
--   S002 ↔ T20002   可私信
--   T20002 ↔ T20003 不可私信（教师之间不开放）
-- ============================================================
SET NAMES utf8mb4;
USE ai_tutor;

-- 1. 班级（owner_teacher_id 指向李老师，先查一下它的 id）
INSERT INTO `class_info` (`class_name`, `class_code`, `college`, `grade`, `owner_teacher_id`, `status`)
SELECT '2024级计算机1班', 'C2024CS01', '计算机学院', '2024',
       (SELECT id FROM sys_user WHERE user_no = 'T20002' LIMIT 1), 1
WHERE NOT EXISTS (SELECT 1 FROM class_info WHERE class_code = 'C2024CS01');

-- 2. 两个学生账号（密码与 T20002 相同：123456）
--    复用 T20002 的 password_hash，避免自己生成 bcrypt
INSERT INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`)
SELECT 'S001', (SELECT password_hash FROM sys_user WHERE user_no = 'T20002' LIMIT 1), '张同学', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_no = 'S001');

INSERT INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`)
SELECT 'S002', (SELECT password_hash FROM sys_user WHERE user_no = 'T20002' LIMIT 1), '李同学', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_no = 'S002');

-- 3. 学生加入班级（member_type = 1 表示学生）
INSERT INTO `class_member` (`class_id`, `user_id`, `member_type`)
SELECT c.id, u.id, 1
FROM class_info c, sys_user u
WHERE c.class_code = 'C2024CS01'
  AND u.user_no = 'S001'
  AND NOT EXISTS (SELECT 1 FROM class_member cm WHERE cm.class_id = c.id AND cm.user_id = u.id);

INSERT INTO `class_member` (`class_id`, `user_id`, `member_type`)
SELECT c.id, u.id, 1
FROM class_info c, sys_user u
WHERE c.class_code = 'C2024CS01'
  AND u.user_no = 'S002'
  AND NOT EXISTS (SELECT 1 FROM class_member cm WHERE cm.class_id = c.id AND cm.user_id = u.id);

-- 4. 课程主档和李老师在演示班级的开课记录。
INSERT INTO `course_catalog` (`course_code`, `course_name`, `college`, `credit`, `course_category`)
SELECT 'C001', '大学英语（一）', '计算机学院', 3.0, 1
WHERE NOT EXISTS (SELECT 1 FROM course_catalog WHERE course_code = 'C001');

INSERT INTO `course` (`catalog_id`, `class_id`, `teacher_id`)
SELECT cc.id, ci.id, t.id
FROM course_catalog cc
JOIN class_info ci ON ci.class_code = 'C2024CS01' AND ci.is_deleted = 0
JOIN sys_user t ON t.user_no = 'T20002' AND t.role = 2 AND t.is_deleted = 0
WHERE cc.course_code = 'C001' AND cc.status = 1 AND cc.is_deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM course c WHERE c.catalog_id = cc.id AND c.class_id = ci.id
        AND c.teacher_id = t.id AND c.is_deleted = 0
  );

-- 5. 学生端资料（部分业务可能要求）
INSERT INTO `student_profile` (`user_id`, `student_no`, `college`, `major`, `grade`, `class_name`)
SELECT u.id, 'S001', '计算机学院', '计算机科学与技术', '2024', '2024级计算机1班'
FROM sys_user u WHERE u.user_no = 'S001'
  AND NOT EXISTS (SELECT 1 FROM student_profile sp WHERE sp.user_id = u.id);

INSERT INTO `student_profile` (`user_id`, `student_no`, `college`, `major`, `grade`, `class_name`)
SELECT u.id, 'S002', '计算机学院', '计算机科学与技术', '2024', '2024级计算机1班'
FROM sys_user u WHERE u.user_no = 'S002'
  AND NOT EXISTS (SELECT 1 FROM student_profile sp WHERE sp.user_id = u.id);

-- ============================================================
-- 验证查询
-- ============================================================
SELECT '=== 用户 ===' AS section;
SELECT id, user_no, real_name, role FROM sys_user WHERE user_no IN ('T20002','T20003','S001','S002') ORDER BY id;

SELECT '=== 班级 ===' AS section;
SELECT id, class_name, class_code FROM class_info WHERE class_code='C2024CS01';

SELECT '=== 班级成员 ===' AS section;
SELECT cm.id, cm.class_id, u.user_no, u.real_name, cm.member_type
FROM class_member cm JOIN sys_user u ON u.id = cm.user_id
WHERE cm.class_id = (SELECT id FROM class_info WHERE class_code='C2024CS01');

SELECT '=== 课程 ===' AS section;
SELECT c.id, cc.course_code, cc.course_name, c.class_id, c.teacher_id
FROM course c
JOIN course_catalog cc ON cc.id = c.catalog_id
JOIN class_info ci ON ci.id = c.class_id
WHERE cc.course_code = 'C001' AND ci.class_code = 'C2024CS01' AND c.is_deleted = 0;
