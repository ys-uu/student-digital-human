package com.edu.aitutor.module.courseguide;

import com.alibaba.excel.EasyExcel;
import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.framework.security.LoginUser;
import com.edu.aitutor.framework.security.PermissionService;
import com.edu.aitutor.module.courseguide.KnowledgePointAdminMapper.KnowledgePointScope;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 知识点维护：批量导入、标签调整、章节新增与自建课范围校验。
 */
@ExtendWith(MockitoExtension.class)
class KnowledgePointAdminServiceTest {

    @Mock
    private KnowledgePointAdminMapper mapper;
    @Mock
    private PermissionService permissionService;

    @InjectMocks
    private KnowledgePointAdminService service;

    @BeforeEach
    void setUpSecurityContext() {
        LoginUser principal = new LoginUser(2L, "T20001", null, 1, List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("章节号不属于课程时该行失败，其余行照常导入")
    void import_partial_failure_when_chapter_missing() throws Exception {
        allowAdmin();
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);
        when(mapper.findChapterByNo(1L, null, "9.9")).thenReturn(null);
        when(mapper.findChapterByNo(1L, null, "1.1")).thenReturn(11L);
        when(mapper.countSameName(1L, null, 11L, "集合的概念")).thenReturn(0);
        when(mapper.maxSortOrder(1L, null, 11L)).thenReturn(3);

        KnowledgePointImportResult result = service.importKnowledgePoints(1L, false, excel(
                row("9.9", "不存在的章节", null, null),
                row("1.1", "集合的概念", "5", "是")));

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getSuccess()).isEqualTo(1);
        assertThat(result.getFailures()).hasSize(1);
        assertThat(result.getFailures().get(0).row()).isEqualTo(2);
        assertThat(result.getFailures().get(0).reason()).contains("不属于当前课程");
        verify(mapper).insertKnowledgePoint(eq(1L), isNull(), eq(11L), eq(null), eq("集合的概念"),
                eq(1), eq(0), eq(0), eq(0), eq(5), eq(60), eq(4));
    }

    @Test
    @DisplayName("文件内同名知识点只写入第一条，第二条失败")
    void import_rejects_duplicate_name_in_file() throws Exception {
        allowAdmin();
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);
        when(mapper.findChapterByNo(1L, null, "1.1")).thenReturn(11L);
        when(mapper.countSameName(1L, null, 11L, "集合的概念")).thenReturn(0);
        when(mapper.maxSortOrder(1L, null, 11L)).thenReturn(0);

        KnowledgePointImportResult result = service.importKnowledgePoints(1L, false, excel(
                row("1.1", "集合的概念", null, null),
                row("1.1", "集合的概念", null, null)));

