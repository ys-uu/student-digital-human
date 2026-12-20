package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.module.homework.mapper.HomeworkWrongMapper;
import com.edu.aitutor.module.homework.model.HomeworkData;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HomeworkWrongServiceTest {
    @Test
    void returnsParsedOptionsAlongsideStudentAndReferenceAnswers() {
        var mapper = mock(HomeworkWrongMapper.class);
        var json = new ObjectMapper();
        var service = new HomeworkWrongService(mapper, new HomeworkViewAssembler(json));
        var choice = new HomeworkData.WrongItem(1, 2, 3, "Math", null, null, "2+2", 1,
                "[\"3\",\"4\"]", "A", "B", null, 1, 0, LocalDateTime.now());
        when(mapper.list(9, null, null, null, 12, 0L)).thenReturn(List.of(choice));
        var item = service.list(9, null, null, null, 1, 12).getList().get(0);
        assertEquals(1, item.questionType());
        assertEquals(json.readTree(choice.options()), item.options());
        assertEquals("A", item.userAnswer());
        assertEquals("B", item.answer());
    }
}
