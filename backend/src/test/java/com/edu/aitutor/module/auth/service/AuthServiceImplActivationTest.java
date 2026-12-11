package com.edu.aitutor.module.auth.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.auth.dto.ActivationDTO;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 账号激活：初始密码校验、手机验证码绑定、状态流转。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplActivationTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Mock
    private UserMapper userMapper;
    @Mock
    private SmsService smsService;

    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuthServiceImpl();
        ReflectionTestUtils.setField(service, "userMapper", userMapper);
        ReflectionTestUtils.setField(service, "smsService", smsService);
    }

    @Test
    void activate_setsNewPasswordAndNormalStatus() {
        User user = pendingUser("Init@1234");
        when(userMapper.selectByUserNo("20230001")).thenReturn(user);

        service.activate(dto("Init@1234", null, null), "127.0.0.1", "test-agent");

        verify(userMapper).updateActivation(eq(1L), anyString(), eq(1), isNull(), eq(0));
    }

    @Test
    void activate_bindsVerifiedPhone() {
        User user = pendingUser("Init@1234");
        when(userMapper.selectByUserNo("20230001")).thenReturn(user);
        when(userMapper.countPhoneUsedByOther("13800138000", 1L)).thenReturn(0L);
        when(smsService.checkVerifyCode("13800138000", "123456")).thenReturn(true);

        service.activate(dto("Init@1234", "13800138000", "123456"), "127.0.0.1", "test-agent");

        verify(userMapper).updateActivation(eq(1L), anyString(), eq(1), eq("13800138000"), eq(1));
    }

    @Test
    void activate_rejectsPhoneWithoutSmsCode() {
        User user = pendingUser("Init@1234");
        when(userMapper.selectByUserNo("20230001")).thenReturn(user);

        assertThatThrownBy(() -> service.activate(dto("Init@1234", "13800138000", null), "127.0.0.1", "ua"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("短信验证码");
        verify(userMapper, never()).updateActivation(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void activate_rejectsWrongInitialPassword() {
        User user = pendingUser("Init@1234");
        when(userMapper.selectByUserNo("20230001")).thenReturn(user);

        assertThatThrownBy(() -> service.activate(dto("Wrong@123", null, null), "127.0.0.1", "ua"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("初始密码");
    }

    @Test
    void activate_rejectsAlreadyActivatedAccount() {
        User user = pendingUser("Init@1234");
        user.setStatus(1);
        when(userMapper.selectByUserNo("20230001")).thenReturn(user);

        assertThatThrownBy(() -> service.activate(dto("Init@1234", null, null), "127.0.0.1", "ua"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已激活");
    }

    private User pendingUser(String initialPassword) {
        User user = new User();
        user.setId(1L);
        user.setUserNo("20230001");
        user.setStatus(2);
        user.setPasswordHash(encoder.encode(initialPassword));
        return user;
    }

    private ActivationDTO dto(String initialPassword, String phone, String smsCode) {
        ActivationDTO dto = new ActivationDTO();
        dto.setUserNo("20230001");
        dto.setInitialPassword(initialPassword);
        dto.setNewPassword("NewPass@123");
        dto.setPhone(phone);
        dto.setSmsCode(smsCode);
        return dto;
    }
}
