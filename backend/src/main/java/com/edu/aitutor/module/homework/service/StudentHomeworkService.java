package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.dto.HomeworkListQuery;
import com.edu.aitutor.module.homework.mapper.StudentHomeworkMapper;
import com.edu.aitutor.module.homework.vo.HomeworkListItemVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
public class StudentHomeworkService {

    private static final ZoneId HOMEWORK_TIME_ZONE = ZoneId.of("Asia/Shanghai");
    private final StudentHomeworkMapper mapper;

    public StudentHomeworkService(StudentHomeworkMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PageResult<HomeworkListItemVO> list(long studentId, HomeworkListQuery query) {
        int page = query.page() == null ? 1 : query.page();
        int size = query.pageSize() == null ? 20 : query.pageSize();
        long offset = (page - 1L) * size;
        LocalDateTime now = LocalDateTime.now(HOMEWORK_TIME_ZONE);
        long total = mapper.countVisible(studentId, query, now);
        List<HomeworkListItemVO> items = offset < total
                ? mapper.findVisible(studentId, query, now, size, offset)
                : List.of();
        return new PageResult<>(total, items);
    }
}
