package com.edu.aitutor.module.system.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
