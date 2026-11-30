package com.edu.aitutor.module.portrait.dto;

import lombok.Data;

/**
 * track_event 按用户聚合的原始统计行，由 TrackEventMapper.statPortraitByRange 返回。
 * 画像服务在内存中把它换算成标签（活跃档位/偏好类型/平均停留）。
 */
@Data
public class UserPortraitStatRow {

    private Long userId;

    private Long clickCnt;

    private Long likeCnt;

    private Long favoriteCnt;

    private Long shareCnt;

    private Long stayCnt;

    private Long staySum;
}
