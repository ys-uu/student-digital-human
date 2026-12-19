package com.edu.aitutor.module.studyplan.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 创建 / 发布学习计划请求（接口文档 9.2）。
 */
@Data
public class StudyPlanCreateRequest {

    /** 关联正式开课记录 course.id，可空；与 customCourseId 二选一 */
    private Long courseId;

    /** 关联教师自建课 teacher_custom_course.id，可空 */
    private Long customCourseId;

    /** 类型：1 预习，2 复习，3 备考 */
    @NotNull(message = "planType 不能为空")
    @Min(value = 1, message = "planType 取值 1～3")
    @Max(value = 3, message = "planType 取值 1～3")
    private Integer planType;

    @NotBlank(message = "计划标题不能为空")
    @Size(max = 100, message = "计划标题不能超过100字")
    private String title;

    @NotNull(message = "开始日期不能为空")
    private LocalDate startDate;

    /** 结束日期，可空；传了则不能早于开始日期 */
    private LocalDate endDate;

    /** 勾选的知识点清单（可空）：每个知识点生成 6 个记忆曲线阶段，不选则不生成提醒 */
    @Size(max = 50, message = "单次最多发布 50 个知识点")
    private List<@Valid KpTaskItem> kpTasks;
}
