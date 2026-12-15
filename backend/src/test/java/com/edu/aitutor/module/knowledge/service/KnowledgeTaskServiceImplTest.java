package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.knowledge.entity.KbIngestTask;
import com.edu.aitutor.module.knowledge.mapper.KbIngestTaskMapper;
import com.edu.aitutor.module.knowledge.vo.TaskProgressVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 4.9 任务进度查询单测：返回 {status, progress, msg} 并校验任务归属。
 */
class KnowledgeTaskServiceImplTest {

    private final KbIngestTaskMapper taskMapper = mock(KbIngestTaskMapper.class);
    private final KnowledgeAccessService accessService = mock(KnowledgeAccessService.class);
    private final KnowledgeTaskServiceImpl service = new KnowledgeTaskServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "ingestTaskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "accessService", accessService);
    }

    private KbIngestTask task(long userId, int status) {
        KbIngestTask t = new KbIngestTask();
        t.setId(1L);
        t.setTaskNo("TASK001");
        t.setDocumentId(10L);
        t.setKbId(1L);
        t.setUserId(userId);
        t.setStatus(status);
        t.setProgress(status == 2 ? 100 : 10);
        t.setMsg("msg");
        return t;
    }

    @Test
    void returnsProgressForOwner() {
        when(taskMapper.findByTaskNo("TASK001")).thenReturn(task(100L, 2));

        TaskProgressVO vo = service.getTask("TASK001", 100L);

        assertThat(vo.getTaskId()).isEqualTo("TASK001");
        assertThat(vo.getStatus()).isEqualTo(2);
        assertThat(vo.getProgress()).isEqualTo(100);
        assertThat(vo.getMsg()).isEqualTo("msg");
        assertThat(vo.getDocumentId()).isEqualTo("10");
    }

    @Test
    void rejectsOtherUserAndMissingTask() {
        when(taskMapper.findByTaskNo("TASK001")).thenReturn(task(100L, 1));
        when(accessService.isAdmin(200L)).thenReturn(false);
        when(accessService.isAdmin(100L)).thenReturn(false);

        assertThatThrownBy(() -> service.getTask("TASK001", 200L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1004);
        assertThatThrownBy(() -> service.getTask("NO_SUCH", 100L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1005);
    }
}
