package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.module.homework.mapper.HomeworkStudyMapper;
import com.edu.aitutor.module.homework.model.HomeworkStudyData.JudgedAnswer;
import com.edu.aitutor.module.homework.model.HomeworkStudyData.Submission;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "HOMEWORK_TEST_JDBC_URL", matches = "jdbc:mysql:.+")
class HomeworkStudyServiceMySqlTest {
    @Test
    void returnsSeparateSubmissionAndPracticeFactsFromMySql() throws Exception {
        try (var connection = DriverManager.getConnection(System.getenv("HOMEWORK_TEST_JDBC_URL"),
                System.getenv("HOMEWORK_TEST_DB_USER"), System.getenv("HOMEWORK_TEST_DB_PASSWORD"));
             var sql = connection.createStatement()) {
            // MySQL temporary tables shadow the regular tables only in this connection.
            sql.execute("""
                    create temporary table homework (id bigint, course_id bigint, class_id bigint,
                        homework_type tinyint, is_deleted tinyint)
                    """);
            sql.execute("""
                    create temporary table homework_submission (id bigint, homework_id bigint, user_id bigint,
                        submit_at datetime, submit_status tinyint, grade_status tinyint, objective_score decimal(5,1),
                        subjective_score decimal(5,1), total_score decimal(5,1), is_deleted tinyint)
                    """);
            sql.execute("""
                    create temporary table answer_record (id bigint, submission_id bigint, user_id bigint,
                        question_id bigint, kp_id bigint, source_type tinyint, is_correct tinyint, score decimal(5,1),
                        answer_time datetime, is_deleted tinyint)
                    """);
            sql.execute("create temporary table question (id bigint, course_id bigint)");
            sql.execute("insert into homework values (1, 10, 100, 1, 0), (2, 20, 200, 2, 0)");
            sql.execute("insert into question values (1001, 10), (2001, 20)");
            sql.execute("""
                    insert into homework_submission values
                        (1, 1, 5, '2026-12-01 00:00:00', 2, 0, 4, null, 4, 0),
                        (2, 1, 5, '2026-12-01 12:00:00', 3, 2, 4, 3, 7, 0),
                        (3, 2, 5, '2026-12-01 18:00:00', 2, 1, 0, null, 0, 0),
                        (4, 1, 5, '2026-12-02 00:00:00', 2, 1, 6, null, 6, 0),
                        (5, 1, 6, '2026-12-01 12:00:00', 2, 1, 2, null, 2, 0),
                        (6, 1, 5, '2026-12-01 12:00:00', 1, 0, null, null, null, 0),
                        (7, 1, 5, '2026-12-01 12:00:00', 2, 1, 1, null, 1, 1)
                    """);
            sql.execute("""
                    insert into answer_record values
                        (10, 1, 5, 1001, 11, 1, 1, 4, '2026-11-30 23:50:00', 0),
                        (11, 1, 5, 1001, 11, 1, 0, 0, '2026-11-30 23:55:00', 0),
                        (12, 1, 5, 1001, 11, 1, 1, 4, '2026-11-30 23:56:00', 1),
                        (13, 1, 5, 1002, 11, 1, 1, 4, '2026-11-30 23:55:00', 0),
                        (14, 1, 5, 1002, 11, 1, 3, null, '2026-11-30 23:56:00', 0),
                        (15, 2, 5, 1001, 11, 1, 2, 2, '2026-12-01 11:00:00', 0),
                        (16, 3, 5, 2001, 22, 4, 0, 0, '2026-12-01 17:00:00', 0),
                        (17, 2, 5, 1002, 11, 1, 3, null, '2026-12-01 11:00:00', 0),
                        (18, 6, 5, 1001, 11, 1, 1, 4, '2026-12-01 11:00:00', 0),
                        (19, null, 5, 1001, 11, 3, 0, 0, '2026-12-01 13:00:00', 0),
                        (20, null, 5, 1001, 11, 3, 1, 1, '2026-12-01 13:01:00', 0),
                        (21, null, 5, 2001, 22, 3, 1, 1, '2026-12-01 13:00:00', 0),
                        (22, null, 5, 1001, 11, 2, 1, 1, '2026-12-01 13:00:00', 0),
                        (23, null, 5, 1001, 11, 3, 1, 1, '2026-12-02 00:00:00', 0),
                        (24, null, 6, 1001, 11, 3, 1, 1, '2026-12-01 13:00:00', 0)
                    """);

            var config = new Configuration();
            config.setMapUnderscoreToCamelCase(true);
            config.addMapper(HomeworkStudyMapper.class);
            var factory = new SqlSessionFactoryBuilder().build(config);
            try (var session = factory.openSession(connection)) {
                var service = new HomeworkStudyService(session.getMapper(HomeworkStudyMapper.class));
                var from = LocalDateTime.of(2026, 12, 1, 0, 0);
                var data = service.read(5, 10L, from, from.plusDays(1));

                assertThat(data.submissions()).extracting(Submission::submissionId).containsExactly(1L, 2L);
                assertThat(data.submissions()).extracting(Submission::submitStatus).containsExactly(2, 3);
                assertThat(data.submissions()).extracting(Submission::gradeStatus).containsExactly(0, 2);
                assertThat(data.submissions()).extracting(Submission::finalScore)
                        .containsExactly(null, new BigDecimal("7.0"));
                assertThat(data.submissionAnswers()).extracting(JudgedAnswer::answerId).containsExactly(11L, 15L);
                assertThat(data.submissionAnswers()).extracting(JudgedAnswer::isCorrect).containsExactly(0, 2);
                assertThat(data.submissionAnswers().get(0).activityAt()).isEqualTo(from);
                assertThat(data.practiceAnswers()).extracting(JudgedAnswer::answerId).containsExactly(19L, 20L);

                var allCourses = service.read(5, null, from, from.plusDays(1));
                assertThat(allCourses.submissions()).extracting(Submission::submissionId).containsExactly(1L, 2L, 3L);
                assertThat(allCourses.submissions().get(2).finalScore()).isEqualByComparingTo(BigDecimal.ZERO);
                assertThat(allCourses.submissionAnswers()).extracting(JudgedAnswer::sourceType).containsExactly(1, 1, 4);
                assertThat(allCourses.practiceAnswers()).extracting(JudgedAnswer::courseId).containsExactly(10L, 20L, 10L);
            }
        }
    }
}
