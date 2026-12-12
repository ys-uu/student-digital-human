package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.module.homework.model.HomeworkData;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Slf4j
@Component
class HomeworkViewAssembler {
    private final ObjectMapper json;

    HomeworkViewAssembler(ObjectMapper json) {
        this.json = json;
    }

    Object options(long questionId, String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return json.readTree(value);
        } catch (JacksonException exception) {
            // Jackson 的异常消息可能包含选项原文，日志只保留堆栈帧。
            var safeException = new IllegalArgumentException("选项 JSON 无法解析");
            safeException.setStackTrace(exception.getStackTrace());
            log.warn("题目选项解析失败 questionId={} exceptionType={}",
                    questionId, exception.getClass().getSimpleName(), safeException);
            return null;
        }
    }

    Course course(HomeworkData.Course row) {
        return new Course(id(row.id()), row.courseName(), id(row.classId()), row.className());
    }

    BankQuestion bank(HomeworkData.Question q, boolean reveal, boolean locked) {
        return new BankQuestion(id(q.id()), id(q.courseId()), id(q.kpId()), q.questionType(), q.difficulty(),
                q.content(), options(q.id(), q.options()), reveal ? q.answer() : null, reveal ? q.analysis() : null, locked);
    }

    Detail detail(HomeworkData.Assignment row, List<HomeworkData.Item> questions, List<HomeworkData.Response> responses,
                  HomeworkData.Submission submission, boolean reveal, boolean canAnswer, boolean locked, LocalDateTime now) {
        var distribution = questions.stream().collect(Collectors.groupingBy(
                HomeworkData.Item::difficulty, TreeMap::new, Collectors.counting()));
        List<String> kpIds = questions.stream().map(HomeworkData.Item::kpId).filter(Objects::nonNull)
                .distinct().map(HomeworkRules::id).toList();
        return new Detail(id(row.id()), new Course(id(row.courseId()), row.courseName(), id(row.classId()), null),
                row.title(), row.description(), row.homeworkType(), atZone(row.publishAt()), atZone(row.deadline()),
                row.estimatedMinutes(), row.allowLate(), reveal && submission == null
                ? row.status() : HomeworkAccess.displayStatus(row.status(), row.deadline(), now),
                canAnswer, locked, max(questions), items(questions, responses, reveal), new Analysis(distribution, kpIds),
                submission(submission));
    }

    List<Item> items(List<HomeworkData.Item> questions, List<HomeworkData.Response> responses, boolean reveal) {
        Map<Long, HomeworkData.Response> byId = responses.stream()
                .collect(Collectors.toMap(HomeworkData.Response::questionId, response -> response));
        return questions.stream().map(q -> {
            HomeworkData.Response a = byId.get(q.questionId());
            return new Item(id(q.questionId()), id(q.kpId()), q.questionType(), q.difficulty(), q.content(),
                    options(q.questionId(), q.options()), q.score(), q.sortOrder(), q.requireGuide(), a == null ? null : a.userAnswer(),
                    a == null ? null : a.isCorrect(), a == null ? null : a.score(),
                    reveal ? q.answer() : null, reveal ? q.analysis() : null);
        }).toList();
    }

    Submission submission(HomeworkData.Submission s) {
        if (s == null) return null;
        return new Submission(id(s.id()), id(s.homeworkId()), id(s.userId()), s.studentName(), s.submitStatus(),
                atZone(s.startAt()), atZone(s.submitAt()), s.objectiveScore(), s.subjectiveScore(),
                s.totalScore(), s.gradeStatus(), s.teacherComment());
    }

    static BigDecimal max(List<HomeworkData.Item> questions) {
        return questions.stream().map(HomeworkData.Item::score).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
