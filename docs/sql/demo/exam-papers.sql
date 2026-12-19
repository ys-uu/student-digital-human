SET NAMES utf8mb4;
USE ai_tutor;

-- 在团队演示库及其副本运行。CS101 / SE2401 是现有演示班，S2024001 可以浏览。
START TRANSACTION;

SET @exam_course = (
    SELECT c.id
    FROM course c
    JOIN course_catalog cc ON cc.id = c.catalog_id AND cc.course_code = 'CS101'
    JOIN class_info ci ON ci.id = c.class_id AND ci.class_code = 'SE2401'
    WHERE c.status = 1 AND c.is_deleted = 0
    ORDER BY c.id LIMIT 1
);

INSERT INTO chapter (course_id, chapter_no, chapter_name)
SELECT @exam_course, 'C-EXAM-DEMO', '线性数据结构'
WHERE @exam_course IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM chapter WHERE course_id = @exam_course AND chapter_no = 'C-EXAM-DEMO'
);

SET @exam_chapter = (
    SELECT id FROM chapter WHERE course_id = @exam_course AND chapter_no = 'C-EXAM-DEMO' AND is_deleted = 0
);

INSERT INTO knowledge_point (course_id, chapter_id, kp_code, kp_name, is_exam_point)
SELECT @exam_course, @exam_chapter, 'C-EXAM-DEMO', '栈与队列的访问次序', 1
WHERE @exam_chapter IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM knowledge_point WHERE chapter_id = @exam_chapter AND kp_code = 'C-EXAM-DEMO'
);

SET @exam_kp = (
    SELECT id FROM knowledge_point
    WHERE chapter_id = @exam_chapter AND kp_code = 'C-EXAM-DEMO' AND is_deleted = 0
    ORDER BY id LIMIT 1
);

INSERT INTO question (course_id, kp_id, question_type, content, options, answer, analysis, source_desc)
SELECT @exam_course, @exam_kp, 1, '队列依次插入 A、B、C，第一次出队的是哪个元素？',
       JSON_OBJECT('A', 'A', 'B', 'B', 'C', 'C'), 'A',
       '队列遵循先进先出。A 最早入队，所以最先出队。', 'C-EXAM-DEMO-QUEUE'
WHERE @exam_kp IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM question WHERE course_id = @exam_course AND source_desc = 'C-EXAM-DEMO-QUEUE'
);

INSERT INTO question (course_id, kp_id, question_type, content, options, answer, analysis, source_desc)
SELECT @exam_course, @exam_kp, 1, '栈依次压入 A、B、C，第一次弹出的是哪个元素？',
       JSON_OBJECT('A', 'A', 'B', 'B', 'C', 'C'), 'C',
       '栈遵循后进先出。最后压入的 C 位于栈顶，所以最先弹出。', 'C-EXAM-DEMO-STACK'
WHERE @exam_kp IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM question WHERE course_id = @exam_course AND source_desc = 'C-EXAM-DEMO-STACK'
);

SET @queue_question = (
    SELECT id FROM question
    WHERE course_id = @exam_course AND source_desc = 'C-EXAM-DEMO-QUEUE' AND status = 1 AND is_deleted = 0
    ORDER BY id LIMIT 1
);
SET @stack_question = (
    SELECT id FROM question
    WHERE course_id = @exam_course AND source_desc = 'C-EXAM-DEMO-STACK' AND status = 1 AND is_deleted = 0
    ORDER BY id LIMIT 1
);

-- 有意把后插入的栈题放在前面，用于核对详情沿用原卷顺序。
INSERT INTO exam_paper (course_id, paper_name, paper_type, year, source_desc, total_score,
                        duration_minutes, question_ids, status)
SELECT @exam_course, '数据结构模拟卷（成员 C 验收）', 2, 2025, '项目演示试卷', 20,
       15, JSON_ARRAY(@stack_question, @queue_question), 1
WHERE @stack_question IS NOT NULL AND @queue_question IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM exam_paper
    WHERE course_id = @exam_course AND paper_name = '数据结构模拟卷（成员 C 验收）'
);

COMMIT;

SELECT id, course_id, paper_name, question_ids
FROM exam_paper
WHERE course_id = @exam_course AND paper_name = '数据结构模拟卷（成员 C 验收）';
