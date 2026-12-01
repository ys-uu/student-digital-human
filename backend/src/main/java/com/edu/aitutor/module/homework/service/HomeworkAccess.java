package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.module.homework.mapper.HomeworkMapper;
import com.edu.aitutor.module.homework.model.HomeworkData.Assignment;
import com.edu.aitutor.module.homework.model.HomeworkData.Course;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Component
class HomeworkAccess {
    private final HomeworkMapper mapper;

    HomeworkAccess(HomeworkMapper mapper) {
        this.mapper = mapper;
    }

    Assignment student(long id, long student, LocalDateTime now) {
        Assignment row = mapper.assignment(id);
        if (row == null || row.status() < 1 || row.status() > 2 || row.publishAt().isAfter(now)
                || row.classId() == null || mapper.membership(row.classId(), student) == 0) {
            throw notFound("找不到可访问的作业");
        }
        return row;
    }

    Assignment teacher(long id, long teacher) {
        Assignment row = mapper.assignment(id);
        if (row == null || row.status() == 3) throw notFound("作业不存在");
        if (row.teacherId() != teacher) throw forbidden("只能管理自己发布的作业");
        return row;
    }

    void lock(long id) {
        if (mapper.lockHomework(id) == null) throw notFound("作业不存在");
    }

    Course course(long courseId, long teacher, boolean lock) {
        if (lock && mapper.lockTeachingCourse(courseId, teacher) == null) throw forbidden("只能管理自己任教的课程");
        Course course = mapper.teachingCourse(courseId, teacher);
        if (course == null) throw forbidden("只能管理自己任教的课程");
        return course;
    }

    static boolean canAnswer(Assignment row, LocalDateTime now) {
        return row.status() == 1 && (row.deadline().isAfter(now) || row.allowLate() == 1);
    }

    static int displayStatus(int status, LocalDateTime deadline, LocalDateTime now) {
        return status == 1 && !deadline.isAfter(now) ? 2 : status;
    }
}
