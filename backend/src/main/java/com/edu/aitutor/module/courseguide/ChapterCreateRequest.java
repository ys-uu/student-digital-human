package com.edu.aitutor.module.courseguide;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 新增章节请求：为尚无章节的课程（如教师自建课）补建章节后再导入知识点。
 */
public record ChapterCreateRequest(
        @NotBlank @Size(max = 20) String chapterNo,
        @NotBlank @Size(max = 100) String chapterName) {
}