        assertThat(result.getSuccess()).isEqualTo(1);
        assertThat(result.getFailures()).hasSize(1);
        assertThat(result.getFailures().get(0).reason()).contains("重复");
    }

    @Test
    @DisplayName("库中已存在同名知识点时拒绝写入")
    void import_rejects_existing_name() throws Exception {
        allowAdmin();
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);
        when(mapper.findChapterByNo(1L, null, "1.1")).thenReturn(11L);
        when(mapper.countSameName(1L, null, 11L, "集合的概念")).thenReturn(1);

        KnowledgePointImportResult result = service.importKnowledgePoints(1L, false, excel(
                row("1.1", "集合的概念", null, null)));

        assertThat(result.getSuccess()).isZero();
        assertThat(result.getFailures().get(0).reason()).contains("已存在同名知识点");
        verify(mapper, never()).insertKnowledgePoint(any(), any(), anyLong(), any(), any(),
                anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("Word 表格文件按表头映射后导入成功")
    void import_docx_reads_first_table() throws Exception {
        allowAdmin();
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);
        when(mapper.findChapterByNo(1L, null, "1")).thenReturn(11L);
        when(mapper.countSameName(1L, null, 11L, "集合的概念")).thenReturn(0);
        when(mapper.maxSortOrder(1L, null, 11L)).thenReturn(0);

        KnowledgePointImportResult result = service.importKnowledgePoints(1L, false, docx(new String[][]{
                {"章节号", "知识点名称", "知识点编码", "重要度(1-5)", "是否重点(是/否)",
                        "是否难点(是/否)", "是否考点(是/否)", "是否易错点(是/否)", "掌握阈值(0-100)"},
                {"1", "集合的概念", "KP-1-01", "5", "是", "否", "是", "否", "70"}}));

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getSuccess()).isEqualTo(1);
        verify(mapper).insertKnowledgePoint(eq(1L), isNull(), eq(11L), eq("KP-1-01"), eq("集合的概念"),
                eq(1), eq(0), eq(1), eq(0), eq(5), eq(70), eq(1));
    }

    @Test
    @DisplayName("不支持的文件类型直接拒绝")
    void import_rejects_unsupported_extension() {
        allowAdmin();
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);
        MockMultipartFile file = new MockMultipartFile("file", "kp.csv", "text/csv", "章节号".getBytes());

        assertThatThrownBy(() -> service.importKnowledgePoints(1L, false, file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只支持");
    }

    @Test
    @DisplayName("自建课导入按自建课范围校验归属并写入 custom_course_id")
    void import_custom_course_uses_custom_scope() throws Exception {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(mapper.findCustomCourseTeacher(5L)).thenReturn(2L);
        when(mapper.findChapterByNo(null, 5L, "1")).thenReturn(21L);
        when(mapper.countSameName(null, 5L, 21L, "集合的概念")).thenReturn(0);
        when(mapper.maxSortOrder(null, 5L, 21L)).thenReturn(0);

        KnowledgePointImportResult result = service.importKnowledgePoints(5L, true, excel(
                row("1", "集合的概念", "5", "是")));

        assertThat(result.getSuccess()).isEqualTo(1);
        verify(mapper).insertKnowledgePoint(isNull(), eq(5L), eq(21L), eq(null), eq("集合的概念"),
                eq(1), eq(0), eq(0), eq(0), eq(5), eq(60), eq(1));
    }

    @Test
    @DisplayName("任课教师可调整自己课程知识点的标签与重要度")
    void updateTags_owner_teacher_success() {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(mapper.findKnowledgePointScope(5L)).thenReturn(new KnowledgePointScope(1L, null));
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);

        service.updateTags(5L, new KnowledgePointTagUpdateRequest(true, false, true, false, 4));

        verify(mapper).updateTags(5L, 1, 0, 1, 0, 4);
    }

    @Test
    @DisplayName("非任课教师调整标签时拒绝且不写库")
    void updateTags_rejects_teacher_of_other_course() {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(mapper.findKnowledgePointScope(5L)).thenReturn(new KnowledgePointScope(1L, null));
        when(mapper.findCourseTeacher(1L)).thenReturn(3L);

        assertThatThrownBy(() -> service.updateTags(5L,
                new KnowledgePointTagUpdateRequest(true, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只能维护自己任课课程");
        verify(mapper, never()).updateTags(anyLong(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("其他教师调整自建课知识点标签时拒绝")
    void updateTags_rejects_other_teacher_on_custom_course() {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(mapper.findKnowledgePointScope(6L)).thenReturn(new KnowledgePointScope(null, 5L));
        when(mapper.findCustomCourseTeacher(5L)).thenReturn(3L);

        assertThatThrownBy(() -> service.updateTags(6L,
                new KnowledgePointTagUpdateRequest(true, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只能维护自己任课课程");
        verify(mapper, never()).updateTags(anyLong(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("知识点不存在时抛 404 业务异常")
    void updateTags_missing_point_throws_not_found() {
        when(mapper.findKnowledgePointScope(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateTags(99L,
                new KnowledgePointTagUpdateRequest(true, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("知识点不存在");
        verify(mapper, never()).updateTags(anyLong(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("重要度超出 1～5 时拒绝更新")
    void updateTags_rejects_importance_out_of_range() {
        allowAdmin();
        when(mapper.findKnowledgePointScope(5L)).thenReturn(new KnowledgePointScope(1L, null));
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);

        assertThatThrownBy(() -> service.updateTags(5L,
                new KnowledgePointTagUpdateRequest(null, null, null, null, 6)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("重要度必须在 1～5 之间");
        verify(mapper, never()).updateTags(anyLong(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("知识点列表按课程校验权限并透传去空格的筛选条件")
    void listKnowledgePoints_checks_permission_and_trims_keyword() {
        allowAdmin();
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);
        when(mapper.listKnowledgePoints(1L, null, 11L, "集合")).thenReturn(List.of());

        List<KnowledgePointAdminMapper.KnowledgePointRow> rows =
                service.listKnowledgePoints(1L, false, 11L, "  集合  ");

        assertThat(rows).isEmpty();
        verify(mapper).listKnowledgePoints(1L, null, 11L, "集合");
    }

    @Test
    @DisplayName("自建课可新增章节，去掉首尾空格后按当前最大序号追加")
    void addChapter_creates_chapter_for_custom_course() {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(mapper.findCustomCourseTeacher(5L)).thenReturn(2L);
        when(mapper.countChapterNo(null, 5L, "1")).thenReturn(0);
        when(mapper.maxChapterSort(null, 5L)).thenReturn(0);

        service.addChapter(5L, true, new ChapterCreateRequest(" 1 ", " 绪论 "));

        verify(mapper).insertChapter(isNull(), eq(5L), eq("1"), eq("绪论"), eq(1));
    }

    @Test
    @DisplayName("章节号重复时拒绝新增")
    void addChapter_rejects_duplicate_chapter_no() {
        allowAdmin();
        when(mapper.findCourseTeacher(1L)).thenReturn(2L);
        when(mapper.countChapterNo(1L, null, "1")).thenReturn(1);

        assertThatThrownBy(() -> service.addChapter(1L, false, new ChapterCreateRequest("1", "绪论")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已存在");
        verify(mapper, never()).insertChapter(any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("非自建课归属教师不能查看该自建课章节")
    void listChapters_custom_course_rejects_non_owner() {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(mapper.findCustomCourseTeacher(5L)).thenReturn(3L);

        assertThatThrownBy(() -> service.listChapters(5L, true))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只能维护自己任课课程");
    }

    // ==================== 辅助 ====================

    private MockMultipartFile docx(String[][] cells) throws IOException {
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFTable table = document.createTable(cells.length, cells[0].length);
            for (int r = 0; r < cells.length; r++) {
                for (int c = 0; c < cells[r].length; c++) {
                    table.getRow(r).getCell(c).setText(cells[r][c]);
                }
            }
            document.write(out);
            return new MockMultipartFile("file", "kp.docx",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    out.toByteArray());
        }
    }

    private void allowAdmin() {
        when(permissionService.hasRole("admin")).thenReturn(true);
    }

    private KnowledgePointImportRow row(String chapterNo, String kpName, String importance, String isKey) {
        KnowledgePointImportRow row = new KnowledgePointImportRow();
        row.setChapterNo(chapterNo);
        row.setKpName(kpName);
        row.setImportance(importance);
        row.setIsKey(isKey);
        return row;
    }

    private MockMultipartFile excel(KnowledgePointImportRow... rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, KnowledgePointImportRow.class).sheet("知识点").doWrite(List.of(rows));
        return new MockMultipartFile("file", "kp.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
    }
}
