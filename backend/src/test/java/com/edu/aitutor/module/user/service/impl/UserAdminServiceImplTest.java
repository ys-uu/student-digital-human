package com.edu.aitutor.module.user.service.impl;

import com.alibaba.excel.EasyExcel;
import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.rbac.entity.SysRole;
import com.edu.aitutor.module.rbac.mapper.RoleMapper;
import com.edu.aitutor.module.user.dto.UserCreateDTO;
import com.edu.aitutor.module.user.dto.UserImportRow;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.mapper.UserMapper;
import com.edu.aitutor.module.user.vo.UserImportResultVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端用户维护：导入逐行校验、初始密码默认值、待激活状态。
 */
@ExtendWith(MockitoExtension.class)
class UserAdminServiceImplTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private RoleMapper roleMapper;
    @InjectMocks
    private UserAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "defaultInitialPassword", "Aitutor@123456");
        SysRole student = new SysRole();
        student.setId(1L);
        student.setRoleCode("student");
        SysRole teacher = new SysRole();
        teacher.setId(2L);
        teacher.setRoleCode("teacher");
        lenient().when(roleMapper.selectByCode("student")).thenReturn(student);
        lenient().when(roleMapper.selectByCode("teacher")).thenReturn(teacher);
    }

    @Test
    void importUsers_createsPendingAccountsAndCollectsRowFailures() {
        byte[] xlsx = workbook(
                row("20230001", "张三", "学生", "13800138000", ""),
                row("T001", "李老师", "教师", "", "Teach@123"),
                row("20230001", "重复学号", "学生", "", ""),
                row("20230002", "角色错误", "管理员", "", "")
        );
        MockMultipartFile file = new MockMultipartFile("file", "users.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx);
        when(userMapper.countByUserNoAny(anyString())).thenReturn(0L);

        UserImportResultVO result = service.importUsers(file);

        assertThat(result.getTotal()).isEqualTo(4);
        assertThat(result.getSuccess()).isEqualTo(2);
        assertThat(result.getFailures()).hasSize(2);
        assertThat(result.getFailures().get(0).getReason()).contains("重复");
        assertThat(result.getFailures().get(1).getReason()).contains("角色");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper, times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).allMatch(u -> u.getStatus() == 2);
        assertThat(captor.getAllValues().get(0).getUserNo()).isEqualTo("20230001");
        verify(roleMapper).insertUserRole(any(), eq(1L));
        verify(roleMapper).insertUserRole(any(), eq(2L));
    }

    @Test
    void create_usesDefaultPasswordAndPendingStatus() {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setUserNo("20230009");
        dto.setRealName("王五");
        dto.setRole(1);
        when(userMapper.countByUserNoAny("20230009")).thenReturn(0L);

        service.create(dto);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(2);
        assertThat(saved.getPasswordHash()).startsWith("$2");
        verify(roleMapper).insertUserRole(any(), eq(1L));
    }

    @Test
    void create_rejectsDuplicateAccount() {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setUserNo("20230009");
        dto.setRealName("王五");
        dto.setRole(1);
        when(userMapper.countByUserNoAny("20230009")).thenReturn(1L);

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("账号已存在");
    }

    private UserImportRow row(String userNo, String realName, String role, String phone, String password) {
        UserImportRow row = new UserImportRow();
        row.setUserNo(userNo);
        row.setRealName(realName);
        row.setRole(role);
        row.setPhone(phone);
        row.setInitialPassword(password);
        return row;
    }

    private byte[] workbook(UserImportRow... rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, UserImportRow.class).sheet("用户导入").doWrite(List.of(rows));
        return out.toByteArray();
    }
}
