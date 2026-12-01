package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.mapper.HomeworkWrongMapper;
import com.edu.aitutor.module.homework.model.HomeworkData;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Service
@Transactional(readOnly = true)
public class HomeworkWrongService {
    private final HomeworkWrongMapper mapper;
    private final HomeworkViewAssembler views;

    public HomeworkWrongService(HomeworkWrongMapper mapper, HomeworkViewAssembler views) {
        this.mapper = mapper;
        this.views = views;
    }

    public PageResult<WrongItem> list(long student, Long course, Integer mastery, int page, int size) {
        List<WrongItem> rows = mapper.list(student, course, mastery, size, (page - 1L) * size).stream()
                .map(w -> new WrongItem(id(w.id()), id(w.questionId()), id(w.courseId()), w.courseName(), id(w.kpId()),
                        w.kpName(), w.content(), w.userAnswer(), w.answer(), w.analysis(), w.wrongCount(), w.masteryStatus(),
                        atZone(w.lastWrongAt()))).toList();
        return new PageResult<>(mapper.count(student, course, mastery), rows);
    }

    public WrongStats stats(long student, Long course) {
        long[] counts = new long[3];
        mapper.statistics(student, course).forEach(row -> counts[row.masteryStatus()] = row.count());
        return new WrongStats(counts[0] + counts[1] + counts[2], counts[0], counts[1], counts[2]);
    }

    @Transactional
    public void resolve(long student, long wrongId) {
        requireWrong(student, wrongId);
        mapper.resolve(student, wrongId, now());
    }

    public List<BankQuestion> similar(long student, long wrongId) {
        long origin = requireWrong(student, wrongId).questionId();
        return mapper.similar(student, origin).stream().map(q -> views.bank(q, false, false)).toList();
    }

    @Transactional
    public AnswerResult practice(long student, long wrongId, long questionId, String answer) {
        long origin = requireWrong(student, wrongId).questionId();
        HomeworkData.Question q = mapper.similar(student, origin).stream().filter(row -> row.id() == questionId)
                .findFirst().orElseThrow(() -> notFound("找不到可练习的同类题"));
        int correct = matches(q.questionType(), q.answer(), answer) ? 1 : 0;
        BigDecimal score = BigDecimal.valueOf(correct);
        mapper.recordPractice(student, q, answer, correct, score, now());
        return new AnswerResult(id(q.id()), correct, score, q.analysis());
    }

    private HomeworkData.WrongItem requireWrong(long student, long wrongId) {
        var item = mapper.wrong(student, wrongId);
        if (item == null) throw notFound("找不到可访问的错题");
        return item;
    }
}
