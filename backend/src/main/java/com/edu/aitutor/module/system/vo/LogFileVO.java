package com.edu.aitutor.module.system.vo;

import java.time.LocalDateTime;

/**
 * 运行日志文件项。
 *
 * @param name         文件名，可直接回传给 /logs/errors 的 file 参数
 * @param size         字节数
 * @param lastModified 最后写入时间
 * @param current      true 表示正在写入的主文件（aitutor.log / aitutor-error.log）
 * @param date         滚动文件所属日期（yyyy-MM-dd）；主文件为 null
 */
public record LogFileVO(
        String name,
        long size,
        LocalDateTime lastModified,
        boolean current,
        String date) {
}
