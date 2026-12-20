package com.edu.aitutor.module.enrollment;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.enrollment.mapper.ClassJoinMapper;
import com.edu.aitutor.module.enrollment.mapper.EnrollmentMapper;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.*;
import com.edu.aitutor.module.enrollment.service.EnrollmentService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EnrollmentServiceTest {
    private final EnrollmentMapper mapper = mock(EnrollmentMapper.class);
    private final ClassJoinMapper joins = mock(ClassJoinMapper.class);
    private final EnrollmentService service = new EnrollmentService(mapper, joins, null, null);

    @Test
    void newCatalogGeneratesCodeAndBindsDistinctTeachers() {
        var form = new NewCourseCatalog(List.of(5L, 6L, 5L), "算法", "计算机学院",
                BigDecimal.valueOf(3), 2, 1, null, "课程简介");
        when(mapper.colleges()).thenReturn(List.of("计算机学院"));
        when(mapper.activeAccount(anyLong(), eq(2))).thenReturn(true);
        when(mapper.insertCourseCatalog(any(), anyString(), anyString(), any())).thenAnswer(call -> {
            call.getArgument(0, GeneratedId.class).setId(8L);
            return 1;
        });
        assertEquals("8", service.createCourseCatalog(form, 1L));
        verify(mapper).insertCourseCatalog(any(), matches("KC-[A-F0-9]{16}"), eq("算法"), eq(form));
        verify(mapper).addTeacher(8, 5);
        verify(mapper).addTeacher(8, 6);
    }

    @Test
    void oneTeacherCanTeachSeveralDesignatedCourses() {
        when(mapper.activeAccount(5, 2)).thenReturn(true);
        for (long id : List.of(7L, 8L)) {
            when(mapper.lockCatalog(id)).thenReturn(id);
            service.setTeachers(id, new TeachingStaff(List.of(5L)), 1L);
            verify(mapper).addTeacher(id, 5);
        }
    }

    @Test
    void unassignedTeacherCannotCreateOrTakeOverOffering() {
        when(mapper.lockActiveCatalog(8)).thenReturn(8L);
        when(mapper.activeAccount(5, 2)).thenReturn(true);
        when(mapper.lockTeacherBinding(8, 5)).thenReturn(null);
        when(mapper.lockCourse(1)).thenReturn(new Course(8, 2L, 6L, 1));
        when(mapper.lockClass(2)).thenReturn(2L);
        assertThrows(BusinessException.class, () -> service.createCourseOffering(new NewCourseOffering(8L, 2L, 5L, null), 1L));
        assertThrows(BusinessException.class, () -> service.assignCourse(1, new CourseAssignment(2L, 5L), 1L));
        verify(mapper, times(2)).lockTeacherBinding(8, 5);
        verify(mapper, never()).updateCourseAssignment(anyLong(), anyLong(), anyLong());
        verify(mapper, never()).insertCourseOffering(any(), any(), any());
    }

    @Test
    void existingOfferingProtectsTeacherBinding() {
        when(mapper.lockCatalog(8)).thenReturn(8L);
        when(mapper.assignedTeachers(8)).thenReturn(List.of(5L));
        assertThrows(BusinessException.class, () -> service.setTeachers(8, new TeachingStaff(List.of()), 1L));
        verify(mapper, never()).clearTeachers(8);
    }

    @Test
    void collegeAndScopeApplyToBothPageAndCount() {
        service.studentClasses(7, "算法", "计算机学院", "JOINED", 2, 20);
        verify(joins).studentClasses(7, "算法", "计算机学院", "JOINED", 20, 20);
        verify(joins).countStudentClasses(7, "算法", "计算机学院", "JOINED");
    }
}
