package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 学生所在班级行（教师端学生画像）。
 */
@Data
public class StudentClassRow {

    /** 班级 id */
    private Long classId;

    /** 班级名称 */
    private String className;
}
