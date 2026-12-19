package com.edu.aitutor.module.course;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CourseData {
    private CourseData() {}

    public record NewCourse(
            @NotBlank @Pattern(regexp = "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}") String requestId,
            @NotBlank @Size(max = 100) String courseName,
            @NotNull @Min(1) @Max(6) Integer subjectType,
            @Size(max = 100) String college,
            @DecimalMin("0") @Digits(integer = 2, fraction = 1) BigDecimal credit,
            @Size(max = 2000) String intro,
            @Positive Long sourceCatalogId) {}

    public record CustomCourse(String id, String courseCode, String courseName, int subjectType, String college,
                               BigDecimal credit, String intro, String sourceCatalogId, LocalDateTime createTime,
                               LocalDateTime publishedAt) {}

    /** 教师自建课列表项：附带课程号、章节、知识点、班级与学生统计，支撑「我教的课」与知识点维护联动 */
    public record CustomCourseOverview(String id, String courseCode, String courseName, int subjectType,
                                       String college, BigDecimal credit, String intro, String sourceCatalogId,
                                       LocalDateTime createTime, LocalDateTime publishedAt, long chapterCount,
                                       long knowledgePointCount, long classCount, long studentCount) {}

    /** 学生查找教师自建课程的结果项：可按课程名称或课程号搜索到课程及其可申请班级 */
    public record StudentCustomCourse(String courseId, String courseCode, String courseName, String teacherName,
                                      String college, BigDecimal credit, String intro,
                                      List<StudentCustomClass> classes) {}

    /** 学生查找课程时携带的班级状态 */
    public record StudentCustomClass(String id, String classCode, String className, String college, boolean joined,
                                     com.edu.aitutor.module.enrollment.model.EnrollmentData.RequestStatus requestStatus,
                                     boolean openForApplications) {}

    /** 学生查找课程：课程行 */
    public record StudentCustomCourseRow(String courseId, String courseCode, String courseName, String teacherName,
                                         String college, BigDecimal credit, String intro) {}

    /** 学生查找课程：班级行 */
    public record StudentCustomClassRow(String courseId, String id, String classCode, String className, String college,
                                        boolean joined,
                                        com.edu.aitutor.module.enrollment.model.EnrollmentData.RequestStatus requestStatus,
                                        boolean openForApplications) {}

    /** 编辑自建课：课程名称、学科必填，其余字段可空 */
    public record UpdateCourse(
            @NotBlank @Size(max = 100) String courseName,
            @NotNull @Min(1) @Max(6) Integer subjectType,
            @Size(max = 100) String college,
            @DecimalMin("0") @Digits(integer = 2, fraction = 1) BigDecimal credit,
            @Size(max = 2000) String intro) {}

    public record PublishedCourse(String id, String courseCode, String courseName, int subjectType, String college, BigDecimal credit,
                                  String intro, String teacherName, double heat, long selectedCount,
                                  boolean liked, boolean favorite, boolean selected) {
        PublishedCourse withHeat(double value) {
            return new PublishedCourse(id, courseCode, courseName, subjectType, college, credit, intro, teacherName, value,
                    selectedCount, liked, favorite, selected);
        }
    }

    public record CourseIndexDocument(String id, String courseName, int subjectType, String college, String intro,
                                      String teacherName) {}

    public record CourseSearchPage(List<CourseSearchResult> results, int page, int size, long total) {}

    public record CourseCursorPage(List<CourseSearchResult> results, String cursor, long total, boolean hasMore) {}

    public record CourseSearchResult(PublishedCourse course, double score, List<CourseHighlight> highlights) {}

    public record CourseHighlight(String field, List<CourseHighlightSegment> segments) {}

    public record CourseHighlightSegment(String text, boolean matched) {}

    public enum ReactionType { LIKE, FAVORITE, SELECT }

    public record Reaction(@NotNull Boolean active, @Pattern(regexp = com.edu.aitutor.module.track.dto.TrackEventItem.SESSION_UUID)
                           String sessionId) {}

    public record Publication(@NotNull Boolean published) {}
}
