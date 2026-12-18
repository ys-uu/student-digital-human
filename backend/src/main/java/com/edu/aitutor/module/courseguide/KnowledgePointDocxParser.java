package com.edu.aitutor.module.courseguide;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Word（.docx）知识点导入解析：取文档中的第一个表格，按表头名称映射列。
 *
 * <p>表头只要包含“章节号”和“知识点名称”两列即可，列顺序不限；
 * 表头中的括号说明（如“重要度(1-5)”）会被忽略。</p>
 */
final class KnowledgePointDocxParser {

    private static final String CHAPTER_NO = "chapterNo";
    private static final String KP_NAME = "kpName";
    private static final String KP_CODE = "kpCode";
    private static final String IMPORTANCE = "importance";
    private static final String IS_KEY = "isKey";
    private static final String IS_HARD = "isHard";
    private static final String IS_EXAM = "isExamPoint";
    private static final String IS_ERROR = "isErrorProne";
    private static final String THRESHOLD = "masteryThreshold";

    /** 表头最多向下找 10 行，容忍表格上方有标题行 */
    private static final int HEADER_SCAN_LIMIT = 10;

    private KnowledgePointDocxParser() {
    }

    static List<KnowledgePointImportRow> parse(InputStream inputStream) {
        XWPFDocument document;
        try {
            document = new XWPFDocument(inputStream);
        } catch (IOException | RuntimeException e) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "读取 Word 文件失败，请确认是 .docx 格式");
        }

        try (document) {
            List<XWPFTable> tables = document.getTables();
            if (tables.isEmpty()) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "Word 文档中没有表格，请把知识点放在表格中");
            }

            List<XWPFTableRow> rows = tables.get(0).getRows();
            int headerIndex = -1;
            Map<String, Integer> columns = Map.of();
            for (int i = 0; i < Math.min(rows.size(), HEADER_SCAN_LIMIT); i++) {
                Map<String, Integer> found = headerColumns(rows.get(i));
                if (found.containsKey(CHAPTER_NO) && found.containsKey(KP_NAME)) {
                    headerIndex = i;
                    columns = found;
                    break;
                }
            }
            if (headerIndex < 0) {
                throw new BusinessException(ErrorCode.PARAM_ERROR,
                        "未找到表头：第一个表格需包含“章节号”和“知识点名称”两列");
            }

            List<KnowledgePointImportRow> result = new ArrayList<>();
            for (int i = headerIndex + 1; i < rows.size(); i++) {
                result.add(toRow(rows.get(i), columns));
            }
            return result;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "读取 Word 文件失败，请确认是 .docx 格式");
        }
    }

    private static Map<String, Integer> headerColumns(XWPFTableRow row) {
        Map<String, Integer> columns = new HashMap<>();
        List<XWPFTableCell> cells = row.getTableCells();
        for (int i = 0; i < cells.size(); i++) {
            String field = fieldOf(cells.get(i).getText());
            if (field != null) {
                columns.putIfAbsent(field, i);
            }
        }
        return columns;
    }

    /** 表头文字转字段名，忽略括号中的补充说明 */
    private static String fieldOf(String raw) {
        String header = normalizeHeader(raw);
        return switch (header) {
            case "章节号" -> CHAPTER_NO;
            case "知识点名称", "知识点" -> KP_NAME;
            case "知识点编码", "编码" -> KP_CODE;
            case "重要度" -> IMPORTANCE;
            case "是否重点", "重点" -> IS_KEY;
            case "是否难点", "难点" -> IS_HARD;
            case "是否考点", "考点" -> IS_EXAM;
            case "是否易错点", "易错点" -> IS_ERROR;
            case "掌握阈值", "阈值" -> THRESHOLD;
            default -> null;
        };
    }

    private static String normalizeHeader(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace('\u00A0', ' ').replace('\r', ' ').replace('\n', ' ').trim();
        int cut = text.length();
        for (char stop : new char[]{'(', '（', ':', '：'}) {
            int index = text.indexOf(stop);
            if (index >= 0) {
                cut = Math.min(cut, index);
            }
        }
        return text.substring(0, cut).trim();
    }

    private static KnowledgePointImportRow toRow(XWPFTableRow row, Map<String, Integer> columns) {
        KnowledgePointImportRow target = new KnowledgePointImportRow();
        target.setChapterNo(cellText(row, columns, CHAPTER_NO));
        target.setKpName(cellText(row, columns, KP_NAME));
        target.setKpCode(cellText(row, columns, KP_CODE));
        target.setImportance(cellText(row, columns, IMPORTANCE));
        target.setIsKey(cellText(row, columns, IS_KEY));
        target.setIsHard(cellText(row, columns, IS_HARD));
        target.setIsExamPoint(cellText(row, columns, IS_EXAM));
        target.setIsErrorProne(cellText(row, columns, IS_ERROR));
        target.setMasteryThreshold(cellText(row, columns, THRESHOLD));
        return target;
    }

    private static String cellText(XWPFTableRow row, Map<String, Integer> columns, String field) {
        Integer index = columns.get(field);
        if (index == null) {
            return null;
        }
        List<XWPFTableCell> cells = row.getTableCells();
        if (index >= cells.size()) {
            return null;
        }
        String text = cells.get(index).getText();
        if (text == null) {
            return null;
        }
        return text.replace('\r', ' ').replace('\n', ' ').trim();
    }
}
