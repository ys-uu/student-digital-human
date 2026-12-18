package com.edu.aitutor.module.courseguide;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.courseguide.CourseGuideData.ChapterNode;
import com.edu.aitutor.module.courseguide.CourseGuideData.ChapterRow;
import com.edu.aitutor.module.courseguide.CourseGuideData.CourseListItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 课程导学：章节树组装、课程不存在、关键词与分页参数处理。
 */
@ExtendWith(MockitoExtension.class)
class CourseGuideServiceTest {

    @Mock
    private CourseGuideMapper mapper;

    @InjectMocks
    private CourseGuideService service;

    @Test
    @DisplayName("章节按 parentId 组装成多层树")
    void chapters_build_tree_by_parent_id() {
        when(mapper.listChapters(2L)).thenReturn(List.of(
                chapter(1L, null, "第1章", 1),
                chapter(2L, 1L, "1.1 函数", 1),
                chapter(3L, 1L, "1.2 极限", 2),
                chapter(4L, 2L, "1.1.1 定义域", 1)));

        List<ChapterNode> tree = service.chapters(2L);

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).chapterName()).isEqualTo("第1章");
        assertThat(tree.get(0).children()).hasSize(2);
        assertThat(tree.get(0).children().get(0).children()).hasSize(1);
        assertThat(tree.get(0).children().get(0).children().get(0).chapterName()).isEqualTo("1.1.1 定义域");
    }

    @Test
    @DisplayName("课程不存在时抛 404 业务异常")
    void detail_missing_throws_not_found() {
        when(mapper.findCourseDetail(999999L)).thenReturn(null);

        assertThatThrownBy(() -> service.detail(999999L))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("关键词去空格后透传，页码换算成 offset")
    void list_courses_strips_keyword_and_converts_page_to_offset() {
        when(mapper.listCourses("高数", null, 10L, 5)).thenReturn(List.of());
        when(mapper.countCourses("高数", null)).thenReturn(0L);

        PageResult<CourseListItem> page = service.listCourses("  高数  ", null, 3, 5);

        assertThat(page).hasFieldOrPropertyWithValue("total", 0L);
        verify(mapper).listCourses("高数", null, 10L, 5);
        verify(mapper).countCourses("高数", null);
    }

    private ChapterRow chapter(long id, Long parentId, String name, int sortOrder) {
        return new ChapterRow(id, 2L, String.valueOf(id), name, parentId, sortOrder, 30);
    }
}
