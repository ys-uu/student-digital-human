package com.edu.aitutor.module.studyplan.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 发布任务时勾选的一个知识点。
 *
 * <p>remindAt 作为记忆曲线第一阶段的基准时间；不传则默认取开始日期当天 20:00。
 * 后续第 1/2/4/7/15 天由服务端按艾宾浩斯曲线自动推算。</p>
 */
@Data
public class KpTaskItem {

    /** 待复习知识点 knowledge_point.id */
    @NotNull(message = "kpId 不能为空")
    private Long kpId;

    /** 首次提醒时间（记忆曲线第 1 阶段），可空 */
    private LocalDateTime remindAt;

    /** 提醒内容，可空，默认「考点抽背」 */
    @Size(max = 200, message = "提醒内容不能超过200字")
    private String remindContent;
}
