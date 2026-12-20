package com.edu.aitutor.module.auth.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.user.dto.UserUpdateDTO;
import com.edu.aitutor.framework.security.RbacUserDetailsService;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.mapper.UserMapper;
import com.edu.aitutor.module.user.vo.UserInfoVO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonalProfileTest {
    private final UserMapper mapper = mock(UserMapper.class);

    private final SmsService sms = mock(SmsService.class);
    private final AuthServiceImpl service = new AuthServiceImpl();

    private UserInfoVO me(int role) {
        User user = new User();
        user.setId(42L);
        user.setRole(role);
        user.setPhoneVerified(1);
        when(mapper.selectById(42L)).thenReturn(user);
        ReflectionTestUtils.setField(service, "smsService", sms);
        ReflectionTestUtils.setField(service, "userMapper", mapper);
        ReflectionTestUtils.setField(service, "rbacUserDetailsService", mock(RbacUserDetailsService.class));
        return service.me(42L);
    }

    @Test
    void studentSeesOnlyOwnStudentProfile() {
        var profile = new UserInfoVO.StudentProfile("S1", "Science", "Math", "2024", "A", 2024, null);
        when(mapper.studentProfile(42L)).thenReturn(profile);
        var info = me(1);
        assertEquals(profile, info.getStudentProfile());
        assertEquals(1, info.getPhoneVerified());
        assertNull(info.getTeacherProfile());
        verify(mapper, never()).teacherProfile(anyLong());
    }

    @Test
    void teacherSeesOnlyOwnTeacherProfile() {
        var profile = new UserInfoVO.TeacherProfile("T1", "Science", "Math", "Professor", null);
        when(mapper.teacherProfile(42L)).thenReturn(profile);
        var info = me(2);
        assertEquals(profile, info.getTeacherProfile());
        assertNull(info.getStudentProfile());
        verify(mapper, never()).studentProfile(anyLong());
    }

    @Test
    void genderOnlyDoesNotRequireSms() {
        me(1);
        var patch = new UserUpdateDTO();
        patch.setGender(2);
        service.updateProfile(42L, patch);
        verify(mapper).updateProfile(42L, patch, null);
        verifyNoInteractions(sms);
    }

    @Test
    void phoneNeedsValidCodeAndMustBeUnique() {
        me(2);
        var patch = new UserUpdateDTO();
        patch.setPhone("13800000000");
        assertThrows(BusinessException.class, () -> service.updateProfile(42L, patch));
        patch.setSmsCode("654321");
        assertThrows(BusinessException.class, () -> service.updateProfile(42L, patch));
        when(sms.checkVerifyCode(patch.getPhone(), patch.getSmsCode())).thenReturn(true);
        when(mapper.countPhoneUsedByOther(patch.getPhone(), 42L)).thenReturn(1L, 0L);
        assertThrows(BusinessException.class, () -> service.updateProfile(42L, patch));
        verify(mapper, never()).updateProfile(anyLong(), any(), any());
        service.updateProfile(42L, patch);
        verify(mapper).updateProfile(42L, patch, null);
    }
}
