package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.module.homework.dto.HomeworkForms.Answer;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Draft;
import com.edu.aitutor.module.homework.mapper.HomeworkMapper;
import com.edu.aitutor.module.homework.mapper.HomeworkSubmissionMapper;
import com.edu.aitutor.module.homework.mapper.HomeworkWrongMapper;
import com.edu.aitutor.module.homework.model.HomeworkData;
import com.edu.aitutor.module.homework.vo.HomeworkViews.AnswerResult;
import com.edu.aitutor.module.homework.vo.HomeworkViews.Detail;
import com.edu.aitutor.module.homework.vo.HomeworkViews.Submission;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Slf4j
@Service
@Transactional(readOnly = true)
public class StudentHomeworkWorkService {
    private final HomeworkMapper homework;
    private final HomeworkSubmissionMapper submissions;
    private final HomeworkWrongMapper wrong;
    private final HomeworkAccess access;
    private final HomeworkViewAssembler views;

    public StudentHomeworkWorkService(HomeworkMapper homework, HomeworkSubmissionMapper submissions,
                                      HomeworkWrongMapper wrong, HomeworkAccess access, HomeworkViewAssembler views) {
        this.homework = homework;
        this.submissions = submissions;
        this.wrong = wrong;
        this.access = access;
        this.views = views;
    }

    public Detail detail(long student, long homeworkId) {
        LocalDateTime now = now();
        var row = access.student(homeworkId, student, now);
        var submission = submissions.studentSubmission(homeworkId, student);
        boolean completed = submission != null && submission.isSubmitted();
        List<HomeworkData.Item> items = homework.items(homeworkId);
        List<HomeworkData.Response> answers = submission == null ? List.of() : submissions.answers(submission.id());
        return views.detail(row, items, answers, submission, completed,
                !completed && !items.isEmpty() && HomeworkAccess.canAnswer(row, now), false, now);
    }

