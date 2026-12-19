SET NAMES utf8mb4;
USE ai_tutor;

-- 给演示库中的正式课程补充完整的初始题，按课程名称归类。
INSERT INTO question (course_id, question_type, difficulty, content, options, answer, analysis, source_type, source_desc)
SELECT offerings.course_id, 1, 2, sample.content, sample.options, sample.answer, sample.analysis, 2, sample.source_desc
FROM (
    SELECT 'CS101' AS course_code, 'SHARED-DEMO-CS101' AS source_desc,
           '队列中依次加入 A、B、C，最先移出的是哪个元素？' AS content,
           JSON_OBJECT('A', 'A', 'B', 'B', 'C', 'C', 'D', '取决于队列长度') AS options,
           'A' AS answer, '队列遵循先进先出规则。' AS analysis
    UNION ALL
    SELECT 'EN201', 'SHARED-DEMO-EN201', '请选择合适的介词：The meeting starts ___ 9 a.m.',
           JSON_OBJECT('A', 'in', 'B', 'on', 'C', 'at', 'D', 'for'), 'C',
           '具体钟点前使用介词 at。'
    UNION ALL
    SELECT 'MA301', 'SHARED-DEMO-MA301', '函数 f(x) = x³ + 2x 在 x = 1 处的导数是多少？',
           JSON_OBJECT('A', '2', 'B', '3', 'C', '5', 'D', '6'), 'C',
           'f′(x) = 3x² + 2，代入 x = 1 得 5。'
) sample
JOIN (
    SELECT cc.course_code, MIN(c.id) AS course_id
    FROM course c JOIN course_catalog cc ON cc.id = c.catalog_id
    WHERE c.status = 1 AND c.is_deleted = 0
    GROUP BY cc.course_code
) offerings ON offerings.course_code = sample.course_code
WHERE NOT EXISTS (
    SELECT 1 FROM question existing
    WHERE existing.course_id = offerings.course_id AND existing.source_desc = sample.source_desc
);
