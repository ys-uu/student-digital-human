package com.edu.aitutor.module.rbac.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.framework.security.RbacUserDetailsService;
import com.edu.aitutor.module.rbac.dto.RoleSaveDTO;
import com.edu.aitutor.module.rbac.entity.SysRole;
import com.edu.aitutor.module.rbac.mapper.PermissionMapper;
import com.edu.aitutor.module.rbac.mapper.RoleMapper;
import com.edu.aitutor.module.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 角色创建：已删除角色占着唯一键时先清理占位记录，活动角色重名给可读提示，不落成系统异常。
 */
class RbacServiceImplTest {

    private RbacServiceImpl service;
    private RoleMapper roleMapper;

    @BeforeEach
    void setUp() {
        service = new RbacServiceImpl();
        roleMapper = mock(RoleMapper.class);
        ReflectionTestUtils.setField(service, "roleMapper", roleMapper);
        ReflectionTestUtils.setField(service, "permissionMapper", mock(PermissionMapper.class));
        ReflectionTestUtils.setField(service, "userMapper", mock(UserMapper.class));
        ReflectionTestUtils.setField(service, "rbacUserDetailsService", mock(RbacUserDetailsService.class));
    }

    @Test
    void createPurgesDeletedPlaceholder() {
        when(roleMapper.countByCode("test", null)).thenReturn(0L);
        when(roleMapper.purgeDeletedByCode("test")).thenReturn(1);

        service.saveRole(dto("test"));

        verify(roleMapper).purgeDeletedByCode("test");
        verify(roleMapper).insert(any(SysRole.class));
    }

    @Test
    void createRejectsActiveDuplicateWithFriendlyMessage() {
        when(roleMapper.countByCode("test", null)).thenReturn(1L);

        BusinessException e = assertThrows(BusinessException.class, () -> service.saveRole(dto("test")));

        assertEquals(ErrorCode.PARAM_ERROR, e.getCode());
        assertTrue(e.getMessage().contains("角色编码「test」已存在"));
        verify(roleMapper, never()).insert(any());
    }

    @Test
    void createTranslatesConcurrentDuplicateKey() {
        when(roleMapper.countByCode("test", null)).thenReturn(0L);
        when(roleMapper.purgeDeletedByCode("test")).thenReturn(0);
        when(roleMapper.insert(any(SysRole.class))).thenThrow(new DuplicateKeyException("dup"));

        BusinessException e = assertThrows(BusinessException.class, () -> service.saveRole(dto("test")));

        assertEquals(ErrorCode.PARAM_ERROR, e.getCode());
        assertTrue(e.getMessage().contains("已存在"));
    }

    private RoleSaveDTO dto(String roleCode) {
        RoleSaveDTO dto = new RoleSaveDTO();
        dto.setRoleCode(roleCode);
        dto.setRoleName("测试角色");
        dto.setDataScope(1);
        dto.setStatus(1);
        return dto;
    }
}
