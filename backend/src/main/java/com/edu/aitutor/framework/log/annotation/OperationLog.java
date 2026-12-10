package com.edu.aitutor.framework.log.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解：标注在 Controller 方法上，由切面自动采集并异步落库。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {

    /** 操作标题，如「新增用户」 */
    String title();

    /** 业务类型，默认其他 */
    BusinessType businessType() default BusinessType.OTHER;


    /** 是否记录请求参数；登录、改密等含敏感信息的接口设为 false */
    boolean saveParam() default true;

    /**
     * 是否强制要求该方法成功路径至少输出一条业务日志（{@code com.edu.aitutor.module.*} 下 INFO 及以上）。
     *
     * <p>默认 true：接口被调用但一条业务日志都没有时，请求直接失败并提示补日志。
     * 存量接口尚未补日志的，先显式标 false 作为欠账标记，补完删掉即可；新接口不要动这个默认值。</p>
     */
    boolean requireBizLog() default true;
}
