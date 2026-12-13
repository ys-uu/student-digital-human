package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 知识点基本信息行（重算掌握度时的课程与阈值映射）。
 */
@Data
public class KpInfoRow {

    /** 知识点 id */
    private Long kpId;

    /** 知识点名称 */
    private String kpName;

    /** 课程 course.id */
    private Long courseId;

    /** 达标阈值（薄弱判定用，默认 60） */
    private Integer masteryThreshold;
}
