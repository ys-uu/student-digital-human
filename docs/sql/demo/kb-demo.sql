-- ============================================================
-- 知识库演示数据（成员 E）
-- 依赖：ai_tutor.sql、rbac.sql、v1.3_rag_increment.sql、v2.7_kb_ingest_task.sql 已执行；
--       演示账号 T20001（教师）存在（v1.4_dashboard_demo.sql / accounts.sql）。
-- 说明：只创建 3 个知识库（公共库 / 课程库 / 私有库）；文档与可检索样例由
--       scripts/kb_demo_flow.py 通过真实接口完成上传、挂载、触发入库与检索验证。
--       可重复执行：按 kb_name + owner_id 判重跳过。
-- 执行：mysql -uroot -p --default-character-set=utf8mb4 < kb-demo.sql
-- ============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @teacher_id = (SELECT `id` FROM `sys_user` WHERE `user_no` = 'T20001' ORDER BY `id` LIMIT 1);
SET @course_id = (
  SELECT MIN(c.`id`)
  FROM `course` c
  JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
  WHERE cc.`course_code` = 'CS101' AND c.`is_deleted` = 0
);

-- 1. 公共库：全体登录用户可见
INSERT INTO `knowledge_base` (`kb_name`, `description`, `owner_id`, `visibility`, `status`)
SELECT '数据结构导学资料', '演示用公共知识库，供课件上传、入库与检索演示', @teacher_id, 2, 1
WHERE @teacher_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM `knowledge_base`
    WHERE `kb_name` = '数据结构导学资料' AND `owner_id` = @teacher_id AND `is_deleted` = 0
  );

-- 2. 课程库：绑定 CS101 开课记录，仅课程成员 / 任课教师可访问
INSERT INTO `knowledge_base` (`kb_name`, `description`, `owner_id`, `visibility`, `course_id`, `status`)
SELECT '数据结构课程资料', '绑定数据结构开课记录的课程知识库', @teacher_id, 3, @course_id, 1
WHERE @teacher_id IS NOT NULL AND @course_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM `knowledge_base`
    WHERE `kb_name` = '数据结构课程资料' AND `owner_id` = @teacher_id AND `is_deleted` = 0
  );

-- 3. 私有库：仅所有者可见
INSERT INTO `knowledge_base` (`kb_name`, `description`, `owner_id`, `visibility`, `status`)
SELECT '教师备课草稿', '演示用私有知识库，仅所有者可见', @teacher_id, 1, 1
WHERE @teacher_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM `knowledge_base`
    WHERE `kb_name` = '教师备课草稿' AND `owner_id` = @teacher_id AND `is_deleted` = 0
  );

SELECT `id`, `kb_name`, `visibility`, `course_id`, `doc_count`, `owner_id`
FROM `knowledge_base`
WHERE `owner_id` = @teacher_id AND `kb_name` IN ('数据结构导学资料', '数据结构课程资料', '教师备课草稿')
ORDER BY `id`;
