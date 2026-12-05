package com.edu.aitutor.common;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.sql.SQLIntegrityConstraintViolationException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void foreignKeyViolationIsTreatedAsParamError() {
        SQLIntegrityConstraintViolationException cause = new SQLIntegrityConstraintViolationException(
                "Cannot add or update a child row: a foreign key constraint fails " +
                        "(`ai_tutor`.`study_plan`, CONSTRAINT `fk_study_plan_user_id` ...)");

        Result<Void> result = handler.handleDataIntegrity(new DataIntegrityViolationException("fk", cause));

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
        assertThat(result.getMsg()).contains("关联的记录不存在");
    }

    @Test
    void duplicateKeyIsTreatedAsParamError() {
        SQLIntegrityConstraintViolationException cause = new SQLIntegrityConstraintViolationException(
                "Duplicate entry 'S001' for key 'sys_user.uk_user_no'");

        Result<Void> result = handler.handleDataIntegrity(new DataIntegrityViolationException("dup", cause));

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
        assertThat(result.getMsg()).contains("请勿重复提交");
    }

    @Test
    void missingParameterIsTreatedAsParamError() {
        Result<Void> result = handler.handleBadRequest(
                new MissingServletRequestParameterException("userId", "Long"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
    }

    @Test
    void unexpectedExceptionStaysSystemError() {
        Result<Void> result = handler.handleException(new IllegalStateException("boom"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(result.getMsg()).contains("系统繁忙");
    }
}
