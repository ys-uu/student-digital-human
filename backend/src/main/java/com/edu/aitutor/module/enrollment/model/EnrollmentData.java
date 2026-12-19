package com.edu.aitutor.module.enrollment.model;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class EnrollmentData {
    private EnrollmentData() {}

    public enum RequestStatus { PENDING, APPROVED, REJECTED }
    public enum Decision { APPROVED, REJECTED }

    public record NewClass(
            @NotBlank @Size(max = 32) String classCode,
            @NotBlank @Size(max = 50) String className,
            @Positive Long ownerTeacherId,
            @NotBlank @Size(max = 100) String college
    ) {}

    public record NewCourseCatalog(
            @NotNull @Size(max = 100) List<@NotNull @Positive Long> teacherIds,
            @NotBlank @Size(max = 100) String courseName,
            @NotBlank @Size(max = 100) String college,
            @NotNull @PositiveOrZero @Digits(integer = 2, fraction = 1) BigDecimal credit,
            @Min(1) @Max(3) Integer courseCategory,
            @Min(1) @Max(6) Integer subjectType,
            @Size(max = 255) String coverUrl,
            @Size(max = 16000) String intro
    ) {}

    public record TeachingStaff(@NotNull @Size(max = 100) List<@NotNull @Positive Long> teacherIds) {}
    public record CatalogTeacher(String catalogId, String id, String userNo, String realName) {}
    public record TeachingCourse(String id, String courseCode, String courseName, String college, BigDecimal credit,
                                 String academicTerm, String className, long studentCount) {}

    public record NewCourseOffering(
            @NotNull @Positive Long catalogId,
            @NotNull @Positive Long classId,
            @NotNull @Positive Long teacherId,
            @Size(max = 32) String academicTerm
    ) {}

    public record CourseAssignment(@NotNull @Positive Long classId, @NotNull @Positive Long teacherId) {}
    public record AssignStudents(@NotEmpty @Size(max = 100) List<@NotNull @Positive Long> studentIds) {}
    public record Review(@NotNull Decision decision) {}

    @Getter
    @Setter
    public static class GeneratedId {
        private Long id;
    }

    public record Account(String id, String userNo, String realName) {}
    public record ClassInfo(String id, String classCode, String className, int status, String ownerTeacherName, String college) {}
    public record TeacherClassView(String id, String classCode, String className, int studentCount) {}
    /** 教师为自建课创建教学班：名称必填，学院缺省取课程所属学院 */
    public record NewCustomClass(@NotBlank @Size(max = 50) String className,
                                 @Size(max = 100) String college) {}
    /** 自建课下的教学班：班级号用于学生凭号申请加入 */
    public record CustomClassView(String id, String classCode, String className, long studentCount, long pendingCount) {}
    /** 学生凭班级号申请入班 */
    public record JoinByCode(@NotBlank @Size(max = 32) String classCode) {}
    public record CourseCatalogView(String id, String courseCode, String courseName, String college, BigDecimal credit,
                                    int courseCategory, Integer subjectType, String coverUrl, String intro, int status) {}
    public record Course(long catalogId, Long classId, Long teacherId, int status) {}
    public record CourseView(String id, String catalogId, String courseCode, String courseName, String academicTerm,
                             String classId, String className,
                             String teacherId, String teacherName, int status, String college) {}
    public record ClassState(String id, String classCode, String className, boolean joined, RequestStatus requestStatus,
                             boolean openForApplications, String college) {}
    public record ClassCourse(String classId, Long courseId, String courseName, String teacherName, String college, BigDecimal credit, String academicTerm) {}
    public record StudentClass(String id, String classCode, String className, boolean joined, RequestStatus requestStatus,
                               boolean openForApplications, String college, List<ClassCourse> courses) {}
    public record Application(long id, long classId, long studentId, RequestStatus status) {}
    public record PendingApplication(String id, String className, String studentNo, String studentName, LocalDateTime requestedAt) {}
    public record PendingSummary(long count, String latestId) {}
    public record JoinRequested(long requestId, List<Long> reviewers) {}
}
