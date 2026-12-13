package com.edu.aitutor.module.courseguide;

import java.math.BigDecimal;
import java.util.List;

/**
 * 课程导学视图数据（接口文档 4.1 / 4.2 / 4.4 / 4.5 / 4.6）。
 * courseId 统一指向开课记录 course.id；课程主档用 catalogId。
 */
public final class CourseGuideData {
    private CourseGuideData() {
    }

    /** 学生可浏览的开课记录（4.1 列表项） */
    public record CourseListItem(
            Long courseId,
            Long catalogId,
            String courseCode,
            String courseName,
            String college,
            BigDecimal credit,
            Integer courseCategory,
            Integer subjectType,
            String coverUrl,
            String intro,
            String academicTerm,
            Long classId,
            String className,
            Long teacherId,
            String teacherName,
            Integer status) {
    }

    /** 课程详情 + 导学总览统计（4.2） */
    public record CourseDetail(
            Long courseId,
            Long catalogId,
            String courseCode,
            String courseName,
            String college,
            BigDecimal credit,
            Integer courseCategory,
            Integer subjectType,
            String coverUrl,
            String intro,
            String academicTerm,
            Long classId,
            String className,
            Long teacherId,
            String teacherName,
            Integer status,
            Long chapterCount,
            Long knowledgePointCount,
            Long keyPointCount,
            Long examPointCount) {
    }

    /** 章节扁平行（Mapper 直出，不含 children） */
    public record ChapterRow(
            Long id,
            Long courseId,
            String chapterNo,
            String chapterName,
            Long parentId,
            Integer sortOrder,
            Integer suggestMinutes) {
    }

    /** 章节树节点（Service 组装后输出，4.4） */
    public record ChapterNode(
            Long id,
            Long courseId,
            String chapterNo,
            String chapterName,
            Long parentId,
            Integer sortOrder,
            Integer suggestMinutes,
            List<ChapterNode> children) {
    }

    /** 知识点（4.5），标签位供前端渲染重点/难点/考点/易错 */
    public record KnowledgePointItem(
            Long id,
            Long courseId,
            Long chapterId,
            String kpCode,
            String kpName,
            Boolean isKey,
            Boolean isHard,
            Boolean isExamPoint,
            Boolean isErrorProne,
            Integer importance,
            Integer masteryThreshold,
            Integer sortOrder) {
    }

    /** 班级归属（4.6）：当前学生是否属于该课的开课班级 */
    public record CourseMembership(
            Long courseId,
            Long classId,
            String className,
            Boolean joined) {
    }
}
