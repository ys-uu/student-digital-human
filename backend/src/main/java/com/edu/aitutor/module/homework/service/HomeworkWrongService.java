package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.mapper.HomeworkWrongMapper;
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

    public HomeworkWrongService(HomeworkWrongMapper mapper) {
        this.mapper = mapper;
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
}
