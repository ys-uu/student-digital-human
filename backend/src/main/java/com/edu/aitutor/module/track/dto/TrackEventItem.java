package com.edu.aitutor.module.track.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 单条埋点事件（前端上报项）。
 * 注意：userId 不在此结构里——由后端从 JWT 注入，前端传了也忽略，防止伪造他人数据。
 */
@Data
public class TrackEventItem {

    /** 事件类型：click / like / favorite / share / stay */
    @NotBlank(message = "eventType 不能为空")
    @Size(max = 20)
    private String eventType;

    /** 目标对象类型：course / homework / question */
    @Size(max = 30)
    private String targetType;

    /** 目标对象ID */
    private Long targetId;

    /** 页面路径 */
    @Size(max = 200)
    private String pagePath;

    /** 停留时长(ms)，仅 stay 事件 */
    private Integer stayMs;

    /** 客户端时间戳(ms) */
    private Long clientTs;

    public static final String SESSION_UUID = "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}";

    @Pattern(regexp = SESSION_UUID)
    private String sessionId;
}
