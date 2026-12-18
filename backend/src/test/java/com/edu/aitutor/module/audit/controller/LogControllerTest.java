package com.edu.aitutor.module.audit.controller;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.module.audit.dto.OperationLogQuery;
import com.edu.aitutor.module.audit.service.OperationLogService;
import com.edu.aitutor.module.audit.support.LogEntryParser;
import com.edu.aitutor.module.audit.support.LogFileScanner;
import com.edu.aitutor.module.audit.vo.LogEntry;
import com.edu.aitutor.module.audit.vo.LogFileVO;
import com.edu.aitutor.module.audit.vo.LogLocateResult;
import com.edu.aitutor.module.audit.vo.LogQueryResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 日志尾部倒读、条目解析、检索完整性与跨天定位的单元测试。
 */
class LogControllerTest {

    @TempDir
    Path tempDir;

    private static String line(String level, String msg) {
        return "2026-12-05 20:00:00.000 [main] [abc123] " + level + "  c.e.Test - " + msg;
    }

    private static String lineWithTrace(String level, String traceId, String msg) {
        return "2026-12-05 20:00:00.000 [main] [" + traceId + "] " + level + "  c.e.Test - " + msg;
    }

    private LogController controllerWithLogPath(Path dir) {
        LogController controller = new LogController();
        ReflectionTestUtils.setField(controller, "logPath", dir.toString());
        ReflectionTestUtils.setField(controller, "logFileScanner", new LogFileScanner());
        return controller;
    }

    /** 运行日志查询的统一入口，避免每个用例写 14 个参数 */
    private Result<LogQueryResult> query(LogController controller, String keyword, String minLevel,
                                         int offset, int limit, String file) {
        return controller.errorLines(keyword, null, minLevel, null, null, null, null, null, null,
                offset, limit, file, null, false);
    }

    @Test
    void readTailLines_returnsOnlyLastLines() throws IOException {
        Path file = tempDir.resolve("a.log");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            sb.append(line("INFO", "第" + i + "行")).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);

        List<String> tail = LogFileScanner.readTailLines(file, 100);

