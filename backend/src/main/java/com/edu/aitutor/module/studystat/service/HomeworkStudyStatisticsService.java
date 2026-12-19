package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.module.homework.model.HomeworkStudyData.Submission;
import com.edu.aitutor.module.homework.service.HomeworkStudyService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
public class HomeworkStudyStatisticsService {
    private final HomeworkStudyService homework;

    public HomeworkStudyStatisticsService(HomeworkStudyService homework) {
        this.homework = homework;
    }

    /**
     * Summarizes one student's assignment in a half-open interval of Beijing business time.
     * An assignment has one submission per student. A null percentage means no judged answers.
     * Callers check student/course visibility before returning the result to a client.
     */
    public Summary summarize(long studentId, long courseId, long homeworkId, LocalDateTime from, LocalDateTime until) {
        if (homeworkId <= 0) throw new IllegalArgumentException("Homework ID must be positive");
        var facts = homework.read(studentId, courseId, from, until);
        Submission submission = facts.submissions().stream()
                .filter(row -> row.homeworkId() == homeworkId)
                .findFirst().orElse(null);
        if (submission == null) return new Summary(0, 0, 0, null, null);

        int judged = 0;
        int correct = 0;
        for (var answer : facts.submissionAnswers()) {
            if (answer.submissionId() == null || answer.submissionId() != submission.submissionId()) continue;
            judged++;
            if (answer.isCorrect() == 1) correct++;
        }
        BigDecimal percentage = judged == 0 ? null : BigDecimal.valueOf(100L * correct)
                .divide(BigDecimal.valueOf(judged), 1, RoundingMode.HALF_UP);
        return new Summary(1, judged, correct, percentage, submission.finalScore());
    }

    public record Summary(
            int submittedCount, int judgedCount, int correctCount, BigDecimal correctRate, BigDecimal finalScore
    ) {}
}
