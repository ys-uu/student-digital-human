package com.edu.aitutor.framework.log;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 锁住 logback-spring.xml 里日志 pattern 的三条硬要求，防止再被改回去：
 *
 * <ol>
 *   <li>每条日志必须是真的换行结尾。历史上 {@code %mask(%msg)%n} 写法会把 {@code %n}
 *       当普通文本输出，多条日志粘成一行，运行日志页面出现「挤在一起的一大段」；</li>
 *   <li>脱敏要生效（{@code %mask} 已注册且包裹正文）；</li>
 *   <li>MDC 里没有 traceId 时显示 {@code -}，而不是空 {@code []}。</li>
 * </ol>
 *
 * <p>pattern 直接从随包发布的 {@code logback-spring.xml} 读取，改配置即被本测试校验。
 */
class LogPatternLayoutTest {

    @TempDir
    Path tempDir;

    /** 从真实配置里取出 LOG_PATTERN，避免测试里另抄一份导致漂移 */
    private static String shippedFilePattern() throws IOException {
        Path xml = Path.of("src/main/resources/logback-spring.xml");
        assertTrue(Files.exists(xml), "找不到 logback-spring.xml：" + xml.toAbsolutePath());
        String text = Files.readString(xml, StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile(
                "<property\\s+name=\"LOG_PATTERN\"\\s+value=\"([^\"]+)\"").matcher(text);
        assertTrue(matcher.find(), "logback-spring.xml 里没有 LOG_PATTERN 定义");
        return matcher.group(1);
    }

    @Test
    void shippedPatternWritesOneLinePerEventAndMasks() throws Exception {
        String pattern = shippedFilePattern();

        // 换行必须在 %mask( 内部：写在外面会被当成普通文本，输出字面量 "%n"
        assertTrue(pattern.contains("%mask(%msg%n)"),
                "换行必须写在 %mask(...) 内部，当前 pattern=" + pattern);
        // %X{traceId:-} 的默认值是空串，要输出 "-" 必须写成 %X{traceId:--}
        assertTrue(pattern.contains("%X{traceId:--}"),
                "traceId 缺省值应为 -，当前 pattern=" + pattern);

        Path logFile = tempDir.resolve("pattern.log");
        String xml = """
                <configuration>
                  <conversionRule conversionWord="mask"
                                  class="com.edu.aitutor.framework.log.LogMaskingConverter"/>
                  <appender name="F" class="ch.qos.logback.core.FileAppender">
                    <file>%s</file>
                    <append>false</append>
                    <immediateFlush>true</immediateFlush>
                    <encoder><charset>UTF-8</charset><pattern>%s</pattern></encoder>
                  </appender>
                  <root level="INFO"><appender-ref ref="F"/></root>
                </configuration>
                """.formatted(logFile.toAbsolutePath().toString().replace("\\", "/"), pattern);
        Path xmlFile = tempDir.resolve("logback-probe.xml");
        Files.writeString(xmlFile, xml, StandardCharsets.UTF_8);

        LoggerContext context = new LoggerContext();
        // %X 依赖 MDCAdapter，缺了会 NPE
        context.setMDCAdapter(new LogbackMDCAdapter());
        JoranConfigurator configurator = new JoranConfigurator();
        configurator.setContext(context);
        configurator.doConfigure(xmlFile.toFile());

        Logger log = context.getLogger("c.e.LogPatternLayoutTest");
        log.info("第一行 password=abc");
        log.info("第二行 手机号 13812345678");
        context.stop();

        String content = Files.readString(logFile, StandardCharsets.UTF_8);
        assertFalse(content.contains("%n"), "pattern 把 %n 写成了字面量，日志会粘成一行：" + content);

        String[] lines = content.split("\r?\n");
        assertEquals(2, lines.length, "每条日志应独占一行，实际内容：" + content);
        assertTrue(lines[0].contains("第一行"), content);
        assertTrue(lines[1].contains("第二行"), content);
        // 脱敏
        assertTrue(content.contains("password=***"), content);
        assertTrue(content.contains("138****5678"), content);
        assertFalse(content.contains("13812345678"), content);
        // traceId 缺省值
        assertTrue(lines[0].contains("[-]"), "traceId 为空时应显示 -：" + lines[0]);
    }

    @Test
    void consolePatternAlsoKeepsNewlineInsideMask() throws IOException {
        Path xml = Path.of("src/main/resources/logback-spring.xml");
        String text = Files.readString(xml, StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile(
                "<property\\s+name=\"CONSOLE_PATTERN\"\\s+value=\"([^\"]+)\"").matcher(text);
        assertNotNull(matcher);
        assertTrue(matcher.find(), "logback-spring.xml 里没有 CONSOLE_PATTERN 定义");
        String console = matcher.group(1);
        assertTrue(console.contains("%mask(%msg%n)"), "控制台 pattern 同样要把换行写进 %mask(...)：" + console);
        assertTrue(console.contains("%X{traceId:--}"), "控制台 pattern 的 traceId 缺省值也应为 -：" + console);
    }
}
