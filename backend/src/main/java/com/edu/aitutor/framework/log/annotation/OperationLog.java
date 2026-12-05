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
}
