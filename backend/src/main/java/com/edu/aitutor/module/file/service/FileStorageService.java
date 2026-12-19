package com.edu.aitutor.module.file.service;

import java.time.Duration;

/**
 * 对象存储抽象：收口预签名与对象校验，业务层不直接依赖具体 SDK。
 * 更换存储后端时只需提供新实现，业务编排不变。
 */
public interface FileStorageService {

    /** 生成预签名 PUT（上传）URL */
    String presignedPutUrl(String bucket, String objectKey, Duration expiry);

    /** 生成预签名 GET（下载）URL */
    String presignedGetUrl(String bucket, String objectKey, Duration expiry);

    /**
     * 生成「浏览器直接下载」用的预签名 GET URL。
     *
     * <p>与 {@link #presignedGetUrl} 的区别：额外带上
     * {@code response-content-disposition=attachment} 与
     * {@code response-content-type=application/octet-stream}，让浏览器把响应当附件下载，
     * 而不是在标签页里当纯文本渲染。</p>
     *
     * <p>背景：MinIO 返回的 Content-Type 不带 charset，浏览器会按系统默认编码（中文
     * Windows 为 GBK）解码 UTF-8 文件，导致中文全文乱码；强制 attachment 后由下载器
     * 落盘，不再经过浏览器解码，问题一并消除。</p>
     *
     * @param downloadName 下载时的文件名（含扩展名，如 {@code 大学英语.md}）
     */
    String presignedDownloadUrl(String bucket, String objectKey, String downloadName, Duration expiry);

    /** 校验对象是否已存在 */
    boolean objectExists(String bucket, String objectKey);
}
