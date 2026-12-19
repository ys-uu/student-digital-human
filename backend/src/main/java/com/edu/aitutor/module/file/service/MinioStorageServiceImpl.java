package com.edu.aitutor.module.file.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import io.minio.errors.ErrorResponseException;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.StatObjectArgs;
import io.minio.http.Method;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * 基于 MinIO SDK 的存储服务实现：预签名 URL 签发与对象存在性校验。
 */
@Slf4j
@Service
public class MinioStorageServiceImpl implements FileStorageService {

    @Resource
    private MinioClient minioClient;

    @Override
    public String presignedPutUrl(String bucket, String objectKey, Duration expiry) {
        return presigned(Method.PUT, bucket, objectKey, expiry);
    }

    @Override
    public String presignedGetUrl(String bucket, String objectKey, Duration expiry) {
        return presigned(Method.GET, bucket, objectKey, expiry, null, null);
    }

    @Override
    public String presignedDownloadUrl(String bucket, String objectKey, String downloadName, Duration expiry) {
        // 附件下载：让浏览器走下载器而不是在标签页渲染纯文本，
        // 从根上绕开「Content-Type 无 charset → 中文按 GBK 解码成乱码」的问题。
        // 文件名做 RFC 5987 编码，保证中文名在响应头里不报错。
        String disposition = "attachment; filename*=UTF-8''" + encodeRfc5987(downloadName);
        return presigned(Method.GET, bucket, objectKey, expiry,
                "application/octet-stream", disposition);
    }

    /** RFC 5987 的 UTF-8 百分号编码（只保留 unreserved 字符） */
    private String encodeRfc5987(String value) {
        if (value == null || value.isBlank()) return "download";
        StringBuilder sb = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xFF;
            boolean unreserved = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.' || c == '~';
            if (unreserved) {
                sb.append((char) c);
            } else {
                sb.append('%').append(String.format("%02X", c));
            }
        }
        return sb.toString();
    }

    @Override
    public boolean objectExists(String bucket, String objectKey) {
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
            return true;
        } catch (ErrorResponseException e) {
            if (e.errorResponse() != null && "NoSuchKey".equals(e.errorResponse().code())) {
                return false;
            }
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "对象存储访问失败");
        } catch (Exception e) {
            log.error("校验 MinIO 对象失败 bucket={} key={}", bucket, objectKey, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "对象存储访问失败");
        }
    }

    private String presigned(Method method, String bucket, String objectKey, Duration expiry) {
        return presigned(method, bucket, objectKey, expiry, null, null);
    }

    private String presigned(Method method, String bucket, String objectKey, Duration expiry,
                             String responseContentType, String responseDisposition) {
        try {
            GetPresignedObjectUrlArgs.Builder builder = GetPresignedObjectUrlArgs.builder()
                    .method(method)
                    .bucket(bucket)
                    .object(objectKey)
                    .expiry((int) expiry.getSeconds());
            // 下载场景：把响应头写进签名后的 URL，MinIO 会按这些参数回写响应头
            if (responseContentType != null) {
                builder.extraQueryParams(Map.of("response-content-type", responseContentType));
            }
            if (responseDisposition != null) {
                builder.extraQueryParams(Map.of("response-content-disposition", responseDisposition));
            }
            return minioClient.getPresignedObjectUrl(builder.build());
        } catch (Exception e) {
            log.error("生成预签名 URL 失败 method={} bucket={} key={}", method, bucket, objectKey, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成预签名 URL 失败");
        }
    }
}
