package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.Result;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Order(-1)
@RestControllerAdvice(basePackageClasses = StudentHomeworkController.class)
class HomeworkRequestAdvice {
    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public Result<Void> invalidInput() {
        return Result.error(ErrorCode.PARAM_ERROR, "请检查作业请求的参数格式和取值");
    }
}
