package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;

@Slf4j
@Order(-1)
@RestControllerAdvice(basePackageClasses = StudentHomeworkController.class)
class HomeworkRequestAdvice {
    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public Result<Void> invalidInput(HttpServletRequest request, Exception exception) {
        switch (request.getMethod()) {
            case "POST", "PUT", "PATCH", "DELETE" -> {
                String field = "-";
                String reason = "请求体格式或字段类型错误";
                if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
                    field = mismatch.getName();
                    reason = "参数类型错误";
                } else if (exception instanceof HandlerMethodValidationException validation) {
                    field = validation.getParameterValidationResults().stream().findFirst()
                            .map(result -> result.getMethodParameter().getParameterName()).orElse("-");
                    reason = "参数约束校验失败";
                }
                log.warn("作业参数校验失败 route={} method={} code={} field={} reason={}",
                        request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE),
                        request.getMethod(), ErrorCode.PARAM_ERROR, field, reason);
            }
            default -> { }
        }
        return Result.error(ErrorCode.PARAM_ERROR, "请检查作业请求的参数格式和取值");
    }
}
