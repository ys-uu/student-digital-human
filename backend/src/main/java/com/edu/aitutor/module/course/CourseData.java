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

    public record CustomCourse(String id, String courseName, int subjectType, String college, BigDecimal credit,
                               String intro, String sourceCatalogId, LocalDateTime createTime, LocalDateTime publishedAt) {}

    /** 编辑自建课：课程名称、学科必填，其余字段可空 */
    public record UpdateCourse(
            @NotBlank @Size(max = 100) String courseName,
            @NotNull @Min(1) @Max(6) Integer subjectType,
            @Size(max = 100) String college,
            @DecimalMin("0") @Digits(integer = 2, fraction = 1) BigDecimal credit,
            @Size(max = 2000) String intro) {}

    public record PublishedCourse(String id, String courseName, int subjectType, String college, BigDecimal credit,
                                  String intro, String teacherName, double heat, long selectedCount,
                                  boolean liked, boolean favorite, boolean selected) {
        PublishedCourse withHeat(double value) {
            return new PublishedCourse(id, courseName, subjectType, college, credit, intro, teacherName, value,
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
