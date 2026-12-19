package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 课程展示名行（course.id → course_catalog.course_name）。
 */
@Data
public class CourseNameRow {

    /** 开课记录 id */
    private Long courseId;

    /** 课程名称 */
    private String courseName;
}
