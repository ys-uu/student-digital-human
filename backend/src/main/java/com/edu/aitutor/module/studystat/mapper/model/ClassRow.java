package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 班级信息行（教师端班级列表）。
 */
@Data
public class ClassRow {

    /** 班级 id */
    private Long classId;

    /** 班级名称 */
    private String className;

    /** 班级编码 */
    private String classCode;

    /** 学院 */
    private String college;

    /** 年级 */
    private String grade;

    /** 教师在该班任课门数（班主任行恒为 0） */
    private Long courseCount;
}
