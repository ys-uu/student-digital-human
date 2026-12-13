package com.edu.aitutor.module.courseguide;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.courseguide.CourseGuideData.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 课程导学服务：只读查询 + 章节树组装，不修改既有数据。
 */
@Service
public class CourseGuideService {

    private final CourseGuideMapper mapper;

    public CourseGuideService(CourseGuideMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PageResult<CourseListItem> listCourses(String keyword, Integer subjectType, int page, int size) {
        String kw = keyword == null ? "" : keyword.strip();
        long offset = (page - 1L) * size;
        List<CourseListItem> list = mapper.listCourses(kw, subjectType, offset, size);
        long total = mapper.countCourses(kw, subjectType);
        return new PageResult<>(total, list);
    }

    @Transactional(readOnly = true)
    public CourseDetail detail(long courseId) {
        CourseDetail detail = mapper.findCourseDetail(courseId);
        if (detail == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或已下线");
        }
        return detail;
    }

    @Transactional(readOnly = true)
    public List<ChapterNode> chapters(long courseId) {
        List<ChapterRow> rows = mapper.listChapters(courseId);
        Map<Long, List<ChapterRow>> byParent = rows.stream()
                .collect(Collectors.groupingBy(row -> row.parentId() == null ? 0L : row.parentId()));
        return buildTree(0L, byParent);
    }

    private List<ChapterNode> buildTree(Long parentId, Map<Long, List<ChapterRow>> byParent) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(row -> new ChapterNode(
                        row.id(), row.courseId(), row.chapterNo(), row.chapterName(), row.parentId(),
                        row.sortOrder(), row.suggestMinutes(), buildTree(row.id(), byParent)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<KnowledgePointItem> knowledgePoints(long courseId, Long chapterId) {
        return mapper.listKnowledgePoints(courseId, chapterId);
    }

    @Transactional(readOnly = true)
    public CourseMembership membership(long courseId, long userId) {
        CourseMembership membership = mapper.findMembership(courseId, userId);
        if (membership == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或已下线");
        }
        return membership;
    }
}
