package com.edu.aitutor.module.audit.controller;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.audit.dto.OperationLogQuery;
import com.edu.aitutor.module.audit.entity.SysOperationLog;
import com.edu.aitutor.module.audit.service.OperationLogService;
import com.edu.aitutor.module.audit.support.LogFileScanner;
import com.edu.aitutor.module.audit.vo.LogFileVO;
import com.edu.aitutor.module.audit.vo.LogLocateResult;
import com.edu.aitutor.module.audit.vo.LogQueryResult;
import com.edu.aitutor.module.auth.entity.AuthLoginLog;
import com.edu.aitutor.module.auth.mapper.AuthLoginLogMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;

/**
 * 日志审计统一查询接口：登录日志、操作日志（MySQL 分页）与运行日志（文件检索）。
 * 全部接口仅对持有 system:log:list 权限的用户开放。
 *
 * <p>运行日志的检索逻辑已下沉到 {@link LogFileScanner}，本类只负责参数校验、
 * 文件名白名单与权限边界。
 *
 * <p>日志查看本身也是敏感操作：{@code /locate} 会记录一条操作日志，
 * 谁在什么时候查了哪个 traceId 可追溯。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/logs")
public class LogController {

    /** 错误日志保留天数（与 logback-spring.xml 中 ERROR_FILE 的 maxHistory 保持一致） */
    private static final int ERROR_RETENTION_DAYS = 90;

    /** 全量日志保留天数（与 FILE 的 maxHistory 保持一致） */
    private static final int FILE_RETENTION_DAYS = 30;

    /** 定位命中后最多返回的行数，避免整条链路刷屏 */
    private static final int LOCATE_MAX_LINES = 200;

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Resource
    private AuthLoginLogMapper authLoginLogMapper;
    @Resource
    private OperationLogService operationLogService;
    @Resource
    private LogFileScanner logFileScanner;

    @Value("${logging.file.path:./logs}")
    private String logPath;

    /** 登录日志分页：账号、结果、traceId、IP、时间范围 */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/login")
    public Result<PageResult<AuthLoginLog>> pageLogin(
            @RequestParam(required = false) String account,
            @RequestParam(required = false) Integer loginResult,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        int offset = (safePage - 1) * safeSize;
        String kw = blankToNull(account);
        String trace = blankToNull(traceId);
        String ipKw = blankToNull(ip);
        LocalDateTime start = parseDateTime(from, "from");
        LocalDateTime end = parseDateTime(to, "to");
        List<AuthLoginLog> list = authLoginLogMapper.page(kw, loginResult, trace, ipKw, start, end,
                offset, safeSize);
        long total = authLoginLogMapper.count(kw, loginResult, trace, ipKw, start, end);
        return Result.success(new PageResult<>(total, list));
    }

    /** 操作日志分页：标题、类型、traceId、操作人（ID 或账号）、结果、IP、时间范围 */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/operation")
    public Result<PageResult<SysOperationLog>> pageOperation(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Integer businessType,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String operatorAccount,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        OperationLogQuery query = new OperationLogQuery(
                blankToNull(title), businessType, blankToNull(traceId), userId,
                blankToNull(operatorAccount), status,
                blankToNull(ip), parseDateTime(from, "from"), parseDateTime(to, "to"), page, size);
        return Result.success(operationLogService.page(query));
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
                if (!LogFileScanner.LOG_FILE_NAME.matcher(name).matches() || !Files.isRegularFile(p)) {
                    continue;
                }
                Matcher rolled = LogFileScanner.ROLLED_LOG_NAME.matcher(name);
                boolean current = !rolled.matches();
                String date = current ? null : rolled.group(2);
                list.add(new LogFileVO(name, Files.size(p), toLocalDateTime(p), current, date));
            }
        } catch (IOException e) {
            log.error("扫描日志目录失败 base={}", base, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "读取日志目录失败");
        }
        list.sort(Comparator.comparing(LogFileVO::current).reversed()
                .thenComparing(LogFileVO::lastModified, Comparator.reverseOrder()));
        return Result.success(list);
    }

    /**
     * 运行日志检索：返回结构化条目 + 检索完整性信息。
     *
     * <p>与旧版「返回字符串数组」的区别：
     * <ul>
     *   <li>每条日志单独成对象，堆栈不会被分页切断，前端可折叠/着色；</li>
     *   <li>支持 date 跨分片、logger/线程/异常类/精确级别/时间范围过滤；</li>
     *   <li>totalMatched 与 truncated 让「只显示了最近 N 条」不再被误读成「只有 N 条」；</li>
     *   <li>超过 100MB 或有分片未扫描时，files 里会明确标注，不再静默返回空。</li>
     * </ul>
     *
     * <p>{@code exceptionType} 与 {@code onlyException} 是「按异常类排障」的入口：
     * 基础设施异常往往没有业务 traceId，只能靠异常类 + 线程 + Logger 定位。
     */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/errors")
    public Result<LogQueryResult> errorLines(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String traceId,
            @RequestParam(defaultValue = "WARN") String minLevel,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String logger,
            @RequestParam(required = false) String thread,
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) String file,
            @RequestParam(required = false) String exceptionType,
            @RequestParam(defaultValue = "false") boolean onlyException) {
        Path base = baseDir();
        Path target = resolveLogFile(base, blankToNull(file));
        LogFileScanner.Query query = new LogFileScanner.Query(
                target,
                parseDate(date),
                blankToNull(keyword),
                blankToNull(traceId),
                blankToNull(level),
                blankToNull(minLevel) == null ? "WARN" : minLevel,
                blankToNull(logger),
                blankToNull(thread),
                parseDateTime(from, "from"),
                parseDateTime(to, "to"),
                Math.max(0, offset),
                limit,
                blankToNull(exceptionType),
                onlyException);
        return Result.success(logFileScanner.query(base, query));
    }

    /**
     * 按 traceId + 日期定位运行日志：登录日志/操作日志里点击 TraceId 时调用。
     * <p>
     * 日志按天分片（aitutor.2026-12-05.0.log，历史分片为 .log.gz 压缩），只带关键字无法跨天命中，所以必须带日期。
     * 请求在 23:59:59 进来、日志落到次日文件的情况，同时检查 date 与 date+1；
     * 每天从最后一个分片向前倒读，命中即停，避免全目录扫描。
     * <p>
     * 返回 FOUND / NOT_FOUND / EXPIRED / UNSCANNED 四种状态，
     * 让页面能说清「日志过期」「没打日志」和「文件太大没扫」。
     * <p>
     * 该接口带 @OperationLog：日志查看本身要留痕，谁查了哪个链路可审计。
     */
    @OperationLog(title = "查询运行日志链路", businessType = BusinessType.OTHER)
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
        int skipped = 0;
        List<String> searched = new ArrayList<>();
        for (LocalDate d : days) {
            List<Path> candidates = candidatesOf(base, d);
            if (candidates.isEmpty()) {
                continue;
            }
            for (Path candidate : candidates) {
                long size;
                try {
                    size = Files.size(candidate);
                } catch (IOException e) {
                    log.warn("定位 traceId 时读取文件信息失败 file={}", candidate, e);
                    continue;
                }
                if (size > LogFileScanner.MAX_FILE_BYTES) {
                    skipped++;
                    continue;
                }
                anyFile = true;
                String name = candidate.getFileName().toString();
                List<String> hit;
                try {
                    hit = LogFileScanner.searchTraceEntries(candidate, tid);
                } catch (IOException e) {
                    log.warn("定位 traceId 时读取日志失败 file={}", candidate, e);
                    continue;
                }
                searched.add(name);
                if (!hit.isEmpty()) {
                    boolean truncated = hit.size() >= LOCATE_MAX_LINES;
                    log.info("运行日志定位完成 traceId={} date={} state=FOUND file={} lines={}",
                            tid, d, name, hit.size());
                    return Result.success(LogLocateResult.found(name, d.toString(), hit, searched, truncated));
                }
            }
        }

        if (!anyFile && skipped > 0) {
            String msg = "该日期的日志文件超过 " + (LogFileScanner.MAX_FILE_BYTES / 1024 / 1024)
                    + "MB，本次未扫描，无法判断是否包含该 TraceId";
            log.info("运行日志定位完成 traceId={} date={} state=UNSCANNED skipped={}", tid, day, skipped);
            return Result.success(LogLocateResult.unscanned(day, msg, skipped));
        }
        if (!anyFile) {
            String msg = day == null
                    ? "当前日志文件中未找到该 TraceId"
                    : "该日期（" + day + "）的运行日志已不存在：全量日志保留 " + FILE_RETENTION_DAYS
                    + " 天、错误日志保留 " + ERROR_RETENTION_DAYS
                    + " 天，超过保留期或触发总量上限被裁剪后只剩数据库审计记录";
            log.info("运行日志定位完成 traceId={} date={} state=EXPIRED", tid, day);
            return Result.success(LogLocateResult.expired(day, msg));
        }
        String msg = "该日期的日志文件中未找到该 TraceId：可能日志级别未输出，或请求跨天落在相邻日期"
                + (skipped > 0 ? "（另有 " + skipped + " 个文件因超过 100MB 未扫描）" : "");
        log.info("运行日志定位完成 traceId={} date={} state=NOT_FOUND searched={}", tid, day, searched.size());
        return Result.success(LogLocateResult.notFound(day, msg, searched));
    }

    /** 某一天可查的日志文件：当天分片从新到旧；若就是今天，把正在写入的主文件排在最前 */
    private List<Path> candidatesOf(Path base, LocalDate day) {
        List<Path> candidates = new ArrayList<>();
        candidates.addAll(partsOf(base, "aitutor." + day + ".*.log*"));
        if (day.equals(LocalDate.now())) {
            Path current = resolveInside(base, "aitutor.log");
            if (Files.exists(current)) {
                candidates.add(0, current);
            }
        }
        List<Path> errorParts = partsOf(base, "aitutor-error." + day + ".*.log*");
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
                if (LogFileScanner.ROLLED_LOG_NAME.matcher(name).matches() && Files.isRegularFile(p)) {
                    parts.add(p);
                }
            }
        } catch (IOException e) {
            log.warn("扫描日志分片失败 base={} glob={}", base, glob, e);
        }
        parts.sort(Comparator.comparingInt((Path p) -> partIndex(p.getFileName().toString()))
                .reversed());
        if (parts.size() > LogFileScanner.MAX_PARTS_PER_DAY) {
            return new ArrayList<>(parts.subList(0, LogFileScanner.MAX_PARTS_PER_DAY));
        }
        return parts;
    }

    private int partIndex(String name) {
        Matcher matcher = LogFileScanner.ROLLED_LOG_NAME.matcher(name);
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
        if (!LogFileScanner.LOG_FILE_NAME.matcher(name).matches()) {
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

    /** 解析 yyyy-MM-dd HH:mm:ss 或 ISO（T 分隔、可带毫秒），空串返回 null */
    private LocalDateTime parseDateTime(String raw, String field) {
        String value = blankToNull(raw);
        if (value == null) {
            return null;
        }
        String normalized = value.replace('T', ' ');
        if (normalized.length() > 19) {
            normalized = normalized.substring(0, 19);
        }
        try {
            return LocalDateTime.parse(normalized, DATE_TIME);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    field + " 时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    /** 解析 yyyy-MM-dd，空串返回 null */
    private LocalDate parseDate(String raw) {
        String value = blankToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "date 格式应为 yyyy-MM-dd");
        }
    }

    private String blankToNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }
}
