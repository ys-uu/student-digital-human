package com.edu.aitutor.module.chat.mapper;

import com.edu.aitutor.module.chat.entity.AiUsageLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

/**
 * AI 调用用量日志 Mapper（ai_usage_log 表）。
 */
@Mapper
public interface AiUsageLogMapper {

    @Insert("insert into ai_usage_log (user_id, session_id, kb_id, model_name, scene_type, "
            + "prompt_tokens, completion_tokens, total_tokens, duration_ms, status, fail_reason) "
            + "values (#{userId}, #{sessionId}, #{kbId}, #{modelName}, #{sceneType}, "
            + "#{promptTokens}, #{completionTokens}, #{totalTokens}, #{durationMs}, #{status}, #{failReason})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AiUsageLog log);
}