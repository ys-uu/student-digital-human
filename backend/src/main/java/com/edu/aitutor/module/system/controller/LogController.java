package com.edu.aitutor.module.system.controller;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.module.auth.entity.AuthLoginLog;
import com.edu.aitutor.module.auth.mapper.AuthLoginLogMapper;
import com.edu.aitutor.module.system.entity.SysOperationLog;
import com.edu.aitutor.module.system.service.OperationLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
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
     * 运行日志：从全量日志文件尾部倒读，按级别下限与关键字过滤，返回最后 N 行。
     * <p>
     * 之所以读 aitutor.log 而不是 aitutor-error.log：业务失败（登录错误、权限不足、令牌失效）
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
            @RequestParam(defaultValue = "500") int limit) {
        int safeLimit = Math.min(Math.max(1, limit), 1000);
        int threshold = rankOf(minLevel);

        Path base = Path.of(logPath).toAbsolutePath().normalize();
        Path main = resolveInside(base, "aitutor.log");
        Path error = resolveInside(base, "aitutor-error.log");
        Path file = Files.exists(main) ? main : error;
        if (!Files.exists(file)) {
            return Result.success(List.of());
        }

        String kw = blankToNull(keyword);
        // 过滤会让有效行变稀疏，多读一些原始行；上限 2 万行，防止大文件拖慢接口
        int window = Math.min(Math.max(safeLimit * 20, 1000), 20000);
        List<String> tail;
        try {
            tail = readTailLines(file, window);
        } catch (IOException e) {
            log.error("读取日志文件失败 file={}", file, e);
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
