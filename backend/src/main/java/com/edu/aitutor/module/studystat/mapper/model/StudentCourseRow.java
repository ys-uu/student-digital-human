package com.edu.aitutor.module.studystat.mapper.model;

/**
 * 学生所属课程（学情页「按课程切换」下拉数据源）。
 * 课程键统一为开课记录 course.id，展示名由前端按课程名 + 班级 + 学期拼。
 */
public record StudentCourseRow(
        Long courseId,
        String courseName,
        String className,
        String academicTerm) {
}
