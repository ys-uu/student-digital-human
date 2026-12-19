package com.edu.aitutor.module.chat.dto;

import lombok.Data;

/**
 * 6.8 对话中切换课程知识库请求。
 *
 * <p>只收 courseId，<b>故意不收 kbId</b>：知识库由后端按课程反查
 * （{@code CourseKnowledgeBaseMapper.findKbIdByCourse}），
 * 否则前端可以任意提交一个 kbId，越权挂到别人的私有知识库上。</p>
 */
@Data
public class SwitchCourseKbRequest {

    /**
     * 目标课程 ID。
     *
     * <p>为 {@code null} 或省略表示「取消挂载」：会话回到通用问答，
     * 不再检索任何知识库。</p>
     */
    private Long courseId;
}