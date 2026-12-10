package com.edu.aitutor.common;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.edu.aitutor.framework.log.OperationContext;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.MyBatisSystemException;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 全局异常处理器的分类行为：业务错误不报 9999、连接错误不报 1001，
 * 并且日志级别与堆栈取舍符合《异常处理与日志分级工作卡片》2.1 节。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private ListAppender<ILoggingEvent> appender;
    private Logger handlerLogger;

    @BeforeEach
    void attachAppender() {
        handlerLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        appender = new ListAppender<>();
        appender.start();
        handlerLogger.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        handlerLogger.detachAppender(appender);
    }

    private List<ILoggingEvent> events() {
        return appender.list;
    }

    private MockHttpServletRequest writeRequest(String title) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/role");
        OperationContext.putTitle(request, title);
        return request;
    }

    /* ---------- 业务可预期错误：WARN，不带堆栈，1001 ---------- */

    @Test
    void foreignKeyViolationIsTreatedAsParamError() {
        SQLIntegrityConstraintViolationException cause = new SQLIntegrityConstraintViolationException(
                "Cannot add or update a child row: a foreign key constraint fails " +
                        "(`ai_tutor`.`study_plan`, CONSTRAINT `fk_study_plan_user_id` ...)");

        Result<Void> result = handler.handleDataIntegrity(
                new DataIntegrityViolationException("fk", cause), writeRequest(null));

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
        assertThat(result.getMsg()).contains("关联的记录不存在");
        assertThat(events()).hasSize(1);
        assertThat(events().get(0).getLevel()).isEqualTo(Level.WARN);
        assertThat(events().get(0).getThrowableProxy()).isNull();
    }

    @Test
    void duplicateKeyIsTreatedAsParamError() {
        SQLIntegrityConstraintViolationException cause = new SQLIntegrityConstraintViolationException(
                "Duplicate entry 'S001' for key 'sys_user.uk_user_no'");

        Result<Void> result = handler.handleDataIntegrity(
                new DataIntegrityViolationException("dup", cause), writeRequest(null));

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
        assertThat(result.getMsg()).contains("请勿重复提交");
    }

    @Test
    void notNullAndTooLongGiveSpecificHints() {
        SQLIntegrityConstraintViolationException notNull = new SQLIntegrityConstraintViolationException(
                "Column 'class_id' cannot be null");
        SQLIntegrityConstraintViolationException tooLong = new SQLIntegrityConstraintViolationException(
                "Data too long for column 'remark' at row 1");

        assertThat(handler.handleDataIntegrity(new DataIntegrityViolationException("nn", notNull), writeRequest(null))
                .getMsg()).contains("不能为空");
        assertThat(handler.handleDataIntegrity(new DataIntegrityViolationException("tl", tooLong), writeRequest(null))
                .getMsg()).contains("超长");
    }

    @Test
    void businessExceptionLogsWarnWithOperationTitleAndNoStack() {
        MockHttpServletRequest request = writeRequest("新增角色");

        Result<Void> result = handler.handleBusiness(
                new BusinessException(ErrorCode.PARAM_ERROR, "角色编码已存在"), request);

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
        assertThat(result.getMsg()).isEqualTo("角色编码已存在");
        assertThat(events()).hasSize(1);
        ILoggingEvent event = events().get(0);
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        // 业务异常是预期结果，不能带堆栈（否则 ERROR 日志被淹没）
        assertThat(event.getThrowableProxy()).isNull();
        assertThat(event.getFormattedMessage()).contains("新增角色", "/api/v1/role", "1001");
    }

    /* ---------- 环境/代码故障：ERROR，带堆栈，9999 ---------- */

    @Test
    void stoppedDatabaseIsSystemErrorNotParamError() {
        SQLException refused = new SQLException("Communications link failure", "08S01");
        CannotGetJdbcConnectionException e = new CannotGetJdbcConnectionException("连接失败", refused);

        Result<Void> result = handler.handleDatabaseFailure(e, writeRequest("查询课程"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(result.getMsg()).contains("系统繁忙");
        assertThat(events()).hasSize(1);
        ILoggingEvent event = events().get(0);
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getThrowableProxy()).isNotNull();
        assertThat(event.getFormattedMessage()).contains("08S01", "查询课程");
    }

    @Test
    void missingTableIsSystemErrorWithStack() {
        BadSqlGrammarException e = new BadSqlGrammarException(
                "select", "select * from no_such_table",
                new SQLException("Table 'ai_tutor.no_such_table' doesn't exist", "42S02"));

        Result<Void> result = handler.handleDatabaseFailure(e, new MockHttpServletRequest("GET", "/api/v1/course"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(events().get(0).getLevel()).isEqualTo(Level.ERROR);
        assertThat(events().get(0).getThrowableProxy()).isNotNull();
    }

    @Test
    void deadlockIsReportedAsSystemError() {
        Result<Void> result = handler.handleDatabaseFailure(
                new CannotAcquireLockException("Deadlock found when trying to get lock"),
                writeRequest("保存作业"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(events().get(0).getLevel()).isEqualTo(Level.ERROR);
    }

    /**
     * 线上实测到的真实形态：MyBatis 取不到连接时抛 {@code MyBatisSystemException}，
     * 真正的 {@code CannotGetJdbcConnectionException} 在 cause 里。
     * 兜底分支必须靠 cause 链把它识别成「数据库故障」，不能记成普通系统异常。
     */
    @Test
    void myBatisWrappedConnectionFailureIsClassifiedAsDatabaseFailure() {
        CannotGetJdbcConnectionException inner = new CannotGetJdbcConnectionException(
                "Failed to obtain JDBC Connection", new SQLException("Communications link failure", "08S01"));
        MyBatisSystemException e = new MyBatisSystemException(inner);

        Result<Void> result = handler.handleException(e, new MockHttpServletRequest("POST", "/api/v1/auth/login"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(events()).hasSize(1);
        ILoggingEvent event = events().get(0);
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getThrowableProxy()).isNotNull();
        assertThat(event.getFormattedMessage()).contains("数据库连接/配置异常", "08S01");
    }

    @Test
    void myBatisWrappedBadSqlIsClassifiedAsDatabaseFailure() {
        BadSqlGrammarException inner = new BadSqlGrammarException(
                "select", "select * from no_such_table",
                new SQLException("Table 'ai_tutor.no_such_table' doesn't exist", "42S02"));
        MyBatisSystemException e = new MyBatisSystemException(inner);

        Result<Void> result = handler.handleException(e, new MockHttpServletRequest("GET", "/api/v1/course"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(events().get(0).getFormattedMessage()).contains("数据库连接/配置异常");
    }

    /** 没有数据库根因的 MyBatis 异常仍然记为「系统异常」，不要误归类 */
    @Test
    void myBatisWrappedUnknownErrorStaysSystemError() {
        MyBatisSystemException e = new MyBatisSystemException(new IllegalStateException("反射失败"));

        handler.handleException(e, new MockHttpServletRequest("GET", "/api/v1/course"));

        assertThat(events().get(0).getFormattedMessage()).contains("系统异常");
    }

    /**
     * 关键回归：DataIntegrityViolationException 的根因若是 08xxx（连接断了），
     * 不能再当成「数据重复」返回 1001，否则用户看到「数据已存在」，运维完全找不到方向。
     */
    @Test
    void dataIntegrityWrapperWithConnectionCauseIsSystemError() {
        SQLException refused = new SQLException("Could not create connection", "08001");
        DataIntegrityViolationException e = new DataIntegrityViolationException("wrapped", refused);

        Result<Void> result = handler.handleDataIntegrity(e, writeRequest("新增角色"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(events().get(0).getLevel()).isEqualTo(Level.ERROR);
        assertThat(events().get(0).getThrowableProxy()).isNotNull();
    }

    @Test
    void unexpectedExceptionStaysSystemErrorWithStack() {        Result<Void> result = handler.handleException(
                new IllegalStateException("boom"), new MockHttpServletRequest("GET", "/api/v1/x"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.SYSTEM_ERROR);
        assertThat(result.getMsg()).contains("系统繁忙");
        assertThat(events().get(0).getLevel()).isEqualTo(Level.ERROR);
        assertThat(events().get(0).getThrowableProxy()).isNotNull();
    }

    /* ---------- 参数校验：写操作留痕，读操作不刷屏 ---------- */

    @Test
    void missingParameterIsTreatedAsParamError() {
        Result<Void> result = handler.handleBadRequest(
                new MissingServletRequestParameterException("userId", "Long"),
                new MockHttpServletRequest("GET", "/api/v1/user"));

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
        // GET 查询参数错误只到 DEBUG，避免刷屏
        assertThat(events()).noneMatch(event -> event.getLevel() == Level.WARN);
    }

    @Test
    void writeOperationParamErrorIsLoggedAsWarn() {
        MockHttpServletRequest request = writeRequest("新增角色");
        ConstraintViolationException e = new ConstraintViolationException("roleCode 不能为空", Set.of());

        Result<Void> result = handler.handleConstraint(e, request);

        assertThat(result.getCode()).isEqualTo(ErrorCode.PARAM_ERROR);
        assertThat(events()).hasSize(1);
        assertThat(events().get(0).getLevel()).isEqualTo(Level.WARN);
        assertThat(events().get(0).getFormattedMessage()).contains("新增角色", "roleCode");
    }
}
