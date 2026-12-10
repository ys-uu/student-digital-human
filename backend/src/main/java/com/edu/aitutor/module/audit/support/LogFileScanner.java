package com.edu.aitutor.module.audit.support;

import com.edu.aitutor.module.audit.vo.LogEntry;
import com.edu.aitutor.module.audit.vo.LogQueryResult;
import com.edu.aitutor.module.audit.vo.LogQueryResult.LogFileScan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * 运行日志检索：把「读文件」从 Controller 里剥出来，统一处理分片、截断与完整性说明。
 *
 * <p>三个硬边界（都是为了防止一次查询拖垮服务，必须在结果里如实告知用户）：
 * <ul>
 *   <li>单文件超过 {@link #MAX_FILE_BYTES} 不扫描，返回 scanned=false 而不是「没找到」；</li>
 *   <li>单日最多扫描 {@link #MAX_PARTS_PER_DAY} 个分片，超出部分计入 skippedFiles；</li>
 *   <li>内存里最多保留 {@link #MAX_ENTRIES_KEPT} 条命中，更早的被丢弃并置 truncated。</li>
 * </ul>
 *
 * <p>倒读尾部（readTailLines）仍然保留：不带关键字、不指定日期时，浏览语义就是「最后 N 行」，
 * 全文件扫描没有意义。
 */
@Component
public class LogFileScanner {

    private static final Logger log = LoggerFactory.getLogger(LogFileScanner.class);

    /** 单文件扫描上限：100MB，超过直接跳过并说明原因 */
    public static final long MAX_FILE_BYTES = 100L * 1024 * 1024;

    /** 内存中最多保留的命中条目数（含堆栈），防止宽泛关键字撑爆内存 */
    private static final int MAX_ENTRIES_KEPT = 5000;

    /** 尾部浏览窗口上限 */
    private static final int MAX_TAIL_LINES = 20000;

    /** 允许读取的日志文件名（含 .gz 压缩分片） */
    public static final Pattern LOG_FILE_NAME = Pattern.compile(
            "^aitutor(-error)?(\\.\\d{4}-\\d{2}-\\d{2}\\.\\d+)?\\.log(\\.gz)?$");

    /** 滚动文件名：aitutor.2026-12-05.0.log[.gz] */
    public static final Pattern ROLLED_LOG_NAME = Pattern.compile(
            "^aitutor(-error)?\\.(\\d{4}-\\d{2}-\\d{2})\\.(\\d+)\\.log(\\.gz)?$");

    /** 单日最多扫描的分片数（50MB 一片） */
    public static final int MAX_PARTS_PER_DAY = 5;

    /**
     * 查询条件。
     *
     * @param file    指定单个文件（调用方已完成白名单校验），为空则按日期/当前文件选择
     * @param date    指定日期：扫描该日全部分片，支持跨分片检索
     * @param keyword 关键字，匹配正文、logger、线程、traceId 与堆栈
     * @param traceId 精确匹配链路 ID
     * @param level   精确级别，可选
     * @param minLevel 级别下限，默认 WARN
     * @param logger  日志组件子串
     * @param thread  线程名子串
     * @param from    起始时间（含），可选
     * @param to      结束时间（含），可选
     * @param offset  从最新一条往前跳过多少条，用于「加载更早」
     * @param limit   本页最多返回条数
     * @param exceptionType 异常类名（简名或全限定名均可），如 {@code CannotGetJdbcConnectionException}；
     *                      同时匹配堆栈行与正文里出现的类名，便于「按异常类检索」
     * @param onlyException 只看异常条目：只保留堆栈里能识别出异常类（XxxException / XxxError）的日志，
     *                      等价于前端「只看异常」开关
     */
    public record Query(
            Path file,
            LocalDate date,
            String keyword,
            String traceId,
            String level,
            String minLevel,
            String logger,
            String thread,
            LocalDateTime from,
            LocalDateTime to,
            int offset,
            int limit,
            String exceptionType,
            boolean onlyException) {
    }

    /** 执行查询：选择文件、扫描、分页，并汇总完整性信息 */
    public LogQueryResult query(Path base, Query query) {
        int limit = Math.min(Math.max(1, query.limit()), 1000);
        int offset = Math.max(0, query.offset());
        int need = Math.min(offset + limit, MAX_ENTRIES_KEPT);

        List<String> notes = new ArrayList<>();
        boolean fullScan = requiresFullScan(query)
                || (query.file() != null && isGz(query.file()));
        if (query.file() != null && isGz(query.file())) {
            notes.add("压缩分片（.gz）不支持尾部读取，按顺序全量解压扫描");
        }

        List<Path> targets = targets(base, query, notes);
        if (targets.isEmpty()) {
            notes.add("没有可读取的日志文件：可能尚未产生日志，或文件已过保留期");
            return LogQueryResult.empty(offset, limit, notes);
        }

        List<LogFileScan> scans = new ArrayList<>();
        Deque<LogEntry> kept = new ArrayDeque<>();
        long totalMatched = 0;
        int skipped = 0;

        for (Path target : targets) {
            String name = target.getFileName().toString();
            long size;
            try {
                if (!Files.isRegularFile(target)) {
                    scans.add(new LogFileScan(name, -1, false, 0, "文件不存在"));
                    notes.add(name + " 不存在，可能已滚动、删除或尚未生成");
                    skipped++;
                    continue;
                }
                size = Files.size(target);
            } catch (IOException e) {
                scans.add(new LogFileScan(name, -1, false, 0, "读取文件信息失败"));
                notes.add(name + " 读取失败，未扫描");
                skipped++;
                continue;
            }
            if (size > MAX_FILE_BYTES) {
                scans.add(new LogFileScan(name, size, false, 0, "超过 100MB，未扫描"));
                notes.add(name + " 超过 100MB，本次未扫描（避免拖慢接口）");
                skipped++;
                continue;
            }

            try {
                ScanCounter counter = scanFile(target, query, fullScan, need, kept);
                totalMatched += counter.matched;
                boolean formatOk = counter.headMatched > 0 || counter.lines == 0;
                String reason = formatOk ? "命中 " + counter.matched + " 条"
                        : "未识别到日志头，日志格式可能与解析规则不一致";
                if (!formatOk) {
                    notes.add(name + " 未识别到日志头，可能是历史格式或配置已变更");
                }
                scans.add(new LogFileScan(name, size, true, counter.matched, reason));
            } catch (IOException e) {
                log.warn("读取日志文件失败 file={}", target, e);
                scans.add(new LogFileScan(name, size, false, 0, "读取失败"));
                notes.add(name + " 读取失败，未计入结果");
                skipped++;
            }
        }

        List<LogEntry> all = new ArrayList<>(kept);
        int end = Math.max(0, all.size() - offset);
        int start = Math.max(0, end - limit);
        List<LogEntry> page = all.subList(start, end);
        boolean truncated = totalMatched > (long) offset + page.size();

        if (!fullScan) {
            notes.add("未指定关键字/日期时只读取文件尾部，最多 " + MAX_TAIL_LINES + " 行");
        }
        if (truncated) {
            notes.add("命中 " + totalMatched + " 条，本页显示第 " + (offset + 1) + "～"
                    + (offset + page.size()) + " 条（由新到旧），更早的命中未返回");
        }
        if (totalMatched == 0 && scans.stream().anyMatch(LogFileScan::scanned)) {
            notes.add("已扫描 " + scans.stream().filter(LogFileScan::scanned).count()
                    + " 个文件，没有符合条件的日志");
        }

        return new LogQueryResult(List.copyOf(page), totalMatched, offset, limit, truncated,
                List.copyOf(scans), skipped, List.copyOf(notes));
    }

    /** 是否需要全文件扫描：只要带了内容过滤或日期，就必须从头扫，不能只看尾部 */
    private boolean requiresFullScan(Query query) {
        return notBlank(query.keyword())
                || notBlank(query.traceId())
                || notBlank(query.level())
                || notBlank(query.logger())
                || notBlank(query.thread())
                || notBlank(query.exceptionType())
                || query.onlyException()
                || query.from() != null
                || query.to() != null
                || query.date() != null;
    }

    /** 目标文件：单文件 > 日期分片 > 当前主文件 */
    private List<Path> targets(Path base, Query query, List<String> notes) {
        if (query.file() != null) {
            return List.of(query.file());
        }
        if (query.date() != null) {
            return dateTargets(base, query.date(), notes);
        }
        Path main = base.resolve("aitutor.log");
        if (Files.exists(main)) {
            return List.of(main);
        }
        Path error = base.resolve("aitutor-error.log");
        return Files.exists(error) ? List.of(error) : List.of();
    }

    /**
     * 某一天的文件：优先全量日志分片（按分片序号从旧到新），全量不存在时退到错误日志。
     * 两者都扫会产生重复条目，所以只选一套。
     */
    private List<Path> dateTargets(Path base, LocalDate day, List<String> notes) {
        List<Path> targets = new ArrayList<>(partsOf(base, "aitutor." + day + ".*.log*", true, notes));
        if (targets.isEmpty()) {
            targets.addAll(partsOf(base, "aitutor-error." + day + ".*.log*", true, notes));
        }
        if (day.equals(LocalDate.now())) {
            Path current = base.resolve("aitutor.log");
            if (Files.exists(current)) {
                targets.add(current);
            } else {
                Path currentError = base.resolve("aitutor-error.log");
                if (Files.exists(currentError)) {
                    targets.add(currentError);
                }
            }
        }
        return targets;
    }

    /** 按分片序号列出滚动文件；超过单日上限的部分计入说明 */
    private List<Path> partsOf(Path base, String glob, boolean ascending, List<String> notes) {
        List<Path> parts = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(base, glob)) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                if (ROLLED_LOG_NAME.matcher(name).matches() && Files.isRegularFile(p)) {
                    parts.add(p);
                }
            }
        } catch (IOException e) {
            log.warn("扫描日志分片失败 base={} glob={}", base, glob, e);
        }
        parts.sort(Comparator.comparingInt((Path p) -> partIndex(p.getFileName().toString())));
        if (parts.size() > MAX_PARTS_PER_DAY) {
            int skipped = parts.size() - MAX_PARTS_PER_DAY;
            notes.add("当日有 " + skipped + " 个较早分片超出扫描上限（最多 " + MAX_PARTS_PER_DAY + " 个），未检索");
            parts = new ArrayList<>(parts.subList(parts.size() - MAX_PARTS_PER_DAY, parts.size()));
        }
        if (!ascending) {
            java.util.Collections.reverse(parts);
        }
        return parts;
    }

    private int partIndex(String name) {
        Matcher matcher = ROLLED_LOG_NAME.matcher(name);
        if (!matcher.matches()) {
            return 0;
        }
        try {
            return Integer.parseInt(matcher.group(3));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 扫描单个文件，命中条目按「最旧→最新」压入 kept，超过 need 时丢最旧的 */
    private ScanCounter scanFile(Path file, Query query, boolean fullScan, int need, Deque<LogEntry> kept)
            throws IOException {
        ScanCounter counter = new ScanCounter();
        if (fullScan) {
            try (BufferedReader reader = openReader(file)) {
                String raw;
                LogEntry head = null;
                List<String> stack = new ArrayList<>();
                while ((raw = reader.readLine()) != null) {
                    // 历史脏数据：一条物理行里可能用字面量 %n 塞了多条日志，先拆开
                    for (String line : LogEntryParser.splitEmbeddedLines(raw)) {
                        counter.lines++;
                        LogEntry parsed = LogEntryParser.parse(line);
                        if (parsed != null) {
                            counter.headMatched++;
                            if (head != null) {
                                collect(LogEntryParser.withStack(head, stack), query, need, kept, counter);
                            }
                            head = parsed;
                            stack = new ArrayList<>();
                        } else if (head != null) {
                            stack.add(line);
                        }
                    }
                }
                if (head != null) {
                    collect(LogEntryParser.withStack(head, stack), query, need, kept, counter);
                }
            }
            return counter;
        }

        List<String> tail = readTailLines(file, Math.min(Math.max(query.limit() * 20, 1000), MAX_TAIL_LINES));
        counter.lines = tail.size();
        for (LogEntry entry : LogEntryParser.parseEntries(tail)) {
            counter.headMatched++;
            collect(entry, query, need, kept, counter);
        }
        return counter;
    }

    /** 单条匹配判断 + 记账 */
    private void collect(LogEntry entry, Query query, int need, Deque<LogEntry> kept, ScanCounter counter) {
        if (!matches(entry, query)) {
            return;
        }
        counter.matched++;
        kept.addLast(entry);
        while (kept.size() > need) {
            kept.removeFirst();
        }
    }

    /**
     * 异常类行：{@code org.foo.BarException: msg}、{@code Caused by: java.sql.SQLException: ...}、
     * 或无 message 的 {@code java.lang.NullPointerException}。
     *
     * <p>堆栈里的 {@code \tat com.Foo.bar(...)} 以反斜杠开头，不会命中，
     * 所以这条正则只捞「异常头」三行（本体 + Caused by + Suppressed）。
     */
    private static final Pattern EXCEPTION_CLASS_LINE = Pattern.compile(
            "^(?:Caused by: |Suppressed: )?([\\w.$]+(?:Exception|Error|Throwable))(?:$|:.*)");

    /**
     * 从条目的堆栈里取第一个异常类名；取不到返回 null。
     *
     * <p>用途有二：{@code onlyException} 判断「这条到底算不算异常」，
     * 以及前端「复制异常类」按钮展示的类名。
     */
    public static String exceptionClassOf(LogEntry entry) {
        if (entry == null || entry.stack() == null) {
            return null;
        }
        for (String raw : entry.stack()) {
            Matcher matcher = EXCEPTION_CLASS_LINE.matcher(raw.trim());
            if (matcher.matches()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    /**
     * 异常类检索：支持简名（{@code SQLException}）、全限定名、以及类名片段（{@code MyBatis}）。
     * 先比堆栈里的异常类，再退到正文与堆栈原文，覆盖「摘要日志里只写了类名」的情况。
     */
    private static boolean matchesExceptionType(LogEntry entry, String filter) {
        String target = filter.trim().toLowerCase(Locale.ROOT);
        if (target.isEmpty()) {
            return true;
        }
        String exceptionClass = exceptionClassOf(entry);
        if (exceptionClass != null) {
            String lower = exceptionClass.toLowerCase(Locale.ROOT);
            if (lower.equals(target) || lower.endsWith("." + target) || lower.contains(target)) {
                return true;
            }
        }
        if (entry.message() != null && entry.message().toLowerCase(Locale.ROOT).contains(target)) {
            return true;
        }
        if (entry.stack() != null) {
            for (String line : entry.stack()) {
                if (line.toLowerCase(Locale.ROOT).contains(target)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean matches(LogEntry entry, Query query) {
        if (!notBlank(query.level()) && notBlank(query.minLevel())
                && LogEntryParser.rankOf(entry.level()) < LogEntryParser.rankOf(query.minLevel())) {
            return false;
        }
        if (notBlank(query.level()) && !query.level().equalsIgnoreCase(entry.level())) {
            return false;
        }
        if (notBlank(query.traceId()) && !query.traceId().equals(entry.traceId())) {
            return false;
        }
        if (notBlank(query.logger())
                && (entry.logger() == null || !entry.logger().contains(query.logger()))) {
            return false;
        }
        if (notBlank(query.thread())
                && (entry.thread() == null || !entry.thread().contains(query.thread()))) {
            return false;
        }
        if (query.onlyException() && exceptionClassOf(entry) == null) {
            return false;
        }
        if (notBlank(query.exceptionType()) && !matchesExceptionType(entry, query.exceptionType())) {
            return false;
        }
        if (!LogEntryParser.within(entry, query.from(), query.to())) {
            return false;
        }
        return !notBlank(query.keyword()) || LogEntryParser.searchableText(entry).contains(query.keyword());
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    /** 扫描计数，避免用一堆局部变量 */
    private static final class ScanCounter {
        long lines;
        long headMatched;
        long matched;
    }

    /* ==================== 供 /locate 与测试复用的静态工具 ==================== */

    /** 按文件名判断是否为 gzip 压缩分片 */
    public static boolean isGz(Path file) {
        return file.getFileName().toString().endsWith(".gz");
    }

    /**
     * 打开日志文件的文本读取器：.gz 分片走 GZIP 解压，普通文件直接读。
     * 压缩文件无法用 RandomAccessFile 尾部定位，只能顺序全量解压。
     */
    public static BufferedReader openReader(Path file) throws IOException {
        InputStream raw = Files.newInputStream(file);
        InputStream in = isGz(file) ? new GZIPInputStream(raw) : raw;
        return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    /** 从文件尾部按块倒读，最多返回 maxLines 行（首行若被截断则丢弃） */
    public static List<String> readTailLines(Path file, int maxLines) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            long pos = raf.length();
            int chunkSize = 8192;
            int newlines = 0;
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            while (pos > 0 && newlines <= maxLines && buf.size() < 4 * 1024 * 1024) {
                int read = (int) Math.min(chunkSize, pos);
                pos -= read;
                byte[] chunk = new byte[read];
                raf.seek(pos);
                raf.readFully(chunk);
                for (byte b : chunk) {
                    if (b == '\n') {
                        newlines++;
                    }
                }
                byte[] merged = new byte[read + buf.size()];
                System.arraycopy(chunk, 0, merged, 0, read);
                System.arraycopy(buf.toByteArray(), 0, merged, read, buf.size());
                buf.reset();
                buf.write(merged, 0, merged.length);
            }

            String[] raw = buf.toString(StandardCharsets.UTF_8).split("\n", -1);
            List<String> lines = new ArrayList<>(raw.length);
            for (String line : raw) {
                String trimmed = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
                if (!trimmed.isEmpty()) {
                    lines.add(trimmed);
                }
            }
            if (pos > 0 && !lines.isEmpty()) {
                lines.remove(0);
            }
            if (lines.size() > maxLines) {
                return new ArrayList<>(lines.subList(lines.size() - maxLines, lines.size()));
            }
            return lines;
        }
    }

    /** 把行序列按「行首」切成日志条目，后续非行首的行视为堆栈或补充信息 */
    public static List<List<String>> groupEntries(List<String> lines) {
        List<List<String>> entries = new ArrayList<>();
        List<String> current = null;
        for (String line : LogEntryParser.splitEmbeddedLines(lines)) {
            if (LogEntryParser.isHead(line)) {
                current = new ArrayList<>();
                entries.add(current);
            }
            if (current != null) {
                current.add(line);
            }
        }
        return entries;
    }

    /** 按行取级别排序；非日志头行按 WARN 处理 */
    public static int rankOfLine(String line) {
        LogEntry parsed = LogEntryParser.parse(line);
        return parsed == null ? LogEntryParser.rankOf(null) : LogEntryParser.rankOf(parsed.level());
    }

    /** 在单个日志文件里查找 traceId 对应的完整条目（含堆栈），最多返回 maxLines 行 */
    public static List<String> searchTraceEntries(Path file, String traceId) throws IOException {
        String token = "[" + traceId + "]";
        return searchEntries(file, entry -> !entry.isEmpty() && entry.get(0).contains(token), 200);
    }

    /** 顺序扫描单个文件，挑出满足条件的条目（含堆栈），返回最后 maxLines 行 */
    public static List<String> searchEntries(Path file, java.util.function.Predicate<List<String>> matcher,
                                             int maxLines) throws IOException {
        if (Files.size(file) > MAX_FILE_BYTES) {
            return List.of();
        }
        Deque<List<String>> picked = new ArrayDeque<>();
        int pickedLines = 0;
        try (BufferedReader reader = openReader(file)) {
            String raw;
            List<String> current = null;
            while ((raw = reader.readLine()) != null) {
                // 历史脏数据：一条物理行里可能用字面量 %n 塞了多条日志，先拆开
                for (String line : LogEntryParser.splitEmbeddedLines(raw)) {
                    if (LogEntryParser.isHead(line)) {
                        if (current != null && matcher.test(current)) {
                            picked.addLast(current);
                            pickedLines += current.size();
                            while (pickedLines > Math.max(maxLines * 2, 4000) && picked.size() > 1) {
                                pickedLines -= picked.removeFirst().size();
                            }
                        }
                        current = new ArrayList<>();
                    }
                    if (current != null) {
                        current.add(line);
                    }
                }
            }
            if (current != null && matcher.test(current)) {
                picked.addLast(current);
            }
        }

        List<String> selected = new ArrayList<>();
        int count = 0;
        List<List<String>> all = new ArrayList<>(picked);
        for (int i = all.size() - 1; i >= 0 && count < maxLines; i--) {
            List<String> entry = all.get(i);
            selected.addAll(0, entry);
            count += entry.size();
        }
        return selected;
    }
}
