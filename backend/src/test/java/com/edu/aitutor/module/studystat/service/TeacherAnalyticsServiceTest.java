package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.module.studystat.mapper.HomeworkFactReadMapper;
import com.edu.aitutor.module.studystat.mapper.KnowledgeMasteryMapper;
import com.edu.aitutor.module.studystat.mapper.StudyStatDailyMapper;
import com.edu.aitutor.module.studystat.mapper.TeacherRelationMapper;
import com.edu.aitutor.module.studystat.mapper.model.ClassRow;
import com.edu.aitutor.module.studystat.mapper.model.RosterRow;
import com.edu.aitutor.module.studystat.mapper.model.StudentWindowRow;
import com.edu.aitutor.module.studystat.mapper.model.UserAvgRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TeacherAnalyticsServiceTest {
    @Test
    void dashboardDeduplicatesRepeatedSignalsAcrossClasses() {
        var daily = mock(StudyStatDailyMapper.class);
        var mastery = mock(KnowledgeMasteryMapper.class);
        var relations = mock(TeacherRelationMapper.class);
        var service = new TeacherAnalyticsService(daily, mastery, mock(HomeworkFactReadMapper.class), relations);
        var first = new ClassRow();
        first.setClassId(1L);
        var second = new ClassRow();
        second.setClassId(2L);
        when(relations.selectTeachingClasses(4L)).thenReturn(List.of(first, second));
        var student = new RosterRow();
        student.setUserId(8L);
        when(relations.selectRoster(anyLong())).thenReturn(List.of(student));
        var window = new StudentWindowRow();
        window.setUserId(8L);
        when(daily.selectStudentWindow(anyLong(), any(), any())).thenReturn(List.of(window));
        var avg = new UserAvgRow();
        avg.setUserId(8L);
        avg.setAvgScore(BigDecimal.valueOf(60));
        when(mastery.selectAvgByUsers(List.of(8L))).thenReturn(List.of(avg));

        var risks = service.dashboard(4L).riskStudents();
        assertEquals(1, risks.size());
        assertEquals("连续 3 天无学习记录；平均掌握度低于 65.0", risks.get(0).signal());
    }
}
