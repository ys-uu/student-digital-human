package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Choice;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Form;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Grade;
import com.edu.aitutor.module.homework.mapper.HomeworkMapper;
import com.edu.aitutor.module.homework.mapper.HomeworkQuestionMapper;
import com.edu.aitutor.module.homework.mapper.HomeworkSubmissionMapper;
import com.edu.aitutor.module.homework.model.HomeworkData;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Slf4j
@Service
@Transactional(readOnly = true)
public class TeacherHomeworkService {
    private static final BigDecimal MAX_SCORE = new BigDecimal("9999.9");
    private final HomeworkMapper homework;
    private final HomeworkQuestionMapper bank;
    private final HomeworkSubmissionMapper submissions;
    private final HomeworkAccess access;
    private final HomeworkViewAssembler views;

    public TeacherHomeworkService(HomeworkMapper homework, HomeworkQuestionMapper bank,
                                  HomeworkSubmissionMapper submissions, HomeworkAccess access, HomeworkViewAssembler views) {
        this.homework = homework;
        this.bank = bank;
        this.submissions = submissions;
        this.access = access;
        this.views = views;
    }

    public List<Course> courses(long teacher) {
        return homework.courses(teacher).stream().map(views::course).toList();
    }

    public PageResult<Summary> list(long teacher, int page, int size, Long courseId, Boolean completed) {
        LocalDateTime now = now();
        List<Summary> list = homework.teacherList(teacher, courseId, completed, size, (page - 1L) * size).stream()
                .map(row -> new Summary(id(row.id()), new Course(id(row.courseId()), row.courseName(), null, null),
                        row.title(), atZone(row.deadline()), HomeworkAccess.displayStatus(row.status(), row.deadline(), now),
                        row.homeworkType(), row.submissionCount(), row.questionCount())).toList();
        return new PageResult<>(homework.teacherCount(teacher, courseId, completed), list);
    }

