package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.module.homework.mapper.HomeworkStudyMapper;
import com.edu.aitutor.module.homework.model.HomeworkStudyData;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class HomeworkStudyService {
    private final HomeworkStudyMapper mapper;

    public HomeworkStudyService(HomeworkStudyMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * Reads one student's homework facts for a half-open interval in the database's business time zone.
     * Callers apply their own student/course access checks before serving these facts to clients.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HomeworkStudyData read(long studentId, Long courseId, LocalDateTime from, LocalDateTime until) {
        if (studentId <= 0 || (courseId != null && courseId <= 0)) {
            throw new IllegalArgumentException("Student and course IDs must be positive");
        }
        if (from == null || until == null || !from.isBefore(until)) {
            throw new IllegalArgumentException("An increasing time range is required");
        }
        return new HomeworkStudyData(mapper.submissions(studentId, courseId, from, until),
                mapper.submissionAnswers(studentId, courseId, from, until),
                mapper.practiceAnswers(studentId, courseId, from, until));
    }
}
