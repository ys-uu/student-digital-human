package com.edu.aitutor.module.courseguide;

import com.edu.aitutor.common.BusinessException;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Word 表格解析：表头定位、列顺序无关与异常提示。
 */
class KnowledgePointDocxParserTest {

    @Test
    @DisplayName("跳过标题行定位表头，列顺序不影响映射")
    void parse_locates_header_and_maps_by_name() throws Exception {
        byte[] bytes = docx(new String[][]{
                {"知识点清单", "", "", "", ""},
                {"知识点名称", "章节号", "重要度（1-5）", "是否重点(是/否)", "掌握阈值"},
                {"集合的概念", "1", "5", "是", "70"}});

        List<KnowledgePointImportRow> rows = KnowledgePointDocxParser.parse(new ByteArrayInputStream(bytes));

        assertThat(rows).hasSize(1);
        KnowledgePointImportRow row = rows.get(0);
        assertThat(row.getChapterNo()).isEqualTo("1");
        assertThat(row.getKpName()).isEqualTo("集合的概念");
        assertThat(row.getImportance()).isEqualTo("5");
        assertThat(row.getIsKey()).isEqualTo("是");
        assertThat(row.getMasteryThreshold()).isEqualTo("70");
    }

    @Test
    @DisplayName("缺少章节号或知识点名称列时给出明确提示")
    void parse_without_required_header_throws() throws Exception {
        byte[] bytes = docx(new String[][]{
                {"知识点名称", "重要度"},
                {"集合的概念", "5"}});

        assertThatThrownBy(() -> KnowledgePointDocxParser.parse(new ByteArrayInputStream(bytes)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未找到表头");
    }

    @Test
    @DisplayName("文档中没有表格时提示放入表格")
    void parse_without_table_throws() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XWPFDocument document = new XWPFDocument()) {
            document.createParagraph().createRun().setText("只有文字，没有表格");
            document.write(out);
        }

        assertThatThrownBy(() -> KnowledgePointDocxParser.parse(new ByteArrayInputStream(out.toByteArray())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("没有表格");
    }

    @Test
    @DisplayName("非 Word 文件给出格式提示")
    void parse_invalid_file_throws() {
        assertThatThrownBy(() -> KnowledgePointDocxParser.parse(
                new ByteArrayInputStream("not a docx".getBytes())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("读取 Word 文件失败");
    }

    private byte[] docx(String[][] cells) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XWPFDocument document = new XWPFDocument()) {
            XWPFTable table = document.createTable(cells.length, cells[0].length);
            for (int r = 0; r < cells.length; r++) {
                for (int c = 0; c < cells[r].length; c++) {
                    table.getRow(r).getCell(c).setText(cells[r][c]);
                }
            }
            document.write(out);
        }
        return out.toByteArray();
    }
}
