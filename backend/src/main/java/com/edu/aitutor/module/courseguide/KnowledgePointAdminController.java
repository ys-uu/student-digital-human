package com.edu.aitutor.module.courseguide;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 知识点维护接口（14.5 / 14.6）：课程与章节下拉、批量导入、模板下载、知识点列表与标签调整。
 * 教务可维护全部课程，教师仅限自己任课的课程。
 */
@Validated
@RestController
@RequestMapping("/api/v1/admin/knowledge-points")
public class KnowledgePointAdminController {

    private static final String MAINTAINER = "@ss.hasRole('admin') or @ss.hasRole('teacher')";

    @Resource
    private KnowledgePointAdminService service;

    /** 可维护的课程下拉 */
    @GetMapping("/courses")
    @PreAuthorize(MAINTAINER)
    public Result<List<KnowledgePointAdminMapper.CourseOption>> courses(
            @RequestParam(required = false) @Size(max = 100) String keyword) {
        return Result.success(service.listCourses(keyword));
    }

    /** 目标课程的章节下拉，用于确认导入使用的章节号；customCourse=true 表示教师自建课 */
    @GetMapping("/courses/{courseId}/chapters")
    @PreAuthorize(MAINTAINER)
    public Result<List<KnowledgePointAdminMapper.ChapterOption>> chapters(
            @PathVariable @Positive long courseId,
            @RequestParam(defaultValue = "false") boolean customCourse) {
        return Result.success(service.listChapters(courseId, customCourse));
    }

    /** 新增章节：自建课等尚无章节的课程先建章节再导入知识点 */
    @OperationLog(title = "新增章节", businessType = BusinessType.INSERT, saveParam = false, requireBizLog = false)
    @PreAuthorize(MAINTAINER)
    @PostMapping("/courses/{courseId}/chapters")
    public Result<Void> addChapter(@PathVariable @Positive long courseId,
                                   @RequestParam(defaultValue = "false") boolean customCourse,
                                   @Valid @RequestBody ChapterCreateRequest request) {
        service.addChapter(courseId, customCourse, request);
        return Result.success(null);
    }

    /** 知识点批量导入，返回逐行失败原因 */
    @OperationLog(title = "批量导入知识点", businessType = BusinessType.INSERT, saveParam = false, requireBizLog = false)
    @PreAuthorize(MAINTAINER)
    @PostMapping("/courses/{courseId}/import")
    public Result<KnowledgePointImportResult> importKnowledgePoints(
            @PathVariable @Positive long courseId,
            @RequestParam(defaultValue = "false") boolean customCourse,
            @RequestParam("file") MultipartFile file) {
        return Result.success(service.importKnowledgePoints(courseId, customCourse, file));
    }

    /** 下载知识点导入模板：默认 Excel，传 format=docx 下载 Word 模板 */
    @GetMapping("/template")
    @PreAuthorize(MAINTAINER)
    public void template(@RequestParam(defaultValue = "xlsx") @Pattern(regexp = "xlsx|docx") String format,
                         HttpServletResponse response) {
        service.writeTemplate(response, format);
    }

    /** 课程下的知识点列表（14.6 标签维护），可按章节与关键词筛选；customCourse=true 表示教师自建课 */
    @GetMapping
    @PreAuthorize(MAINTAINER)
    public Result<List<KnowledgePointAdminMapper.KnowledgePointRow>> knowledgePoints(
            @RequestParam @Positive long courseId,
            @RequestParam(defaultValue = "false") boolean customCourse,
            @RequestParam(required = false) Long chapterId,
            @RequestParam(required = false) @Size(max = 100) String keyword) {
        return Result.success(service.listKnowledgePoints(courseId, customCourse, chapterId, keyword));
    }

    /** 手动新增知识点：在指定章节下补充单个知识点 */
    @OperationLog(title = "新增知识点", businessType = BusinessType.INSERT, saveParam = false, requireBizLog = false)
    @PreAuthorize(MAINTAINER)
    @PostMapping("/courses/{courseId}/knowledge-points")
    public Result<Void> addKnowledgePoint(@PathVariable @Positive long courseId,
                                          @RequestParam(defaultValue = "false") boolean customCourse,
                                          @Valid @RequestBody KnowledgePointCreateRequest request) {
        service.addKnowledgePoint(courseId, customCourse, request);
        return Result.success(null);
    }

    /** 调整知识点标签与重要度（14.6） */
    @OperationLog(title = "调整知识点标签", businessType = BusinessType.UPDATE, saveParam = false, requireBizLog = false)
    @PreAuthorize(MAINTAINER)
    @PatchMapping("/{kpId}/tags")
    public Result<Void> updateTags(@PathVariable @Positive long kpId,
                                   @RequestBody KnowledgePointTagUpdateRequest request) {
        service.updateTags(kpId, request);
        return Result.success(null);
    }
}
