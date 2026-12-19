package com.edu.aitutor.common;

/**
 * 业务错误码常量，编号对齐接口文档 2.6 节；
 * 1011、1012 为文档外补充的短信验证码与账号禁用场景。
 * 成功沿用项目既有约定 200。
 */
public final class ErrorCode {

    private ErrorCode() {
    }

    public static final int SUCCESS = 200;

    public static final int PARAM_ERROR = 1001;
    public static final int TOKEN_INVALID = 1002;
    public static final int TOKEN_EXPIRED = 1003;
    public static final int NO_PERMISSION = 1004;
    public static final int NOT_FOUND = 1005;
    public static final int TOO_FREQUENT = 1006;
    /** 资源冲突（如知识库内仍有文档时删除），对齐接口文档 2.5 的 409（知识库模块补充） */
    public static final int CONFLICT = 409;

    /** 短信验证码错误或已过期（补充） */
    public static final int SMS_CODE_ERROR = 1011;
    /** 账号已被禁用（补充） */
    public static final int ACCOUNT_DISABLED = 1012;
    /** 触发反爬风控（可疑 UA、蜜罐路径、IP 封禁），HTTP 403（补充） */
    public static final int ACCESS_BLOCKED = 1013;

    /** WebSocket 连接未认证：token 缺失或无效（v1.7 补充，对齐接口文档 18.6） */
    public static final int WS_UNAUTHORIZED = 1014;
    /** 无权与该用户私信：非同一课程的师生关系（v1.7 补充） */
    public static final int PRIVATE_FORBIDDEN = 1015;
    /** 教师之间不允许私信（v1.7 补充） */
    public static final int TEACHER_TO_TEACHER_DENIED = 1016;
    /** 管理员不参与私信，请使用系统通知（v1.7 补充） */
    public static final int ADMIN_CHAT_DENIED = 1017;

    /** 账号尚未激活：需先用学号/工号 + 初始密码完成激活（v2.1 激活制补充） */
    public static final int ACCOUNT_NOT_ACTIVATED = 1018;

    public static final int SYSTEM_ERROR = 9999;
}
