package com.edu.aitutor.module.track.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 前端批量上报埋点事件的请求体。
 * 单次最多 100 条，超限直接拒绝（防止前端缓冲队列膨胀把服务打挂）。
 */
@Data
public class TrackBatchRequest {

    @NotEmpty(message = "事件列表不能为空")
    @Size(max = 100, message = "单次最多上报 100 条事件")
    private List<@NotNull @Valid TrackEventItem> events;
}
