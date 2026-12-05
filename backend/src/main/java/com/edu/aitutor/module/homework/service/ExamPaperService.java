package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.dto.ExamPaperQuery;
import com.edu.aitutor.module.homework.mapper.ExamPaperMapper;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Course;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Detail;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Question;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Summary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Service
public class ExamPaperService {
    private final ExamPaperMapper mapper;
    private final ObjectMapper json;

    public ExamPaperService(ExamPaperMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public PageResult<Summary> list(long studentId, ExamPaperQuery query) {
        int page = query.page() == null ? 1 : query.page();
        int size = query.pageSize() == null ? 20 : query.pageSize();
        long offset = (page - 1L) * size;
        long total = mapper.count(studentId, query);
        return new PageResult<>(total, offset < total ? mapper.list(studentId, query, size, offset) : List.of());
    }

    public List<Course> courses(long studentId) {
        return mapper.courses(studentId);
    }

    @Transactional(readOnly = true)
    public Detail detail(long studentId, long paperId) {
        var paper = mapper.detail(studentId, paperId);
        if (paper == null) {
            throw HomeworkRules.notFound("找不到可访问的试卷");
        }
        var questions = mapper.questions(paperId).stream()
                .map(row -> new Question(row.questionId(), row.sortOrder(), row.questionType(), row.content(),
                        row.options() == null ? null : json.readTree(row.options()), row.answer(), row.analysis(),
                        row.kpId() == null ? List.of() : List.of(row.kpId()), row.kpName()))
                .toList();
        return new Detail(paper.id(), paper.courseId(), paper.courseName(), paper.paperName(), paper.paperType(),
                paper.year(), paper.sourceDesc(), paper.totalScore(), paper.durationMinutes(), paper.analysisUrl(), questions);
    }
}
