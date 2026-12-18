package com.edu.aitutor.module.courseguide;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 知识点批量导入结果：逐行返回失败原因，成功行已落库，不因个别失败整批回滚。
 */
@Data
public class KnowledgePointImportResult {

    /** 参与校验的数据行数（不含整行空白） */
    private int total;
    /** 成功写入行数 */
    private int success;
    /** 失败明细 */
    private List<Failure> failures = new ArrayList<>();

    public void addFailure(int row, String kpName, String reason) {
        failures.add(new Failure(row, kpName == null ? "" : kpName, reason));
    }

    /** Excel 行号从 1 开始，第 1 行为表头 */
    public record Failure(int row, String kpName, String reason) {
    }
}
