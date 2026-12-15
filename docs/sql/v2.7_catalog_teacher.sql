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