    public Submission submission(long student, long homeworkId) {
        access.student(homeworkId, student, now());
        return views.submission(submissions.studentSubmission(homeworkId, student));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Submission start(long student, long homeworkId) {
        access.student(homeworkId, student, now());
        access.lock(homeworkId);
        LocalDateTime now = now();
        var row = access.student(homeworkId, student, now);
        var submission = submissions.studentSubmission(homeworkId, student);
        if (submission != null && submission.submitStatus() > 0) {
            log.info("开始作答复用已有记录 homeworkId={} submissionId={} studentId={}", homeworkId, submission.id(), student);
            return views.submission(submission);
        }
        requireOpen(row, now);
        if (homework.items(homeworkId).isEmpty()) throw invalid("这份作业暂无可作答的题目");
        submissions.start(homeworkId, student, now);
        Submission started = views.submission(submissions.studentSubmission(homeworkId, student));
        log.info("开始作答成功 homeworkId={} submissionId={} studentId={}",
                homeworkId, started == null ? null : started.submissionId(), student);
        return started;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AnswerResult answer(long student, long submissionId, Answer answer) {
        HomeworkData.Submission submission = lockSubmission(student, submissionId);
        LocalDateTime now = now();
        var row = access.student(submission.homeworkId(), student, now);
        var item = homework.items(row.id()).stream().filter(q -> q.questionId() == answer.questionId())
                .findFirst().orElseThrow(() -> invalid("题目不属于这份作业"));
        var previous = submissions.answers(submissionId).stream().filter(a -> a.questionId() == item.questionId())
                .findFirst().orElse(null);
        if (previous != null && previous.isCorrect() != null) {
            if (answer.isFinal() == 1 && Objects.equals(previous.userAnswer(), answer.userAnswer())) {
                log.info("逐题提交复用已有记录 submissionId={} questionId={} studentId={}", submissionId, item.questionId(), student);
                return new AnswerResult(id(item.questionId()), previous.isCorrect(), previous.score(),
                        submission.isSubmitted() ? item.analysis() : null);
            }
            throw invalid("这道题已经提交");
        }
        if (submission.submitStatus() != 1) throw invalid("作业已提交，无法继续修改");
        requireOpen(row, now);

        AnswerResult result = saveAnswer(student, submissionId, row.homeworkType(), item, previous, answer, now);
        log.info("记录作答成功 submissionId={} questionId={} studentId={} isFinal={} correct={}",
                submissionId, item.questionId(), student, answer.isFinal(), result.isCorrect());
        return result;
    }

    private AnswerResult saveAnswer(long student, long submissionId, int type, HomeworkData.Item item,
                                    HomeworkData.Response previous, Answer answer, LocalDateTime now) {
        Integer correct = null;
        BigDecimal score = null;
        if (answer.isFinal() == 1) {
            if (answer.userAnswer().isBlank()) throw invalid("填写答案后才能逐题提交，跳过本题可直接交卷");
            correct = judge(item, answer.userAnswer());
            score = score(item, correct);
        }

        long recordId;
        if (previous == null) {
            var key = new HomeworkData.GeneratedKey();
            submissions.insertAnswer(key, submissionId, student, item, type == 2 ? 4 : 1,
                    answer, correct, score, now);
            recordId = key.getId();
        } else {
            submissions.updateAnswer(previous.id(), answer, correct, score, now);
            recordId = previous.id();
        }
        if (correct != null && correct == 0) {
            wrong.addWrong(student, item.questionId(), item.kpId(), recordId, now);
        }
        return new AnswerResult(id(item.questionId()), correct, score, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Submission submit(long student, long submissionId, List<Draft> drafts) {
        HomeworkData.Submission submission = lockSubmission(student, submissionId);
        LocalDateTime now = now();
        var row = access.student(submission.homeworkId(), student, now);
        if (submission.isSubmitted()) {
            log.info("提交作业复用已有记录 homeworkId={} submissionId={} studentId={}", row.id(), submissionId, student);
            return views.submission(submission);
        }
        if (submission.submitStatus() != 1) throw invalid("请先开始作答");
        requireOpen(row, now);

        List<HomeworkData.Item> items = homework.items(row.id());
        if (drafts != null && !drafts.isEmpty()) {
            saveDrafts(student, submissionId, row.homeworkType(), items, drafts, now);
        }
        Map<Long, HomeworkData.Response> answers = submissions.answers(submissionId).stream()
                .collect(Collectors.toMap(HomeworkData.Response::questionId, value -> value));
        BigDecimal objective = BigDecimal.ZERO;
        boolean pending = false;
        int wrongCount = 0;
        int pendingCount = 0;
        for (HomeworkData.Item item : items) {
            var a = answers.get(item.questionId());
            if (a == null) continue;
            Integer correct = a.isCorrect();
            BigDecimal score = a.score();
            if (correct == null) {
                correct = judge(item, a.userAnswer());
                score = score(item, correct);
                submissions.finalizeDraft(a.id(), correct, score, now);
                if (correct == 0 && a.userAnswer() != null && !a.userAnswer().isBlank()) {
                    wrong.addWrong(student, item.questionId(), item.kpId(), a.id(), now);
                }
            }
            if (correct == 3) {
                pending = true;
                pendingCount++;
            }
            if (correct == 0 && a.userAnswer() != null && !a.userAnswer().isBlank()) wrongCount++;
            if (score != null) objective = objective.add(score);
        }
        long elapsed = submission.startAt() == null ? 0 : Duration.between(submission.startAt(), now).toSeconds();
        int status = row.deadline().isAfter(now) ? 2 : 3;
        submissions.submit(submissionId, status, now, (int) Math.max(0, Math.min(Integer.MAX_VALUE, elapsed)),
                objective, pending ? null : objective, pending ? 0 : 1);
        Submission submitted = views.submission(submissions.submission(submissionId));
        log.info("提交作业成功 homeworkId={} submissionId={} studentId={} objectiveScore={} wrongCount={} pendingCount={}",
                row.id(), submissionId, student, objective, wrongCount, pendingCount);
        return submitted;
    }

    private void saveDrafts(long student, long submissionId, int type, List<HomeworkData.Item> items,
                            List<Draft> drafts, LocalDateTime now) {
        Map<Long, HomeworkData.Item> byId = items.stream().collect(Collectors.toMap(HomeworkData.Item::questionId, q -> q));
        Map<Long, HomeworkData.Response> previous = submissions.answers(submissionId).stream()
                .collect(Collectors.toMap(HomeworkData.Response::questionId, a -> a));
        var seen = new HashSet<Long>();
        for (Draft draft : drafts) {
            var q = byId.get(draft.questionId());
            if (q == null || !seen.add(draft.questionId())) throw invalid("存在重复或不属于作业的题目");
            var a = previous.get(draft.questionId());
            if (a != null && a.isCorrect() != null) throw invalid("不能修改已逐题提交的答案");
            var answer = new Answer(draft.questionId(), draft.userAnswer(), null, null, 0);
            saveAnswer(student, submissionId, type, q, a, answer, now);
        }
    }

    private HomeworkData.Submission lockSubmission(long student, long id) {
        var submission = requireOwnSubmission(student, id);
        access.student(submission.homeworkId(), student, now());
        access.lock(submission.homeworkId());
        return requireOwnSubmission(student, id);
    }

    private HomeworkData.Submission requireOwnSubmission(long student, long id) {
        var submission = submissions.submission(id);
        if (submission == null || submission.userId() != student) throw notFound("找不到可访问的提交记录");
        return submission;
    }

    private void requireOpen(HomeworkData.Assignment row, LocalDateTime now) {
        if (!HomeworkAccess.canAnswer(row, now)) throw invalid("作业已截止，无法继续作答或交卷");
    }

    private int judge(HomeworkData.Item item, String answer) {
        if (answer == null || answer.isBlank()) return 0;
        if (!item.isObjective()) return 3;
        return matches(item.questionType(), item.answer(), answer) ? 1 : 0;
    }

    private BigDecimal score(HomeworkData.Item q, int correct) {
        return switch (correct) {
            case 1 -> q.score();
            case 3 -> null;
            default -> BigDecimal.ZERO;
        };
    }
}
