SET NAMES utf8mb4;
USE `ai_tutor`;

INSERT INTO teacher_custom_course (teacher_id, request_id, course_name, subject_type, intro, published_at)
SELECT teacher.id, example.request_id, example.course_name, example.subject_type, example.intro, CURRENT_TIMESTAMP
FROM (
    SELECT u.id
    FROM sys_user u
    JOIN sys_user_role ur ON ur.user_id = u.id
    JOIN sys_role r ON r.id = ur.role_id AND r.role_code = 'teacher' AND r.status = 1 AND r.is_deleted = 0
    WHERE u.status = 1 AND u.is_deleted = 0
    ORDER BY (u.user_no = 'T20001') DESC, u.id
    LIMIT 1
) teacher
CROSS JOIN (
    SELECT '22d77b8e-f7b8-4685-91ca-060e56ded101' AS request_id, 'Python 数据分析入门' AS course_name,
           1 AS subject_type, '从读取 CSV 和清洗数据开始，完成一次数据分析与图表展示。' AS intro
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded102', '大学写作与论证', 2,
           '练习界定问题、选择证据、构造论证，并完成一篇短论文。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded103', '个人理财基础', 3,
           '用预算、现金流和复利练习理解日常财务决策。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded104', '摄影构图与用光', 4,
           '用手机练习取景、构图和自然光，完成一组有主题的照片。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded105', 'SQL 与数据库实践', 1,
           '用校园活动数据练习查询、关联和分组统计，完成一份数据报表。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded106', '网页开发基础', 1,
           '从 HTML、CSS 和 JavaScript 入门，制作一个可交互的个人主页。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded107', '中国近代史导读', 2,
           '结合历史地图和史料节选，梳理关键事件并练习辨析史料观点。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded108', '古典诗词赏析', 2,
           '从意象、节奏和语境入手，比较同一主题下的不同诗词写法。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded109', '项目管理入门', 3,
           '以校园活动为例，练习拆解任务、安排进度和识别项目风险。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded110', '市场调研与问卷设计', 3,
           '将调研目标转成可回答的问题，设计问卷并解读回收结果。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded111', '平面设计与版式', 4,
           '练习文字层级、网格与配色，完成一张主题活动海报。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded112', '短视频剪辑入门', 4,
           '从分镜、素材整理到节奏剪辑，制作一段一分钟的故事短片。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded113', '学习策略与时间管理', 5,
           '用间隔复习和检索练习设计一周学习计划，并根据复盘结果调整。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded114', '微课设计与教学评价', 5,
           '设定可观察的学习目标，设计一节微课和配套的形成性评价。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded115', '急救知识与安全素养', 6,
           '学习识别校园常见紧急情况、正确求助以及寻找正规急救培训。'
    UNION ALL SELECT '22d77b8e-f7b8-4685-91ca-060e56ded116', '沟通表达与团队协作', 6,
           '通过小组情境练习倾听、反馈和分歧处理，完成一次团队复盘。'
) example
WHERE NOT EXISTS (SELECT 1 FROM teacher_custom_course existing WHERE existing.request_id = example.request_id)
ON DUPLICATE KEY UPDATE id = teacher_custom_course.id;