    public Detail detail(long teacher, long homeworkId) {
        HomeworkData.Assignment row = access.teacher(homeworkId, teacher);
        return views.detail(row, homework.items(homeworkId), List.of(), null, true, false,
                submissions.startedCount(homeworkId) > 0, now());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Detail publish(long teacher, Form form) {
        HomeworkData.Course course = access.course(form.courseId(), teacher, true);
        if (course.classId() == null || course.className() == null
                || form.classId() != null && !form.classId().equals(course.classId())) {
            throw invalid("请选择该课程的有效开课班级");
        }
        LocalDateTime now = now();
        LocalDateTime deadline = local(form.deadline());
        if (!deadline.isAfter(now)) throw invalid("作业截止时间须晚于当前时间");
        List<Choice> choices = validateChoices(form.courseId(), form.questions());
        var key = new HomeworkData.GeneratedKey();
        int type = form.homeworkType() == null ? 1 : form.homeworkType();
        homework.insert(key, teacher, course.classId(), form, type, now, deadline);
        replaceItems(key.getId(), choices);
        Detail published = detail(teacher, key.getId());
        log.info("发布作业成功 homeworkId={} classId={} teacherId={}", key.getId(), course.classId(), teacher);
        return published;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Detail edit(long teacher, long homeworkId, Form form) {
        access.teacher(homeworkId, teacher);
        access.lock(homeworkId);
        HomeworkData.Assignment current = access.teacher(homeworkId, teacher);
        if (current.courseId() != form.courseId()
                || form.classId() != null && !Objects.equals(current.classId(), form.classId())) {
            throw invalid("作业发布后不能更换课程或班级");
        }
        int type = form.homeworkType() == null ? current.homeworkType() : form.homeworkType();
        int status = form.status() == null ? current.status() : form.status();
        LocalDateTime deadline = local(form.deadline());
        if (status == 1 && (!deadline.equals(current.deadline()) || current.status() != 1) && !deadline.isAfter(now())) {
            throw invalid("重新开放或调整截止时间时，请设置未来的截止时间");
        }
        List<HomeworkData.Item> existing = homework.items(homeworkId);
        List<Choice> proposed = form.questions() == null ? null : ordered(form.questions());
        boolean changed = proposed != null && !sameItems(existing, proposed);
        if (submissions.startedCount(homeworkId) > 0 && (changed || type != current.homeworkType())) {
            throw invalid("已有学生开始作答，只能修改作业说明、截止时间、迟交设置或状态");
        }
        if (changed) {
            access.course(form.courseId(), teacher, true);
            replaceItems(homeworkId, validateChoices(form.courseId(), proposed));
        }
        homework.edit(homeworkId, form, type, deadline, status);
        Detail edited = detail(teacher, homeworkId);
        log.info("编辑作业成功 homeworkId={} teacherId={} status={}", homeworkId, teacher, status);
        return edited;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void archive(long teacher, long homeworkId) {
        access.teacher(homeworkId, teacher);
        access.lock(homeworkId);
        access.teacher(homeworkId, teacher);
        if (submissions.startedCount(homeworkId) > 0) {
            throw invalid("已有学生开始作答，可手动截止作业并保留学生记录");
        }
        homework.archive(homeworkId);
        log.info("删除作业成功 homeworkId={} teacherId={}", homeworkId, teacher);
    }

    public PageResult<Submission> submissions(long teacher, long homeworkId, int page, int size, boolean completed) {
        var assignment = access.teacher(homeworkId, teacher);
        if (!completed) {
            Long classId = assignment.classId();
            var missing = submissions.missing(homeworkId, classId, size, (page - 1L) * size);
            return new PageResult<>(submissions.missingCount(homeworkId, classId), missing);
        }
        List<Submission> list = submissions.submissions(homeworkId, size, (page - 1L) * size)
                .stream().map(views::submission).toList();
        return new PageResult<>(submissions.submittedCount(homeworkId), list);
    }

    public Review review(long teacher, long submissionId) {
        HomeworkData.Submission row = requireSubmitted(submissionId);
        access.teacher(row.homeworkId(), teacher);
        List<HomeworkData.Item> questions = homework.items(row.homeworkId());
        List<HomeworkData.Response> answers = submissions.answers(submissionId);
        return new Review(views.submission(row), views.items(questions, answers, true),
                HomeworkViewAssembler.max(questions), subjectiveMax(questions, answers));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Review grade(long teacher, long submissionId, Grade form) {
        HomeworkData.Submission row = requireSubmitted(submissionId);
        access.teacher(row.homeworkId(), teacher);
        access.lock(row.homeworkId());
        Review review = review(teacher, submissionId);
        BigDecimal objective = review.submission().objectiveScore() == null ? BigDecimal.ZERO : review.submission().objectiveScore();
        BigDecimal subjective = form.subjectiveScore();
        if (subjective == null) {
            subjective = review.submission().subjectiveScore();
            if (subjective == null && review.subjectiveMax().signum() > 0) {
                throw invalid("请填写主观题分数");
            }
            if (subjective == null) subjective = BigDecimal.ZERO;
        }
        if (subjective.compareTo(review.subjectiveMax()) > 0) throw invalid("主观题得分超过可批改分值");
        BigDecimal total = objective.add(subjective);
        if (form.totalScore() != null && form.totalScore().compareTo(total) != 0) {
            throw invalid("总分须等于客观题与主观题得分之和");
        }
        if (total.compareTo(review.maxScore()) > 0) throw invalid("总分超过作业满分");
        submissions.grade(submissionId, subjective, total, form.teacherComment());
        Review graded = review(teacher, submissionId);
        log.info("批改作业成功 submissionId={} score={} teacherId={}", submissionId, total, teacher);
        return graded;
    }

    public Statistics stats(long teacher, long homeworkId) {
        var row = access.teacher(homeworkId, teacher);
        var stat = submissions.statistics(homeworkId, row.classId());
        var items = homework.items(homeworkId);
        var counts = submissions.judgedCounts(homeworkId);
        var byQuestion = counts.stream().collect(java.util.stream.Collectors.toMap(
                HomeworkData.ErrorCount::questionId, e -> e));
        var rates = items.stream().map(item -> {
            var count = byQuestion.get(item.questionId());
            long judged = count == null ? 0 : count.judgedCount();
            long correct = count == null ? 0 : judged - count.wrongCount();
            BigDecimal rate = judged == 0 ? null : BigDecimal.valueOf(correct * 100)
                    .divide(BigDecimal.valueOf(judged), 1, RoundingMode.HALF_UP);
            return new QuestionRate(id(item.questionId()), item.sortOrder(), correct, judged, rate);
        }).toList();
        var full = items.stream().map(HomeworkData.Item::score).reduce(BigDecimal.ZERO, BigDecimal::add);
        var bands = distribution(full, submissions.finalScores(homeworkId));
        List<TopError> errors = counts.stream().filter(e -> e.wrongCount() > 0).limit(5)
                .map(e -> new TopError(id(e.questionId()), e.wrongCount(), BigDecimal.valueOf(e.wrongCount() * 100)
                        .divide(BigDecimal.valueOf(e.judgedCount()), 1, RoundingMode.HALF_UP))).toList();
        BigDecimal average = stat.avgScore() == null ? null : stat.avgScore().setScale(1, RoundingMode.HALF_UP);
        return new Statistics(stat.submitted(), stat.total(), average, stat.maxScore(), stat.minScore(), errors, bands, rates);
    }

    private HomeworkData.Submission requireSubmitted(long id) {
        HomeworkData.Submission row = submissions.submission(id);
        if (row == null || !row.isSubmitted()) throw notFound("提交记录不存在");
        return row;
    }

    private BigDecimal subjectiveMax(List<HomeworkData.Item> questions, List<HomeworkData.Response> responses) {
        var answered = new HashSet<Long>();
        responses.stream().filter(a -> a.isCorrect() != null && a.isCorrect() == 3)
                .forEach(a -> answered.add(a.questionId()));
        return questions.stream().filter(q -> answered.contains(q.questionId())).map(HomeworkData.Item::score)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<Choice> validateChoices(long courseId, List<Choice> choices) {
        if (choices == null || choices.isEmpty()) throw invalid("作业至少需要一道题");
        List<Choice> sorted = ordered(choices);
        List<Long> ids = sorted.stream().map(Choice::questionId).toList();
        if (new HashSet<>(ids).size() != ids.size()) throw invalid("题目不能重复");
        if (sorted.stream().anyMatch(choice -> choice.score().signum() <= 0)) throw invalid("每道题的分值必须大于零");
        if (bank.validIds(courseId, ids).size() != ids.size()) throw invalid("请从该课程的有效题库选题");
        BigDecimal sum = sorted.stream().map(Choice::score).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(MAX_SCORE) > 0) throw invalid("作业总分不能超过 9999.9");
        return sorted;
    }

    private List<Choice> ordered(List<Choice> choices) {
        List<Choice> sorted = new ArrayList<>(choices);
        sorted.sort(Comparator.comparing(c -> c.sortOrder() == null ? Integer.MAX_VALUE : c.sortOrder()));
        return sorted;
    }

    private boolean sameItems(List<HomeworkData.Item> existing, List<Choice> proposed) {
        if (existing.size() != proposed.size()) return false;
        for (int index = 0; index < existing.size(); index++) {
            var saved = existing.get(index);
            var choice = proposed.get(index);
            if (saved.questionId() != choice.questionId() || saved.score().compareTo(choice.score()) != 0
                    || saved.requireGuide() != guide(choice)) return false;
        }
        return true;
    }

    private void replaceItems(long homeworkId, List<Choice> choices) {
        homework.clearItems(homeworkId);
        for (int index = 0; index < choices.size(); index++) {
            Choice choice = choices.get(index);
            homework.saveItem(homeworkId, choice, index + 1, guide(choice));
        }
    }

    private int guide(Choice choice) {
        return choice.requireGuide() == null ? 0 : choice.requireGuide();
    }

    static List<ScoreBand> distribution(BigDecimal full, List<BigDecimal> scores) {
        int[] thresholds = {60, 70, 80, 90};
        String[] labels = {"低于 60%", "60%–<70%", "70%–<80%", "80%–<90%", "90%–100%"};
        long[] counts = new long[labels.length];
        if (full.signum() > 0) {
            for (BigDecimal score : scores) {
                int band = 0;
                while (band < thresholds.length &&
                        score.movePointRight(2).compareTo(full.multiply(BigDecimal.valueOf(thresholds[band]))) >= 0) {
                    band++;
                }
                counts[band]++;
            }
        }
        return java.util.stream.IntStream.range(0, labels.length)
                .mapToObj(i -> new ScoreBand(labels[i], counts[i])).toList();
    }
}
