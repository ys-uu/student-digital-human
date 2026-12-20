package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.mapper.HomeworkWrongMapper;
import com.edu.aitutor.module.homework.model.HomeworkData;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Slf4j
@Service
@Transactional(readOnly = true)
public class HomeworkWrongService {
    private final HomeworkWrongMapper mapper;
    private final HomeworkViewAssembler views;

    HomeworkWrongService(HomeworkWrongMapper mapper, HomeworkViewAssembler views) {
        this.views = views;
        this.mapper = mapper;
    }

    public PageResult<WrongItem> list(long student, Long course, Long kp, Integer mastery, int page, int size) {
        List<WrongItem> rows = mapper.list(student, course, kp, mastery, size, (page - 1L) * size).stream()
                .map(w -> new WrongItem(id(w.id()), id(w.questionId()), id(w.courseId()), w.courseName(), id(w.kpId()),
                        w.kpName(), w.content(), w.questionType(), views.options(w.questionId(), w.options()),
                        w.userAnswer(), w.answer(), w.analysis(), w.wrongCount(), w.masteryStatus(),
                        atZone(w.lastWrongAt()))).toList();
        return new PageResult<>(mapper.count(student, course, kp, mastery), rows);
    }

    public WrongStats stats(long student, Long course, Long kp) {
        long[] counts = new long[3];
        mapper.statistics(student, course, kp).forEach(row -> counts[row.masteryStatus()] = row.count());
        return new WrongStats(counts[0] + counts[1] + counts[2], counts[0], counts[1], counts[2]);
    }

    @Transactional
    public void resolve(long student, long wrongId) {
        setMastery(student, wrongId, 2);
    }

    @Transactional
    public void setMastery(long student, long wrongId, int status) {
        if (status < 0 || status > 2) throw invalid("错题状态无效");
        var item = mapper.wrong(student, wrongId);
        if (item == null) throw notFound("找不到可访问的错题");
        mapper.setMastery(student, wrongId, status, now());
        log.info("更新错题复习状态 wrongId={} studentId={} status={}", wrongId, student, status);
    }

    public List<Topic> topics(long student) {
        return mapper.topics(student);
    }

    private HomeworkData.WrongItem source(long student, long question) {
        var origin = mapper.source(student, question);
        if (origin == null) throw notFound("找不到可访问的错题");
        return origin;
    }

    public List<PracticeItem> practice(long student, long question, boolean similar, int limit) {
        var origin = source(student, question);
        return mapper.practice(student, question, similar, limit).stream()
                .map(q -> new PracticeItem(id(q.id()), q.questionType(), q.difficulty(), q.content(),
                        views.options(q.id(), q.options()), origin.kpName())).toList();
    }

    @Transactional
    public PracticeResult submitPractice(long student, long question, long target, String answer) {
        source(student, question);
        var q = mapper.practice(student, question, target != question, 20).stream()
                .filter(item -> item.id() == target).findFirst()
                .orElseThrow(() -> notFound("练习题不可用，请重新选题"));
        boolean correct = matches(q.questionType(), q.answer(), answer);
        var key = new HomeworkData.GeneratedKey();
        var time = now();
        mapper.savePractice(key, student, q, answer, correct ? 1 : 0, time);
        if (correct) {
            var previous = mapper.source(student, target);
            if (previous != null) mapper.setMastery(student, previous.id(), 2, time);
        } else {
            mapper.addWrong(student, target, q.kpId(), key.getId(), time);
        }
        log.info("错题练习完成 studentId={} originQuestionId={} questionId={} correct={}",
                student, question, target, correct);
        return new PracticeResult(correct, q.answer(), q.analysis());
    }
}
