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