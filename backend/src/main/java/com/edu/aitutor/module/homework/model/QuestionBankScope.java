package com.edu.aitutor.module.homework.model;

public record QuestionBankScope(Long courseId, Long customCourseId) {
    public static QuestionBankScope of(long id, boolean customCourse) {
        return customCourse ? new QuestionBankScope(null, id) : new QuestionBankScope(id, null);
    }

    public long id() {
        return courseId != null ? courseId : customCourseId;
    }
}
