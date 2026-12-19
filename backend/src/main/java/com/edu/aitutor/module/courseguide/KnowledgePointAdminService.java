package com.edu.aitutor.module.courseguide;

import com.alibaba.excel.EasyExcel;
import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.framework.security.PermissionService;
import com.edu.aitutor.framework.security.SecurityUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 知识点维护服务（14.5 / 14.6）。
 *
 * <p>教务可维护全部课程，教师只能维护自己任课的课程；导入按行校验，
 * 单行失败不影响其他行，章节号必须属于目标课程。</p>
 */
@Slf4j
@Service
public class KnowledgePointAdminService {

    private static final int DEFAULT_IMPORTANCE = 3;
    private static final int DEFAULT_THRESHOLD = 60;

    /** Word 模板表头，与 Excel 模板列顺序保持一致 */
    private static final List<String> TEMPLATE_HEADERS = List.of(
            "章节号", "知识点名称", "知识点编码", "重要度(1-5)",
            "是否重点(是/否)", "是否难点(是/否)", "是否考点(是/否)", "是否易错点(是/否)", "掌握阈值(0-100)");

    @Resource
    private KnowledgePointAdminMapper knowledgePointAdminMapper;
    @Resource
    private PermissionService permissionService;

    /** 课程下拉：教务看全部，教师只看自己任课的课程 */
    public List<KnowledgePointAdminMapper.CourseOption> listCourses(String keyword) {
        Long teacherId = permissionService.hasRole("admin") ? null : SecurityUtils.currentUserId();
        return knowledgePointAdminMapper.listCourses(teacherId, keyword == null ? "" : keyword.trim());
    }

    /** 章节下拉，导入前用于确认章节号；customCourse=true 表示查询教师自建课 */
    public List<KnowledgePointAdminMapper.ChapterOption> listChapters(long courseId, boolean customCourse) {
        requireCourseWritable(courseId, customCourse);
        return knowledgePointAdminMapper.listChapters(
                normalCourseId(courseId, customCourse), customCourseId(courseId, customCourse));
    }