        assertEquals(100, tail.size());
        assertTrue(tail.get(99).contains("第2999行"));
        assertTrue(tail.get(0).contains("第2900行"));
    }

    @Test
    void readTailLines_keepsChineseWhenChunkBoundarySplitsMultibyte() throws IOException {
        Path file = tempDir.resolve("b.log");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            sb.append(line("WARN", "中文内容测试-" + i)).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);

        List<String> tail = LogFileScanner.readTailLines(file, 3);

        assertEquals(3, tail.size());
        assertTrue(tail.get(2).contains("中文内容测试-499"));
        assertFalse(tail.get(0).contains("\uFFFD"));
    }

    @Test
    void groupEntries_keepsStackTraceWithHeadLine() {
        List<String> lines = List.of(
                line("ERROR", "boom"),
                "\tat com.edu.Foo.bar(Foo.java:1)",
                "\tat com.edu.Foo.baz(Foo.java:2)",
                line("WARN", "业务异常 code=1005"));

        List<List<String>> entries = LogFileScanner.groupEntries(lines);

        assertEquals(2, entries.size());
        assertEquals(3, entries.get(0).size());
        assertEquals(1, entries.get(1).size());
    }

    @Test
    void rankOf_parsesKnownLevelsAndFallsBackToWarn() {
        assertEquals(4, LogEntryParser.rankOf("ERROR"));
        assertEquals(3, LogEntryParser.rankOf("warn"));
        assertEquals(2, LogEntryParser.rankOf("INFO"));
        assertEquals(3, LogEntryParser.rankOf("unknown"));
        assertEquals(3, LogEntryParser.rankOf(null));
    }

    @Test
    void parse_splitsLoggerAndMessage() {
        LogEntry entry = LogEntryParser.parse(line("INFO", "发布成功 planId=1"));
        assertEquals("INFO", entry.level());
        assertEquals("main", entry.thread());
        assertEquals("abc123", entry.traceId());
        assertEquals("c.e.Test", entry.logger());
        assertEquals("发布成功 planId=1", entry.message());
    }

    @Test
    void splitEmbeddedLines_splitsLegacyLiteralPercentN() {
        String glued = line("INFO", "第一条") + "%n" + line("WARN", "第二条");

        List<String> parts = LogEntryParser.splitEmbeddedLines(glued);

        assertEquals(2, parts.size());
        assertTrue(parts.get(0).endsWith("第一条"));
        assertTrue(parts.get(1).contains("WARN"));
        // 正常行（不含 %n）原样返回，不做额外拷贝
        List<String> plain = LogEntryParser.splitEmbeddedLines(List.of(line("INFO", "单行日志")));
        assertEquals(1, plain.size());
        assertEquals(line("INFO", "单行日志"), plain.get(0));
    }

    @Test
    void parseEntries_handlesLegacyLineWithLiteralPercentN() {
        String glued = line("ERROR", "boom") + "%n" + "\tat com.edu.Foo.bar(Foo.java:1)" + "%n"
                + line("INFO", "结束");

        List<LogEntry> entries = LogEntryParser.parseEntries(List.of(glued));

        assertEquals(2, entries.size());
        assertEquals("ERROR", entries.get(0).level());
        assertEquals(List.of("\tat com.edu.Foo.bar(Foo.java:1)"), entries.get(0).stack());
        assertEquals("结束", entries.get(1).message());
    }

    @Test
    void errorLines_splitsGluedLegacyLineIntoEntries() throws IOException {
        Path file = tempDir.resolve("aitutor.log");
        // 模拟历史缺陷：pattern 把 %n 当普通文本输出，一条物理行里塞了三条日志
        Files.writeString(file, line("INFO", "启动完成") + "\n"
                        + line("WARN", "库存不足 sku=12") + "%n" + line("ERROR", "下单失败") + "%n"
                        + line("INFO", "补偿完成") + "\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = query(controller, null, "INFO", 0, 50,
                file.getFileName().toString());

        List<LogEntry> entries = result.getData().entries();
        assertEquals(4, entries.size());
        assertEquals("启动完成", entries.get(0).message());
        assertEquals("库存不足 sku=12", entries.get(1).message());
        assertEquals("下单失败", entries.get(2).message());
        assertEquals("补偿完成", entries.get(3).message());
        for (LogEntry entry : entries) {
            assertFalse(entry.message().contains("%n"), "条目里不应残留字面量 %n");
        }
    }

    @Test
    void pageOperation_passesAllFiltersToService() {
        OperationLogService service = mock(OperationLogService.class);
        when(service.page(any())).thenReturn(new PageResult<>(0L, List.of()));
        LogController controller = new LogController();
        ReflectionTestUtils.setField(controller, "operationLogService", service);

        controller.pageOperation("发布", 1, "abc123", 9L, "S2024001", 0, "127.0.0.1",
                "2026-12-01 00:00:00", "2026-12-05 23:59:59", 2, 20);

        ArgumentCaptor<OperationLogQuery> captor = ArgumentCaptor.forClass(OperationLogQuery.class);
        verify(service).page(captor.capture());
        OperationLogQuery query = captor.getValue();
        assertEquals("发布", query.title());
        assertEquals(1, query.businessType());
        assertEquals("abc123", query.traceId());
        assertEquals(9L, query.userId());
        // 操作人支持账号入口：只记得学号/工号，或原用户行已被删除时仍可查
        assertEquals("S2024001", query.operatorAccount());
        assertEquals(0, query.status());
        assertEquals("127.0.0.1", query.ip());
        assertEquals(2, query.page());
    }

    @Test
    void pageOperation_blankValuesBecomeNull() {
        OperationLogService service = mock(OperationLogService.class);
        when(service.page(any())).thenReturn(new PageResult<>(0L, List.of()));
        LogController controller = new LogController();
        ReflectionTestUtils.setField(controller, "operationLogService", service);

        controller.pageOperation(null, null, "   ", null, null, null, "  ", null, null, 1, 10);

        ArgumentCaptor<OperationLogQuery> captor = ArgumentCaptor.forClass(OperationLogQuery.class);
        verify(service).page(captor.capture());
        assertEquals(null, captor.getValue().traceId());
        assertEquals(null, captor.getValue().ip());
    }

    @Test
    void pageOperation_rejectsBadTimeFormat() {
        LogController controller = new LogController();
        ReflectionTestUtils.setField(controller, "operationLogService", mock(OperationLogService.class));

        assertThrows(BusinessException.class,
                () -> controller.pageOperation(null, null, null, null, null, null, null,
                        "2026/12/01", null, 1, 10));
    }

    /* ---------- 历史日志文件与跨天定位 ---------- */

    @Test
    void searchTraceEntries_findsEntryFarBeforeTailWindow() throws IOException {
        Path file = tempDir.resolve("aitutor.2026-12-05.0.log");
        StringBuilder sb = new StringBuilder();
        sb.append(lineWithTrace("INFO", "abc123", "目标链路开始")).append('\n');
        sb.append("\tat com.edu.Foo.bar(Foo.java:1)").append('\n');
        // 命中行在文件开头，后面堆 3 万行，证明定位不是只读尾部
        for (int i = 0; i < 30000; i++) {
            sb.append(lineWithTrace("INFO", "other", "其他日志-" + i)).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);

        List<String> hit = LogFileScanner.searchTraceEntries(file, "abc123");

        assertEquals(2, hit.size());
        assertTrue(hit.get(0).contains("[abc123]"));
        assertTrue(hit.get(1).contains("Foo.java:1"));
    }

    @Test
    void locate_findsTraceInRolledFileByDate() throws IOException {
        LocalDate day = LocalDate.now().minusDays(2);
        Path rolled = tempDir.resolve("aitutor." + day + ".0.log");
        Files.writeString(rolled,
                lineWithTrace("INFO", "deadbeef", "角色创建成功 roleId=18") + "\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogLocateResult> result = controller.locate("deadbeef", day.toString());

        assertEquals("FOUND", result.getData().state());
        assertEquals(rolled.getFileName().toString(), result.getData().file());
        assertEquals(1, result.getData().lines().size());
        assertEquals(List.of(rolled.getFileName().toString()), result.getData().searchedFiles());
    }

    @Test
    void locate_reportsExpiredWhenDateFileIsGone() {
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogLocateResult> result = controller.locate("deadbeef", LocalDate.now().minusDays(120).toString());

        assertEquals("EXPIRED", result.getData().state());
        assertTrue(result.getData().message().contains("保留"));
    }

    @Test
    void locate_reportsNotFoundWhenFileExistsWithoutTrace() throws IOException {
        LocalDate day = LocalDate.now().minusDays(1);
        Files.writeString(tempDir.resolve("aitutor." + day + ".0.log"),
                lineWithTrace("INFO", "cafebabe", "别的链路") + "\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogLocateResult> result = controller.locate("deadbeef", day.toString());

        assertEquals("NOT_FOUND", result.getData().state());
        assertEquals(1, result.getData().searchedFiles().size());
    }

    @Test
    void logFiles_listsCurrentAndRolledButNotJunk() throws IOException {
        Files.createFile(tempDir.resolve("aitutor.log"));
        Files.writeString(tempDir.resolve("aitutor.2026-12-05.0.log"),
                line("INFO", "x") + "\n", StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("other.txt"), "x", StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<List<LogFileVO>> result = controller.logFiles();

        assertEquals(2, result.getData().size());
        assertTrue(result.getData().get(0).current());
        assertEquals("2026-12-05", result.getData().get(1).date());
    }

    @Test
    void errorLines_readsExplicitHistoricalFile() throws IOException {
        Path rolled = tempDir.resolve("aitutor.2026-12-05.0.log");
        Files.writeString(rolled,
                line("INFO", "第一行") + "\n" + line("WARN", "第二行") + "\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = query(controller, null, "INFO", 0, 10,
                rolled.getFileName().toString());

        assertEquals(2, result.getData().entries().size());
        assertTrue(result.getData().entries().get(1).message().contains("第二行"));
    }

    @Test
    void errorLines_aggregatesStackTraceIntoEntry() throws IOException {
        Path rolled = tempDir.resolve("aitutor.2026-12-05.0.log");
        Files.writeString(rolled,
                line("ERROR", "boom") + "\n\tat com.edu.Foo.bar(Foo.java:1)\n"
                        + line("INFO", "下一行") + "\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = query(controller, "boom", "INFO", 0, 10,
                rolled.getFileName().toString());

        assertEquals(1, result.getData().entries().size());
        LogEntry entry = result.getData().entries().get(0);
        assertEquals("ERROR", entry.level());
        assertEquals(1, entry.stack().size());
        assertTrue(entry.toText().contains("Foo.java:1"));
    }

    @Test
    void errorLines_searchesWholeHistoricalFileByKeyword() throws IOException {
        Path rolled = tempDir.resolve("aitutor.2026-12-05.0.log");
        StringBuilder sb = new StringBuilder();
        sb.append(lineWithTrace("INFO", "abc123", "早上发生的链路")).append('\n');
        for (int i = 0; i < 3000; i++) {
            sb.append(lineWithTrace("INFO", "other", "后续日志-" + i)).append('\n');
        }
        Files.writeString(rolled, sb.toString(), StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = query(controller, "abc123", "INFO", 0, 10,
                rolled.getFileName().toString());

        assertFalse(result.getData().entries().isEmpty());
        assertTrue(result.getData().entries().get(0).message().contains("早上发生的链路"));
    }

    @Test
    void errorLines_reportsTotalAndTruncation() throws IOException {
        Path file = tempDir.resolve("aitutor.log");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            sb.append(line("WARN", "第" + i + "条")).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = query(controller, null, "WARN", 0, 2, null);

        LogQueryResult data = result.getData();
        assertEquals(5, data.totalMatched());
        assertEquals(2, data.entries().size());
        assertTrue(data.truncated());
        assertTrue(data.entries().get(1).message().contains("第4条"));
        assertTrue(data.notes().stream().anyMatch(note -> note.contains("命中 5 条")));
    }

    @Test
    void errorLines_pagesEarlierWithOffset() throws IOException {
        Path file = tempDir.resolve("aitutor.log");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            sb.append(line("WARN", "第" + i + "条")).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> latest = query(controller, null, "WARN", 0, 2, null);
        Result<LogQueryResult> earlier = query(controller, null, "WARN", 2, 2, null);

        assertTrue(latest.getData().entries().get(1).message().contains("第4条"));
        assertTrue(earlier.getData().entries().get(1).message().contains("第2条"));
    }

    @Test
    void errorLines_filtersByLoggerAndThread() throws IOException {
        Path file = tempDir.resolve("aitutor.log");
        Files.writeString(file,
                "2026-12-05 20:00:00.000 [main] [abc] WARN  c.e.Foo - 目标\n"
                        + "2026-12-05 20:00:01.000 [worker-1] [abc] WARN  c.e.Bar - 其他\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> byLogger = controller.errorLines(null, null, "WARN", null,
                "c.e.Foo", null, null, null, null, 0, 10, "aitutor.log", null, false);
        Result<LogQueryResult> byThread = controller.errorLines(null, null, "WARN", null,
                null, "worker", null, null, null, 0, 10, "aitutor.log", null, false);

        assertEquals(1, byLogger.getData().entries().size());
        assertEquals("目标", byLogger.getData().entries().get(0).message());
        assertEquals(1, byThread.getData().entries().size());
        assertEquals("其他", byThread.getData().entries().get(0).message());
    }

    @Test
    void errorLines_filtersByExceptionTypeAndOnlyException() throws IOException {
        Path file = tempDir.resolve("aitutor.log");
        Files.writeString(file, ""
                        + line("ERROR", "调用订单接口失败") + "\n"
                        + "org.mybatis.spring.MyBatisSystemException: nested exception\n"
                        + "Caused by: org.springframework.jdbc.CannotGetJdbcConnectionException: Failed to obtain JDBC Connection\n"
                        + "Caused by: java.sql.SQLException: Communications link failure\n"
                        + "\tat com.edu.Foo.bar(Foo.java:1)\n"
                        + line("WARN", "业务校验失败 code=1001") + "\n"
                        + line("ERROR", "另一个没有堆栈的错误") + "\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        // 简名：能命中堆栈最外层的 MyBatisSystemException
        Result<LogQueryResult> bySimple = controller.errorLines(null, null, "WARN", null, null, null,
                null, null, null, 0, 10, "aitutor.log", "MyBatisSystemException", false);
        // 全限定名：命中 Caused by 里的连接异常
        Result<LogQueryResult> byFqcn = controller.errorLines(null, null, "WARN", null, null, null,
                null, null, null, 0, 10, "aitutor.log",
                "org.springframework.jdbc.CannotGetJdbcConnectionException", false);
        // 只看异常：两条没有堆栈的日志都要被排除
        Result<LogQueryResult> onlyException = controller.errorLines(null, null, "WARN", null, null, null,
                null, null, null, 0, 10, "aitutor.log", null, true);

        assertEquals(1, bySimple.getData().entries().size());
        assertTrue(bySimple.getData().entries().get(0).message().contains("调用订单接口失败"));
        assertEquals(1, byFqcn.getData().entries().size());
        assertEquals(1, onlyException.getData().entries().size());
    }

    @Test
    void errorLines_filtersByTimeRangeWithinFile() throws IOException {
        Path file = tempDir.resolve("aitutor.log");
        Files.writeString(file,
                "2026-12-05 09:00:00.000 [main] [abc] WARN  c.e.Foo - 早班\n"
                        + "2026-12-05 21:00:00.000 [main] [abc] WARN  c.e.Foo - 晚班\n",
                StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = controller.errorLines(null, null, "WARN", null, null, null,
                null, "2026-12-05 20:00:00", "2026-12-05 23:59:59", 0, 10, "aitutor.log", null, false);

        assertEquals(1, result.getData().entries().size());
        assertEquals("晚班", result.getData().entries().get(0).message());
    }

    @Test
    void errorLines_flagsFormatMismatchInsteadOfSilentEmpty() throws IOException {
        Path file = tempDir.resolve("aitutor.log");
        Files.writeString(file, "第一行不是日志\n第二行也不是\n", StandardCharsets.UTF_8);
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = controller.errorLines("不是", null, "WARN", null, null, null,
                null, null, null, 0, 10, null, null, false);

        assertTrue(result.getData().entries().isEmpty());
        assertTrue(result.getData().notes().stream().anyMatch(note -> note.contains("未识别到日志头")));
    }

    @Test
    void errorLines_explainsMissingFileInsteadOfEmptyResult() {
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = query(controller, null, "WARN", 0, 10,
                "aitutor.2026-12-01.0.log");

        assertTrue(result.getData().entries().isEmpty());
        assertTrue(result.getData().notes().stream().anyMatch(note -> note.contains("不存在")));
        assertEquals(1, result.getData().skippedFiles());
    }

    @Test
    void errorLines_rejectsPathTraversalFileName() {
        LogController controller = controllerWithLogPath(tempDir);

        assertThrows(BusinessException.class,
                () -> query(controller, null, "INFO", 0, 10, "../aitutor.log"));
    }

    @Test
    void errorLines_readsGzPartWithFullScanNote() throws IOException {
        Path gz = tempDir.resolve("aitutor.2026-12-04.0.log.gz");
        String content = line("ERROR", "压缩分片里的错误") + "\n"
                + line("INFO", "普通信息") + "\n";
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(gz))) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogQueryResult> result = query(controller, null, "WARN", 0, 10,
                gz.getFileName().toString());

        assertEquals(1, result.getData().entries().size());
        assertEquals("压缩分片里的错误", result.getData().entries().get(0).message());
        assertTrue(result.getData().notes().stream().anyMatch(note -> note.contains("压缩")));
    }

    @Test
    void logFiles_listsGzPart() throws IOException {
        Path gz = tempDir.resolve("aitutor.2026-12-04.0.log.gz");
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(gz))) {
            out.write(line("ERROR", "历史错误").getBytes(StandardCharsets.UTF_8));
        }
        LogController controller = controllerWithLogPath(tempDir);

        Result<List<LogFileVO>> files = controller.logFiles();

        assertEquals(1, files.getData().size());
        assertEquals(gz.getFileName().toString(), files.getData().get(0).name());
        assertFalse(files.getData().get(0).current());
    }
}
