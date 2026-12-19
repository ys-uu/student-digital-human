package com.edu.aitutor.module.courseguide;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 知识点批量导入行（14.5）。
 *
 * <p>章节号必填且必须属于导入的目标课程；其余列可空，
 * 空值按默认口径落库：重要度 3、掌握阈值 60、四类标记均为否。</p>
 */
@Data
public class KnowledgePointImportRow {

    @ExcelProperty(value = "章节号", index = 0)
    private String chapterNo;

    @ExcelProperty(value = "知识点名称", index = 1)
    private String kpName;

    @ExcelProperty(value = "知识点编码", index = 2)
    private String kpCode;

    @ExcelProperty(value = "重要度(1-5)", index = 3)
    private String importance;

    @ExcelProperty(value = "是否重点(是/否)", index = 4)
    private String isKey;

    @ExcelProperty(value = "是否难点(是/否)", index = 5)
    private String isHard;

    @ExcelProperty(value = "是否考点(是/否)", index = 6)
    private String isExamPoint;

    @ExcelProperty(value = "是否易错点(是/否)", index = 7)
    private String isErrorProne;

    @ExcelProperty(value = "掌握阈值(0-100)", index = 8)
    private String masteryThreshold;
}
