package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.knowledge.dto.KbCreateDTO;
import com.edu.aitutor.module.knowledge.dto.KbUpdateDTO;
import com.edu.aitutor.module.knowledge.entity.KnowledgeBase;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeAccessMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeBaseMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeDocumentMapper;
import com.edu.aitutor.module.knowledge.vo.KbVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 知识库创建 / 列表 / 更新 / 删除单测：覆盖参数异常与越权。
 */
class KnowledgeBaseServiceImplTest {

    private final KnowledgeBaseMapper kbMapper = mock(KnowledgeBaseMapper.class);
    private final KnowledgeAccessMapper accessMapper = mock(KnowledgeAccessMapper.class);
    private final KnowledgeDocumentMapper docMapper = mock(KnowledgeDocumentMapper.class);
    private final KnowledgeAccessService accessService = mock(KnowledgeAccessService.class);
    private final KnowledgeBaseServiceImpl service = new KnowledgeBaseServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "knowledgeBaseMapper", kbMapper);
        ReflectionTestUtils.setField(service, "knowledgeAccessMapper", accessMapper);
        ReflectionTestUtils.setField(service, "knowledgeDocumentMapper", docMapper);
        ReflectionTestUtils.setField(service, "accessService", accessService);
    }

    private KbCreateDTO createDto(int visibility, Long courseId) {
        KbCreateDTO dto = new KbCreateDTO();
        dto.setKbName("数据结构知识库");
        dto.setDescription("desc");
        dto.setVisibility(visibility);
        dto.setCourseId(courseId);
        return dto;
    }

    @Test
    void studentCannotCreatePublicKb() {
        when(accessService.roleOf(10L)).thenReturn(1);
        assertThatThrownBy(() -> service.create(createDto(2, null), 10L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(1004);
        verify(kbMapper, never()).insert(any());
    }

    @Test
    void teacherCanCreatePublicKb() {
        when(accessService.roleOf(10L)).thenReturn(2);
        when(kbMapper.insert(any(KnowledgeBase.class))).thenAnswer(inv -> {
            KnowledgeBase kb = inv.getArgument(0);
            kb.setId(1L);
            return 1;
        });
        when(kbMapper.findById(1L)).thenReturn(persisted(1L, 10L, 2, null));

        KbVO vo = service.create(createDto(2, null), 10L);
        assertThat(vo.getId()).isEqualTo("1");
        assertThat(vo.getDocCount()).isZero();
        assertThat(vo.getCourseId()).isNull();
    }

    @Test
    void courseKbRequiresCourseIdAndExistingCourse() {
        when(accessService.roleOf(10L)).thenReturn(2);
        assertThatThrownBy(() -> service.create(createDto(3, null), 10L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(1001);

        when(accessMapper.courseExists(6L)).thenReturn(false);
        assertThatThrownBy(() -> service.create(createDto(3, 6L), 10L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(1005);
    }

    @Test
    void listPassesAdminFlagAndValidatesPagination() {
        when(accessService.isAdmin(10L)).thenReturn(false);
        when(kbMapper.countAccessible(10L, 0, null, "数据")).thenReturn(1L);
        when(kbMapper.selectAccessible(10L, 0, null, "数据", 0, 10))
                .thenReturn(List.of(persisted(1L, 10L, 1, null)));

        PageResult<KbVO> page = service.list(10L, null, " 数据 ", 1, 10);
        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getList()).hasSize(1);

        assertThatThrownBy(() -> service.list(10L, null, null, 0, 10))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1001);
        assertThatThrownBy(() -> service.list(10L, 9, null, 1, 10))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1001);
    }

    @Test
    void updateRejectsOthersAndAllowsAdmin() {
        KnowledgeBase kb = persisted(2L, 100L, 1, null);
        when(accessService.requireExists(2L)).thenReturn(kb);
        when(accessService.canWrite(kb, 200L)).thenReturn(false);
        when(accessService.canWrite(kb, 300L)).thenReturn(true);
        when(kbMapper.update(any(KnowledgeBase.class))).thenReturn(1);

        KbUpdateDTO dto = new KbUpdateDTO();
        dto.setKbName("新名称");
        dto.setStatus(0);

        assertThatThrownBy(() -> service.update(2L, dto, 200L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1004);

        KbVO vo = service.update(2L, dto, 300L);
        assertThat(vo.getId()).isEqualTo("2");
        verify(kbMapper).update(any(KnowledgeBase.class));
    }

    @Test
    void deleteRejectsWhenDocumentsRemainWithConflict() {
        KnowledgeBase kb = persisted(3L, 100L, 2, null);
        when(accessService.requireExists(3L)).thenReturn(kb);
        when(accessService.canWrite(kb, 100L)).thenReturn(true);
        when(docMapper.countActiveByKb(3L)).thenReturn(2L);

        assertThatThrownBy(() -> service.delete(3L, 100L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(409);
        verify(kbMapper, never()).logicalDelete(3L);
    }

    @Test
    void deleteLogicalDeletesEmptyKb() {
        KnowledgeBase kb = persisted(4L, 100L, 1, null);
        when(accessService.requireExists(4L)).thenReturn(kb);
        when(accessService.canWrite(kb, 100L)).thenReturn(true);
        when(docMapper.countActiveByKb(4L)).thenReturn(0L);

        service.delete(4L, 100L);
        verify(kbMapper).logicalDelete(eq(4L));
    }

    private KnowledgeBase persisted(long id, long ownerId, int visibility, Long courseId) {
        KnowledgeBase kb = new KnowledgeBase();
        kb.setId(id);
        kb.setKbName("知识库");
        kb.setDescription("desc");
        kb.setOwnerId(ownerId);
        kb.setVisibility(visibility);
        kb.setCourseId(courseId);
        kb.setDocCount(0);
        kb.setStatus(1);
        return kb;
    }
}
