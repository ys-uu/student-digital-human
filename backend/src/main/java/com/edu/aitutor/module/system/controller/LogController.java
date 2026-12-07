package com.edu.aitutor.module.system.controller;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.module.auth.entity.AuthLoginLog;
import com.edu.aitutor.module.auth.mapper.AuthLoginLogMapper;
import com.edu.aitutor.module.system.entity.SysOperationLog;
import com.edu.aitutor.module.system.service.OperationLogService;
import com.edu.aitutor.module.system.vo.LogFileVO;
import com.edu.aitutor.module.system.vo.LogLocateResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志统一查询接口：登录日志、操作日志（MySQL 分页）与运行日志（文件尾部倒读）。
 * 全部接口仅对持有 system:log:list 权限的用户开放。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/logs")
public class LogController {

    /** 日志行首格式：时间 [线程] [traceId] 级别 */
    private static final Pattern HEAD = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3} \\[[^\\]]*] \\[[^\\]]*] (TRACE|DEBUG|INFO|WARN|ERROR) ");

    /** 允许读取的日志文件名：aitutor.log / aitutor-error.log / aitutor.2026-12-05.0.log */
    private static final Pattern LOG_FILE_NAME = Pattern.compile(
            "^aitutor(-error)?(\\.\\d{4}-\\d{2}-\\d{2}\\.\\d+)?\\.log$");

    /** 滚动文件名，用于从名字里解析日期与分片序号 */
    private static final Pattern ROLLED_LOG_NAME = Pattern.compile(
            "^aitutor(-error)?\\.(\\d{4}-\\d{2}-\\d{2})\\.(\\d+)\\.log$");

    /** 与 logback-spring.xml 中 FILE 的 maxHistory 保持一致，用于区分「未命中」和「已过保留期」 */
    private static final int FILE_RETENTION_DAYS = 30;

    /** 单日最多扫描的分片数（50MB 一片），防止超大日志拖慢定位接口 */
    private static final int MAX_PARTS_PER_DAY = 5;

    /** 定位时单文件最大读取体积；超过则跳过，防止误放大文件把接口拖死 */
    private static final long LOCATE_MAX_FILE_BYTES = 100L * 1024 * 1024;

    /** 定位命中后最多返回的行数，避免整条链路刷屏 */
    private static final int LOCATE_MAX_LINES = 200;


    private static final int RANK_TRACE = 0;
    private static final int RANK_DEBUG = 1;
    private static final int RANK_INFO = 2;
    private static final int RANK_WARN = 3;
    private static final int RANK_ERROR = 4;

    @Resource
    private AuthLoginLogMapper authLoginLogMapper;
    @Resource
    private OperationLogService operationLogService;

    @Value("${logging.file.path:./logs}")
    private String logPath;

    /** 登录日志分页 */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/login")
    public Result<PageResult<AuthLoginLog>> pageLogin(
            @RequestParam(required = false) String account,
            @RequestParam(required = false) Integer loginResult,
            @RequestParam(required = false) String traceId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        int offset = (safePage - 1) * safeSize;
        String kw = blankToNull(account);
        String trace = blankToNull(traceId);
        List<AuthLoginLog> list = authLoginLogMapper.page(kw, loginResult, trace, offset, safeSize);
        long total = authLoginLogMapper.count(kw, loginResult, trace);
        return Result.success(new PageResult<>(total, list));
    }

    /** 操作日志分页 */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/operation")
    public Result<PageResult<SysOperationLog>> pageOperation(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Integer businessType,
            @RequestParam(required = false) String traceId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.success(operationLogService.page(
                blankToNull(title), businessType, blankToNull(traceId), page, size));
    }

    /**
     * 运行日志文件列表：当前主文件 + 按天滚动的历史分片。
     * <p>
     * 前端用它渲染「日志文件」下拉；没有这个接口时页面只能读 aitutor.log，
     * 跨天之后历史 traceId 在运行日志里就查不到了。
     */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/files")
    public Result<List<LogFileVO>> logFiles() {
        Path base = baseDir();
        List<LogFileVO> list = new ArrayList<>();
        if (!Files.isDirectory(base)) {
            return Result.success(list);
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(base)) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                if (!LOG_FILE_NAME.matcher(name).matches() || !Files.isRegularFile(p)) {
                    continue;
                }
                Matcher rolled = ROLLED_LOG_NAME.matcher(name);
                boolean current = !rolled.matches();
                String date = current ? null : rolled.group(2);
                list.add(new LogFileVO(name, Files.size(p), toLocalDateTime(p), current, date));
            }
        } catch (IOException e) {
            log.error("扫描日志目录失败 base={}", base, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "读取日志目录失败");
        }
        // 正在写入的主文件排前面，其余按最后写入时间倒序
        list.sort(Comparator.comparing(LogFileVO::current).reversed()
                .thenComparing(LogFileVO::lastModified, Comparator.reverseOrder()));
        return Result.success(list);
    }

    /**
     * 运行日志：从日志文件尾部倒读，按级别下限与关键字过滤，返回最后 N 行。
     * <p>
     * 默认读 aitutor.log，不存在时退到 aitutor-error.log；传 file 参数可读历史滚动文件。
     * file 必须匹配白名单且解析后仍位于日志目录内，避免路径穿越。
     * <p>
     * 之所以默认读全量文件而不是错误文件：业务失败（登录错误、权限不足、令牌失效）
     * 都是 WARN 级别，只存在于全量文件；错误文件仅作 90 天长期保留，供运维单独查看。
     * <p>
     * 读取方式为从文件尾按块倒读，最多读 2 万行窗口即停，避免全文件扫描；返回内容按
     * “一条日志 + 其后续堆栈行”整体截取，不会把堆栈拦腰切断。
     */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/errors")
    public Result<List<String>> errorLines(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "WARN") String minLevel,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) String file) {
        int safeLimit = Math.min(Math.max(1, limit), 1000);
        int threshold = rankOf(minLevel);

        Path base = baseDir();
        String fileName = blankToNull(file);
        Path target = resolveLogFile(base, fileName);
        if (target == null) {
            Path main = resolveInside(base, "aitutor.log");
            Path error = resolveInside(base, "aitutor-error.log");
            target = Files.exists(main) ? main : error;
        }
        if (!Files.exists(target)) {
            if (fileName != null) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "日志文件不存在或已过保留期：" + fileName);
            }
            return Result.success(List.of());
        }

        String kw = blankToNull(keyword);
        try {
            // 带关键字时扫全文件：历史分片动辄几十万行，只倒读尾部会漏掉当天早些时候的 traceId
            if (kw != null && Files.size(target) <= LOCATE_MAX_FILE_BYTES) {
                List<String> matched = searchEntries(target,
                        entry -> rankOfLine(entry.get(0)) >= threshold
                                && entry.stream().anyMatch(line -> line.contains(kw)),
                        safeLimit);
                return Result.success(matched);
            }
        } catch (IOException e) {
            log.error("读取日志文件失败 file={}", target, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "读取日志文件失败");
        }

        // 无关键字（或文件超过 100MB）时保持「最后 N 行」的浏览语义
        int window = Math.min(Math.max(safeLimit * 20, 1000), 20000);
        List<String> tail;
        try {
            tail = readTailLines(target, window);
        } catch (IOException e) {
            log.error("读取日志文件失败 file={}", target, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "读取日志文件失败");
        }

        LinkedList<List<String>> picked = new LinkedList<>();
        int lines = 0;
        List<List<String>> entries = groupEntries(tail);
        for (int i = entries.size() - 1; i >= 0 && lines < safeLimit; i--) {
            List<String> entry = entries.get(i);
            if (rankOfLine(entry.get(0)) < threshold) {
                continue;
            }
            if (kw != null && entry.stream().noneMatch(line -> line.contains(kw))) {
                continue;
            }
            picked.addFirst(entry);
            lines += entry.size();
        }

        List<String> out = new ArrayList<>(lines);
        picked.forEach(out::addAll);
        return Result.success(out);
    }

    /**
     * 按 traceId + 日期定位运行日志：登录日志/操作日志里点击 TraceId 时调用。
     * <p>
     * 日志按天分片（aitutor.2026-12-05.0.log），只带关键字无法跨天命中，所以必须带日期。
     * 请求在 23:59:59 进来、日志落到次日文件的情况，同时检查 date 与 date+1；
     * 每天从最后一个分片向前倒读，命中即停，避免全目录扫描。
     * <p>
     * 返回三种状态：FOUND（命中并给出文件）/ NOT_FOUND（文件在但无该链路）/
     * EXPIRED（文件已不存在，通常是超过保留期或触发总量上限被裁剪），
     * 让页面能说清「日志过期」和「链路没打日志」的区别。
     */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/locate")
    public Result<LogLocateResult> locate(
            @RequestParam String traceId,
            @RequestParam(required = false) String date) {
        String tid = blankToNull(traceId);
        if (tid == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "缺少 traceId");
        }
        String day = blankToNull(date);
        List<LocalDate> days = new ArrayList<>(2);
        if (day == null) {
            days.add(LocalDate.now());
        } else {
            LocalDate parsed;
            try {
                parsed = LocalDate.parse(day);
            } catch (DateTimeParseException e) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "日期格式应为 yyyy-MM-dd");
            }
            days.add(parsed);
            days.add(parsed.plusDays(1));
        }

        Path base = baseDir();
        boolean anyFile = false;
        for (LocalDate d : days) {
            List<Path> candidates = candidatesOf(base, d);
            if (candidates.isEmpty()) {
                continue;
            }
            anyFile = true;
            for (Path candidate : candidates) {
                List<String> hit;
                try {
                    hit = searchTraceEntries(candidate, tid);
                } catch (IOException e) {
                    log.warn("定位 traceId 时读取日志失败 file={}", candidate, e);
                    continue;
                }
                if (!hit.isEmpty()) {
                    String name = candidate.getFileName().toString();
                    return Result.success(LogLocateResult.found(name, d.toString(), hit));
                }
            }
        }

        if (!anyFile) {
            String msg = day == null
                    ? "当前日志文件中未找到该 TraceId"
                    : "该日期（" + day + "）的运行日志已不存在：可能超过 " + FILE_RETENTION_DAYS
                    + " 天保留期，或触发总量上限被裁剪，只剩数据库审计记录";
            return Result.success(LogLocateResult.expired(day, msg));
        }
        String msg = "该日期的日志文件中未找到该 TraceId：可能日志级别未输出，或请求跨天落在相邻日期";
        return Result.success(LogLocateResult.notFound(day, msg));
    }

    /** 从文件尾部按块倒读，最多返回 maxLines 行（首行若被截断则丢弃） */
    static List<String> readTailLines(Path file, int maxLines) throws IOException {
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
            // 没读到文件头时，第一行大概率是从中间截断的，丢弃
            if (pos > 0 && !lines.isEmpty()) {
                lines.remove(0);
            }
            if (lines.size() > maxLines) {
                return new ArrayList<>(lines.subList(lines.size() - maxLines, lines.size()));
            }
            return lines;
        }
    }

    /** 把行序列按“行首”切成日志条目，后续非行首的行视为堆栈或补充信息 */
    static List<List<String>> groupEntries(List<String> lines) {
        List<List<String>> entries = new ArrayList<>();
        List<String> current = null;
        for (String line : lines) {
            if (HEAD.matcher(line).find()) {
                current = new ArrayList<>();
                entries.add(current);
            }
            if (current != null) {
                current.add(line);
            }
        }
        return entries;
    }

    static int rankOfLine(String line) {
        Matcher matcher = HEAD.matcher(line);
        return matcher.find() ? rankOf(matcher.group(1)) : RANK_WARN;
    }

    static int rankOf(String level) {
        if (level == null) {
            return RANK_WARN;
        }
        return switch (level.trim().toUpperCase(Locale.ROOT)) {
            case "TRACE" -> RANK_TRACE;
            case "DEBUG" -> RANK_DEBUG;
            case "INFO" -> RANK_INFO;
            case "ERROR" -> RANK_ERROR;
            default -> RANK_WARN;
        };
    }

    /**
     * 在单个日志文件里查找 traceId 对应的完整条目（含堆栈），最多返回 LOCATE_MAX_LINES 行。
     */
    static List<String> searchTraceEntries(Path file, String traceId) throws IOException {
        String token = "[" + traceId + "]";
        return searchEntries(file, entry -> !entry.isEmpty() && entry.get(0).contains(token), LOCATE_MAX_LINES);
    }

    /**
     * 顺序扫描单个日志文件，挑出满足条件的日志条目（含堆栈），返回最后 maxLines 行。
     * <p>
     * 定位与「带关键字查历史分片」都走这里：一个 50MB 分片约 20 万行，只倒读尾部会漏掉
     * 当天早些时候的记录。扫描时只保留尾部窗口，宽泛关键字也不会把内存撑爆；
     * 文件超过 100MB 直接跳过，避免异常大文件拖慢接口。
     */
    static List<String> searchEntries(Path file, Predicate<List<String>> matcher, int maxLines) throws IOException {
        if (Files.size(file) > LOCATE_MAX_FILE_BYTES) {
            return List.of();
        }
        LinkedList<List<String>> picked = new LinkedList<>();
        int pickedLines = 0;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            List<String> current = null;
            while ((line = reader.readLine()) != null) {
                if (HEAD.matcher(line).find()) {
                    if (current != null && matcher.test(current)) {
                        picked.addLast(current);
                        pickedLines += current.size();
                        // 只保留尾部窗口，防止宽泛关键字把内存撑爆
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
            if (current != null && matcher.test(current)) {
                picked.addLast(current);
            }
        }

        LinkedList<List<String>> selected = new LinkedList<>();
        int count = 0;
        for (int i = picked.size() - 1; i >= 0 && count < maxLines; i--) {
            List<String> entry = picked.get(i);
            selected.addFirst(entry);
            count += entry.size();
        }
        List<String> out = new ArrayList<>(count);
        selected.forEach(out::addAll);
        return out;
    }

    /** 某一天可查的日志文件：当天分片从新到旧；若就是今天，把正在写入的主文件排在最前 */
    private List<Path> candidatesOf(Path base, LocalDate day) {
        List<Path> candidates = new ArrayList<>();
        candidates.addAll(partsOf(base, "aitutor." + day + ".*.log"));
        if (day.equals(LocalDate.now())) {
            Path current = resolveInside(base, "aitutor.log");
            if (Files.exists(current)) {
                candidates.add(0, current);
            }
        }
        // 错误文件保留 90 天，全量文件只保留 30 天；全量被裁掉后仍可从错误文件里找 ERROR 链路
        List<Path> errorParts = partsOf(base, "aitutor-error." + day + ".*.log");
        candidates.addAll(errorParts);
        if (day.equals(LocalDate.now())) {
            Path currentError = resolveInside(base, "aitutor-error.log");
            if (Files.exists(currentError)) {
                candidates.add(currentError);
            }
        }
        return candidates;
    }

    /** 按分片序号倒序列出某类滚动文件，最多 MAX_PARTS_PER_DAY 个 */
    private List<Path> partsOf(Path base, String glob) {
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
        parts.sort(Comparator.comparingInt((Path p) -> partIndex(p.getFileName().toString())).reversed());
        if (parts.size() > MAX_PARTS_PER_DAY) {
            return new ArrayList<>(parts.subList(0, MAX_PARTS_PER_DAY));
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

    /** file 为空返回 null；非白名单文件名直接拒绝，防止路径穿越 */
    private Path resolveLogFile(Path base, String name) {
        if (name == null) {
            return null;
        }
        if (!LOG_FILE_NAME.matcher(name).matches()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "非法日志文件名");
        }
        return resolveInside(base, name);
    }

    private Path baseDir() {
        return Path.of(logPath).toAbsolutePath().normalize();
    }

    private LocalDateTime toLocalDateTime(Path file) throws IOException {
        return LocalDateTime.ofInstant(Files.getLastModifiedTime(file).toInstant(), ZoneId.systemDefault());
    }

    private Path resolveInside(Path base, String name) {
        Path file = base.resolve(name).normalize();
        if (!file.startsWith(base)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "非法日志路径");
        }
        return file;
    }

    private String blankToNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }
}
