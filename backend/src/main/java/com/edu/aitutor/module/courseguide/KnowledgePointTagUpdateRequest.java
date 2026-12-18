package com.edu.aitutor.module.courseguide;

/**
 * 知识点标签调整请求（14.6）。
 *
 * <p>字段均可为空，为空表示该标签保持原值；重要度取值范围 1～5。</p>
 */
public record KnowledgePointTagUpdateRequest(
        Boolean isKey,
        Boolean isHard,
        Boolean isExamPoint,
        Boolean isErrorProne,
        Integer importance) {
}
