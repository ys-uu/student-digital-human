package com.edu.aitutor.module.system.controller;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.module.system.service.OperationLogService;
import com.edu.aitutor.module.system.vo.LogFileVO;
import com.edu.aitutor.module.system.vo.LogLocateResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 日志尾部倒读与条目分组的单元测试：覆盖行数截断、中文跨块、堆栈聚合、级别解析。
 */
class LogControllerTest {

    @TempDir
    Path tempDir;

    private static String line(String level, String msg) {
        return "2026-12-05 20:00:00.000 [main] [abc123] " + level + "  c.e.Test - " + msg;
    }

    @Test
    void readTailLines_returnsOnlyLastLines() throws IOException {
        Path file = tempDir.resolve("a.log");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            sb.append(line("INFO", "第" + i + "行")).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);

        List<String> tail = LogController.readTailLines(file, 100);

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

        List<String> tail = LogController.readTailLines(file, 3);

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

        List<List<String>> entries = LogController.groupEntries(lines);

        assertEquals(2, entries.size());
        assertEquals(3, entries.get(0).size());
        assertEquals(1, entries.get(1).size());
    }

    @Test
    void rankOf_parsesKnownLevelsAndFallsBackToWarn() {
        assertEquals(4, LogController.rankOf("ERROR"));
        assertEquals(3, LogController.rankOf("warn"));
        assertEquals(2, LogController.rankOf("INFO"));
        assertEquals(3, LogController.rankOf("unknown"));
        assertEquals(3, LogController.rankOf(null));
    }

    @Test
    void pageOperation_passesTraceIdToService() {
        OperationLogService service = mock(OperationLogService.class);
        when(service.page(isNull(), isNull(), eq("abc123"), anyInt(), anyInt()))
                .thenReturn(new PageResult<>(0L, List.of()));
        LogController controller = new LogController();
        ReflectionTestUtils.setField(controller, "operationLogService", service);

        controller.pageOperation(null, null, "abc123", 1, 10);

        verify(service).page(null, null, "abc123", 1, 10);
    }

    @Test
    void pageOperation_blankTraceIdBecomesNull() {
        OperationLogService service = mock(OperationLogService.class);
        when(service.page(isNull(), isNull(), isNull(), anyInt(), anyInt()))
                .thenReturn(new PageResult<>(0L, List.of()));
        LogController controller = new LogController();
        ReflectionTestUtils.setField(controller, "operationLogService", service);

        // 空白字符串应转为 null，等价于不按 traceId 过滤
        controller.pageOperation(null, null, "   ", 1, 10);

        verify(service).page(null, null, null, 1, 10);
    }

    /* ---------- 历史日志文件与跨天定位 ---------- */

    private static String lineWithTrace(String level, String traceId, String msg) {
        return "2026-12-05 20:00:00.000 [main] [" + traceId + "] " + level + "  c.e.Test - " + msg;
    }

    private LogController controllerWithLogPath(Path dir) {
        LogController controller = new LogController();
        ReflectionTestUtils.setField(controller, "logPath", dir.toString());
        return controller;
    }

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

        List<String> hit = LogController.searchTraceEntries(file, "abc123");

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
    }

    @Test
    void locate_reportsExpiredWhenDateFileIsGone() {
        LogController controller = controllerWithLogPath(tempDir);

        Result<LogLocateResult> result = controller.locate("deadbeef", LocalDate.now().minusDays(40).toString());

        assertEquals("EXPIRED", result.getData().state());
        assertTrue(result.getData().message().contains("保留期"));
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

        Result<List<String>> result = controller.errorLines(null, "INFO", 10, rolled.getFileName().toString());

        assertEquals(2, result.getData().size());
        assertTrue(result.getData().get(1).contains("第二行"));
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

        Result<List<String>> result = controller.errorLines("abc123", "INFO", 10, rolled.getFileName().toString());

        assertFalse(result.getData().isEmpty());
        assertTrue(result.getData().get(0).contains("早上发生的链路"));
    }

    @Test
    void errorLines_rejectsPathTraversalFileName() {
        LogController controller = controllerWithLogPath(tempDir);

        assertThrows(BusinessException.class,
                () -> controller.errorLines(null, "INFO", 10, "../aitutor.log"));
    }
}
