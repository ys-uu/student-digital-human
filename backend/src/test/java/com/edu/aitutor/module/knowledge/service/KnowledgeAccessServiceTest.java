package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.knowledge.entity.KnowledgeBase;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeAccessMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeBaseMapper;
import com.edu.aitutor.module.knowledge.vo.KbAccessVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 知识库可见范围与访问校验单测：私有 / 公共 / 课程库 / 教务 / 越权 / 不存在。
 */
class KnowledgeAccessServiceTest {

    private final KnowledgeBaseMapper kbMapper = mock(KnowledgeBaseMapper.class);
    private final KnowledgeAccessMapper accessMapper = mock(KnowledgeAccessMapper.class);
    private final KnowledgeAccessService service = new KnowledgeAccessService();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "knowledgeBaseMapper", kbMapper);
        ReflectionTestUtils.setField(service, "knowledgeAccessMapper", accessMapper);
    }

    private KnowledgeBase kb(long id, long ownerId, int visibility, Long courseId) {
        KnowledgeBase kb = new KnowledgeBase();
        kb.setId(id);
        kb.setOwnerId(ownerId);
        kb.setVisibility(visibility);
        kb.setCourseId(courseId);
        return kb;
    }

    @Test
    void privateKbOnlyVisibleToOwnerAndAdmin() {
        KnowledgeBase kb = kb(1L, 100L, 1, null);
        when(accessMapper.selectRole(100L)).thenReturn(2);
        when(accessMapper.selectRole(200L)).thenReturn(1);
        when(accessMapper.selectRole(300L)).thenReturn(3);

        assertThat(service.canRead(kb, 100L)).isTrue();
        assertThat(service.canRead(kb, 200L)).isFalse();
        assertThat(service.canRead(kb, 300L)).isTrue();
    }

    @Test
    void publicKbVisibleToAllLoggedInUsers() {
        KnowledgeBase kb = kb(2L, 100L, 2, null);
        when(accessMapper.selectRole(200L)).thenReturn(1);

        assertThat(service.canRead(kb, 200L)).isTrue();
        assertThat(service.canWrite(kb, 200L)).isFalse();
    }

    @Test
    void courseKbLimitedToCourseMembers() {
        KnowledgeBase kb = kb(3L, 100L, 3, 6L);
        when(accessMapper.selectRole(200L)).thenReturn(1);
        when(accessMapper.selectRole(201L)).thenReturn(1);
        when(accessMapper.isCourseMember(6L, 200L)).thenReturn(true);
        when(accessMapper.isCourseMember(6L, 201L)).thenReturn(false);

        assertThat(service.canRead(kb, 200L)).isTrue();
        assertThat(service.canRead(kb, 201L)).isFalse();
    }

    @Test
    void requireReadableRejectsNoPermissionAndMissing() {
        KnowledgeBase kb = kb(4L, 100L, 1, null);
        when(kbMapper.findById(4L)).thenReturn(kb);
        when(accessMapper.selectRole(200L)).thenReturn(1);
        when(kbMapper.findById(999L)).thenReturn(null);

        assertThatThrownBy(() -> service.requireReadable(4L, 200L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(1004);
        assertThatThrownBy(() -> service.requireReadable(999L, 200L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(1005);
    }

    @Test
    void canWriteOnlyOwnerOrAdmin() {
        KnowledgeBase kb = kb(5L, 100L, 2, null);
        when(accessMapper.selectRole(100L)).thenReturn(2);
        when(accessMapper.selectRole(200L)).thenReturn(2);
        when(accessMapper.selectRole(300L)).thenReturn(3);

        assertThat(service.canWrite(kb, 100L)).isTrue();
        assertThat(service.canWrite(kb, 200L)).isFalse();
        assertThat(service.canWrite(kb, 300L)).isTrue();
    }

    @Test
    void checkAccessReturnsAllowedAndVisibility() {
        KnowledgeBase kb = kb(7L, 100L, 2, null);
        when(kbMapper.findById(7L)).thenReturn(kb);
        when(accessMapper.selectRole(200L)).thenReturn(1);

        KbAccessVO ok = service.checkAccess(7L, 200L);
        assertThat(ok.getAllowed()).isTrue();
        assertThat(ok.getVisibility()).isEqualTo(2);

        KbAccessVO missing = service.checkAccess(404L, 200L);
        assertThat(missing.getAllowed()).isFalse();
        assertThat(missing.getVisibility()).isNull();
    }
}
