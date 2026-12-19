package com.edu.aitutor.module.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Excel 批量导入结果：逐行返回失败原因，成功行已落库，不因个别失败整批回滚。
 */
@Data
public class UserImportResultVO {

    /** 解析到的数据行数（不含表头） */
    private int total;

    /** 成功创建数量 */
    private int success;

    /** 失败明细 */
    private List<Failure> failures = new ArrayList<>();

    public void addFailure(int row, String userNo, String reason) {
        failures.add(new Failure(row, userNo, reason));
    }

    @Data
    @AllArgsConstructor
    public static class Failure {

        /** Excel 行号，表头为第 1 行 */
        private int row;

        private String userNo;

        private String reason;
    }
}