    /** 新增章节：自建课等尚无章节的课程先建章节，再导入知识点 */
    public void addChapter(long courseId, boolean customCourse, ChapterCreateRequest request) {
        requireCourseWritable(courseId, customCourse);
        String chapterNo = trimToNull(request.chapterNo());
        if (chapterNo == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "章节号不能为空");
        }
        if (chapterNo.length() > 20) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "章节号不能超过 20 个字符");
        }
        String chapterName = trimToNull(request.chapterName());
        if (chapterName == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "章节名称不能为空");
        }
        if (chapterName.length() > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "章节名称不能超过 100 个字符");
        }
        Long normalId = normalCourseId(courseId, customCourse);
        Long customId = customCourseId(courseId, customCourse);
        if (knowledgePointAdminMapper.countChapterNo(normalId, customId, chapterNo) > 0) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "章节号 " + chapterNo + " 已存在");
        }
        int sortOrder = knowledgePointAdminMapper.maxChapterSort(normalId, customId) + 1;
        knowledgePointAdminMapper.insertChapter(normalId, customId, chapterNo, chapterName, sortOrder);
        log.info("新增章节 courseId={} customCourse={} chapterNo={} chapterName={} operator={}",
                courseId, customCourse, chapterNo, chapterName, SecurityUtils.currentUserId());
    }

    /** 课程下的知识点列表（14.6 标签维护），支持按章节号与关键词筛选 */
    public List<KnowledgePointAdminMapper.KnowledgePointRow> listKnowledgePoints(long courseId, boolean customCourse,
                                                                                Long chapterId,
                                                                                String keyword) {
        requireCourseWritable(courseId, customCourse);
        return knowledgePointAdminMapper.listKnowledgePoints(
                normalCourseId(courseId, customCourse), customCourseId(courseId, customCourse),
                chapterId, keyword == null ? "" : keyword.trim());
    }

    /** 手动新增单个知识点：校验章节归属与同章节重名，默认重要度 3、掌握阈值 60 */
    public void addKnowledgePoint(long courseId, boolean customCourse, KnowledgePointCreateRequest request) {
        requireCourseWritable(courseId, customCourse);
        if (request == null || request.chapterId() == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请选择所属章节");
        }
        Long normalId = normalCourseId(courseId, customCourse);
        Long customId = customCourseId(courseId, customCourse);
        if (knowledgePointAdminMapper.findChapterId(normalId, customId, request.chapterId()) == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "所属章节不属于当前课程");
        }
        String kpName = trimToNull(request.kpName());
        if (kpName == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "知识点名称不能为空");
        }
        if (kpName.length() > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "知识点名称不能超过 100 个字符");
        }
        String kpCode = trimToNull(request.kpCode());
        if (kpCode != null && kpCode.length() > 32) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "知识点编码不能超过 32 个字符");
        }
        int importance = request.importance() == null ? DEFAULT_IMPORTANCE : request.importance();
        if (importance < 1 || importance > 5) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "重要度必须在 1～5 之间");
        }
        int threshold = request.masteryThreshold() == null ? DEFAULT_THRESHOLD : request.masteryThreshold();
        if (threshold < 0 || threshold > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "掌握阈值必须在 0～100 之间");
        }
        if (knowledgePointAdminMapper.countSameName(normalId, customId, request.chapterId(), kpName) > 0) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "该章节下已存在同名知识点");
        }
        int sortOrder = knowledgePointAdminMapper.maxSortOrder(normalId, customId, request.chapterId()) + 1;
        knowledgePointAdminMapper.insertKnowledgePoint(normalId, customId, request.chapterId(), kpCode, kpName,
                toFlag(request.isKey()), toFlag(request.isHard()), toFlag(request.isExamPoint()),
                toFlag(request.isErrorProne()), importance, threshold, sortOrder);
        log.info("手动新增知识点 courseId={} customCourse={} chapterId={} kpName={} operator={}",
                courseId, customCourse, request.chapterId(), kpName, SecurityUtils.currentUserId());
    }

    private int toFlag(Boolean value) {
        return Boolean.TRUE.equals(value) ? 1 : 0;
    }

    /** 调整知识点标签与重要度（14.6），只更新传入的字段 */
    public void updateTags(long kpId, KnowledgePointTagUpdateRequest request) {
        KnowledgePointAdminMapper.KnowledgePointScope scope =
                knowledgePointAdminMapper.findKnowledgePointScope(kpId);
        if (scope == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "知识点不存在或已删除");
        }
        boolean customCourse = scope.customCourseId() != null;
        long ownerId = customCourse ? scope.customCourseId() : scope.courseId();
        requireCourseWritable(ownerId, customCourse);
        if (request == null || (request.isKey() == null && request.isHard() == null
                && request.isExamPoint() == null && request.isErrorProne() == null
                && request.importance() == null)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请至少提供一个要调整的标签字段");
        }
        Integer importance = request.importance();
        if (importance != null && (importance < 1 || importance > 5)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "重要度必须在 1～5 之间");
        }
        knowledgePointAdminMapper.updateTags(kpId,
                flag(request.isKey()), flag(request.isHard()), flag(request.isExamPoint()),
                flag(request.isErrorProne()), importance);
        log.info("调整知识点标签 kpId={} courseId={} customCourse={} isKey={} isHard={} isExamPoint={} isErrorProne={} importance={} operator={}",
                kpId, ownerId, customCourse, request.isKey(), request.isHard(), request.isExamPoint(),
                request.isErrorProne(), importance, SecurityUtils.currentUserId());
    }

    /**
     * 批量导入知识点：逐行校验并写入，返回成功数与失败明细。
     */
    public KnowledgePointImportResult importKnowledgePoints(long courseId, boolean customCourse, MultipartFile file) {
        requireCourseWritable(courseId, customCourse);
        Long normalId = normalCourseId(courseId, customCourse);
        Long customId = customCourseId(courseId, customCourse);
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请选择要导入的 Excel 文件");
        }
        String filename = file.getOriginalFilename();
        String lower = filename == null ? "" : filename.toLowerCase();
        boolean excel = lower.endsWith(".xlsx") || lower.endsWith(".xls");
        boolean word = lower.endsWith(".docx");
        if (!excel && !word) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "只支持 .xlsx / .xls / .docx 文件");
        }

        List<KnowledgePointImportRow> rows;
        try (InputStream in = file.getInputStream()) {
            rows = excel
                    ? EasyExcel.read(in).head(KnowledgePointImportRow.class).sheet().doReadSync()
                    : KnowledgePointDocxParser.parse(in);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("读取知识点导入文件失败 courseId={} filename={}", courseId, filename, e);
            throw new BusinessException(ErrorCode.PARAM_ERROR, "读取文件失败，请检查文件格式");
        }

        KnowledgePointImportResult result = new KnowledgePointImportResult();
        result.setTotal(rows.size());
        Set<String> seen = new HashSet<>();
        Map<Long, Integer> nextSort = new HashMap<>();

        for (int i = 0; i < rows.size(); i++) {
            KnowledgePointImportRow row = rows.get(i);
            if (isBlankRow(row)) {
                result.setTotal(result.getTotal() - 1);
                continue;
            }
            int rowNum = i + 2; // 第 1 行是表头
            try {
                importOne(normalId, customId, row, seen, nextSort);
                result.setSuccess(result.getSuccess() + 1);
            } catch (BusinessException e) {
                result.addFailure(rowNum, trimToNull(row.getKpName()), e.getMessage());
            } catch (Exception e) {
                log.warn("导入知识点异常 courseId={} row={} kpName={}", courseId, rowNum, row.getKpName(), e);
                result.addFailure(rowNum, trimToNull(row.getKpName()), "系统异常，请重试");
            }
        }

        log.info("批量导入知识点 courseId={} customCourse={} total={} success={} failed={} operator={}",
                courseId, customCourse, result.getTotal(), result.getSuccess(), result.getFailures().size(),
                SecurityUtils.currentUserId());
        return result;
    }

    /** 下载导入模板：支持 Excel 与 Word 两种，均含表头与两行示例数据 */
    public void writeTemplate(HttpServletResponse response, String format) {
        boolean docx = "docx".equalsIgnoreCase(format);
        try {
            response.setContentType(docx
                    ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setCharacterEncoding("utf-8");
            String fileName = URLEncoder.encode("知识点导入模板", StandardCharsets.UTF_8).replace("+", "%20")
                    + (docx ? ".docx" : ".xlsx");
            response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);

            if (docx) {
                writeDocxTemplate(response);
            } else {
                writeExcelTemplate(response);
            }
        } catch (IOException e) {
            log.warn("生成知识点导入模板失败 format={}", format, e);
            throw new BusinessException(ErrorCode.PARAM_ERROR, "生成导入模板失败");
        }
    }

    private void writeExcelTemplate(HttpServletResponse response) throws IOException {
        List<KnowledgePointImportRow> examples = new ArrayList<>();
        examples.add(example("1", "集合的概念", "KP-1-01", "5", "是", "否", "是", "否", "70"));
        examples.add(example("1", "集合的运算", "KP-1-02", "4", "否", "是", "是", "是", "60"));

        EasyExcel.write(response.getOutputStream(), KnowledgePointImportRow.class)
                .sheet("知识点")
                .doWrite(examples);
    }

    private void writeDocxTemplate(HttpServletResponse response) throws IOException {
        List<List<String>> rows = List.of(
                TEMPLATE_HEADERS,
                List.of("1", "集合的概念", "KP-1-01", "5", "是", "否", "是", "否", "70"),
                List.of("1", "集合的运算", "KP-1-02", "4", "否", "是", "是", "是", "60"));

        try (XWPFDocument document = new XWPFDocument()) {
            document.createParagraph().createRun()
                    .setText("说明：表头请勿修改，章节号需与目标课程的章节一致。");
            XWPFTable table = document.createTable(rows.size(), TEMPLATE_HEADERS.size());
            for (int r = 0; r < rows.size(); r++) {
                for (int c = 0; c < rows.get(r).size(); c++) {
                    table.getRow(r).getCell(c).setText(rows.get(r).get(c));
                }
            }
            document.write(response.getOutputStream());
        }
    }

    // ==================== 私有 ====================

    /** 教务可写全部课程，教师只能写自己任课课程或自己的自建课 */
    private void requireCourseWritable(long courseId, boolean customCourse) {
        Long teacherId = customCourse
                ? knowledgePointAdminMapper.findCustomCourseTeacher(courseId)
                : knowledgePointAdminMapper.findCourseTeacher(courseId);
        if (teacherId == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND,
                    customCourse ? "自建课不存在或已删除" : "课程不存在或已删除");
        }
        if (!permissionService.hasRole("admin")
                && !Objects.equals(teacherId, SecurityUtils.currentUserId())) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "只能维护自己任课课程的知识点");
        }
    }

    private Long normalCourseId(long courseId, boolean customCourse) {
        return customCourse ? null : courseId;
    }

    private Long customCourseId(long courseId, boolean customCourse) {
        return customCourse ? courseId : null;
    }

    private void importOne(Long courseId, Long customCourseId, KnowledgePointImportRow row, Set<String> seen,
                           Map<Long, Integer> nextSort) {
        String chapterNo = trimToNull(row.getChapterNo());
        if (chapterNo == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "章节号不能为空");
        }
        Long chapterId = knowledgePointAdminMapper.findChapterByNo(courseId, customCourseId, chapterNo);
        if (chapterId == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "章节号 " + chapterNo + " 不属于当前课程");
        }

        String kpName = trimToNull(row.getKpName());
        if (kpName == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "知识点名称不能为空");
        }
        if (kpName.length() > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "知识点名称不能超过 100 个字符");
        }
        String kpCode = trimToNull(row.getKpCode());
        if (kpCode != null && kpCode.length() > 32) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "知识点编码不能超过 32 个字符");
        }

        int importance = parseInt(row.getImportance(), "重要度", 1, 5, DEFAULT_IMPORTANCE);
        int threshold = parseInt(row.getMasteryThreshold(), "掌握阈值", 0, 100, DEFAULT_THRESHOLD);
        int isKey = parseFlag(row.getIsKey(), "是否重点");
        int isHard = parseFlag(row.getIsHard(), "是否难点");
        int isExam = parseFlag(row.getIsExamPoint(), "是否考点");
        int isError = parseFlag(row.getIsErrorProne(), "是否易错点");

        String scopeKey = customCourseId != null ? "c" + customCourseId : "o" + courseId;
        String uniqueKey = scopeKey + ":" + chapterId + ":" + kpName;
        if (!seen.add(uniqueKey)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "文件内存在重复的知识点名称");
        }
        if (knowledgePointAdminMapper.countSameName(courseId, customCourseId, chapterId, kpName) > 0) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "该章节下已存在同名知识点");
        }

        int sortOrder = nextSort.computeIfAbsent(chapterId,
                id -> knowledgePointAdminMapper.maxSortOrder(courseId, customCourseId, id) + 1);
        knowledgePointAdminMapper.insertKnowledgePoint(courseId, customCourseId, chapterId, kpCode, kpName,
                isKey, isHard, isExam, isError, importance, threshold, sortOrder);
        nextSort.put(chapterId, sortOrder + 1);
    }

    private boolean isBlankRow(KnowledgePointImportRow row) {
        return trimToNull(row.getChapterNo()) == null
                && trimToNull(row.getKpName()) == null
                && trimToNull(row.getKpCode()) == null;
    }

    private int parseInt(String raw, String field, int min, int max, int defaultValue) {
        String value = trimToNull(raw);
        if (value == null) {
            return defaultValue;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, field + "必须为整数");
        }
        if (parsed < min || parsed > max) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    field + "必须在 " + min + "～" + max + " 之间");
        }
        return parsed;
    }

    private int parseFlag(String raw, String field) {
        String value = trimToNull(raw);
        if (value == null) {
            return 0;
        }
        return switch (value) {
            case "是", "1", "true", "TRUE", "Y", "y" -> 1;
            case "否", "0", "false", "FALSE", "N", "n" -> 0;
            default -> throw new BusinessException(ErrorCode.PARAM_ERROR, field + "只能填是或否");
        };
    }

    private KnowledgePointImportRow example(String chapterNo, String kpName, String kpCode,
                                            String importance, String isKey, String isHard,
                                            String isExamPoint, String isErrorProne,
                                            String threshold) {
        KnowledgePointImportRow row = new KnowledgePointImportRow();
        row.setChapterNo(chapterNo);
        row.setKpName(kpName);
        row.setKpCode(kpCode);
        row.setImportance(importance);
        row.setIsKey(isKey);
        row.setIsHard(isHard);
        row.setIsExamPoint(isExamPoint);
        row.setIsErrorProne(isErrorProne);
        row.setMasteryThreshold(threshold);
        return row;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Boolean 标签转数据库 0/1，null 保持不更新 */
    private Integer flag(Boolean value) {
        return value == null ? null : (value ? 1 : 0);
    }
}
