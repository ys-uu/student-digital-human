package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.file.entity.FileRecord;
import com.edu.aitutor.module.file.mapper.FileRecordMapper;
import com.edu.aitutor.module.knowledge.dto.DocumentMountDTO;
import com.edu.aitutor.module.knowledge.dto.IngestCallbackDTO;
import com.edu.aitutor.module.knowledge.entity.KbIngestTask;
import com.edu.aitutor.module.knowledge.entity.KnowledgeBase;
import com.edu.aitutor.module.knowledge.entity.KnowledgeChunk;
import com.edu.aitutor.module.knowledge.entity.KnowledgeDocument;
import com.edu.aitutor.module.knowledge.mapper.KbIngestTaskMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeBaseMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeChunkMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeDocumentMapper;
import com.edu.aitutor.module.knowledge.vo.DocumentVO;
import com.edu.aitutor.module.knowledge.vo.IngestCallbackResultVO;
import com.edu.aitutor.module.knowledge.vo.IngestTriggerVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 文档挂载 / 触发入库 / 回调落库单测：覆盖归属校验、重复触发、重复回调、失败状态。
 */
class KnowledgeDocumentServiceImplTest {

    private final KnowledgeDocumentMapper docMapper = mock(KnowledgeDocumentMapper.class);
    private final KnowledgeChunkMapper chunkMapper = mock(KnowledgeChunkMapper.class);
    private final KnowledgeBaseMapper kbMapper = mock(KnowledgeBaseMapper.class);
    private final KbIngestTaskMapper taskMapper = mock(KbIngestTaskMapper.class);
    private final FileRecordMapper fileMapper = mock(FileRecordMapper.class);
    private final KnowledgeAccessService accessService = mock(KnowledgeAccessService.class);
    private final KnowledgeIngestClient ingestClient = mock(KnowledgeIngestClient.class);
    private final KnowledgeDocumentServiceImpl service = new KnowledgeDocumentServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "knowledgeDocumentMapper", docMapper);
        ReflectionTestUtils.setField(service, "knowledgeChunkMapper", chunkMapper);
        ReflectionTestUtils.setField(service, "knowledgeBaseMapper", kbMapper);
        ReflectionTestUtils.setField(service, "ingestTaskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "fileRecordMapper", fileMapper);
        ReflectionTestUtils.setField(service, "accessService", accessService);
        ReflectionTestUtils.setField(service, "ingestClient", ingestClient);
        ReflectionTestUtils.setField(service, "ingestEstimatedSeconds", 60L);
    }

    private KnowledgeBase kb() {
        KnowledgeBase kb = new KnowledgeBase();
        kb.setId(1L);
        kb.setOwnerId(100L);
        kb.setVisibility(2);
        kb.setCourseId(null);
        kb.setDocCount(0);
        kb.setStatus(1);
        return kb;
    }

    private FileRecord file(long id, long uploaderId, int bizType) {
        FileRecord f = new FileRecord();
        f.setId(id);
        f.setBucketName("documents");
        f.setObjectKey("kb/2026/12/demo.md");
        f.setFileName("sample.md");
        f.setFileType("md");
        f.setFileSize(1024L);
        f.setBizType(bizType);
        f.setUploaderId(uploaderId);
        return f;
    }

    private KnowledgeDocument doc(long id, long kbId, int ingestStatus) {
        KnowledgeDocument d = new KnowledgeDocument();
        d.setId(id);
        d.setKbId(kbId);
        d.setFileId(5L);
        d.setFileUrl("kb/2026/12/demo.md");
        d.setFileType("md");
        d.setDocName("样例文档");
        d.setDocType(5);
        d.setUploaderId(100L);
        d.setIngestStatus(ingestStatus);
        d.setAuditStatus(0);
        d.setIsDeleted(0);
        return d;
    }

    private DocumentMountDTO mountDto(long fileId) {
        DocumentMountDTO dto = new DocumentMountDTO();
        dto.setFileId(fileId);
        dto.setDocName("样例文档");
        dto.setDocType(5);
        return dto;
    }

    @Test
    void mountRejectsFileOwnedByOthers() {
        when(accessService.requireWritable(1L, 100L)).thenReturn(kb());
        when(fileMapper.selectById(5L)).thenReturn(file(5L, 999L, 1));

        assertThatThrownBy(() -> service.mount(1L, mountDto(5L), 100L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1004);
        verify(docMapper, never()).insert(any());
    }

    @Test
    void mountRejectsNonDocumentBizTypeAndMissingFile() {
        when(accessService.requireWritable(1L, 100L)).thenReturn(kb());
        when(fileMapper.selectById(5L)).thenReturn(file(5L, 100L, 2));
        assertThatThrownBy(() -> service.mount(1L, mountDto(5L), 100L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1001);

        when(fileMapper.selectById(6L)).thenReturn(null);
        assertThatThrownBy(() -> service.mount(1L, mountDto(6L), 100L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1005);
    }

    @Test
    void mountCreatesPendingDocumentAndRefreshesDocCount() {
        when(accessService.requireWritable(1L, 100L)).thenReturn(kb());
        when(fileMapper.selectById(5L)).thenReturn(file(5L, 100L, 1));
        when(docMapper.insert(any(KnowledgeDocument.class))).thenAnswer(inv -> {
            KnowledgeDocument d = inv.getArgument(0);
            d.setId(9L);
            return 1;
        });
        when(docMapper.findById(9L)).thenReturn(doc(9L, 1L, 0));

        DocumentVO vo = service.mount(1L, mountDto(5L), 100L);

        assertThat(vo.getId()).isEqualTo("9");
        assertThat(vo.getKbId()).isEqualTo("1");
        assertThat(vo.getIngestStatus()).isZero();
        verify(kbMapper).refreshDocCount(1L);
    }

    @Test
    void listFiltersAndValidatesParams() {
        when(docMapper.countPage(1L, 2, 5, "样例")).thenReturn(1L);
        when(docMapper.selectPage(1L, 2, 5, "样例", 0, 10)).thenReturn(List.of(doc(9L, 1L, 2)));

        PageResult<DocumentVO> page = service.list(1L, 2, 5, " 样例 ", 1, 10, 100L);
        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getList().get(0).getIngestStatus()).isEqualTo(2);
        verify(accessService).requireReadable(1L, 100L);

        assertThatThrownBy(() -> service.list(1L, 9, null, null, 1, 10, 100L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1001);
    }

    @Test
    void triggerIngestReturnsExistingTaskWhenAlreadyProcessing() {
        when(docMapper.findById(10L)).thenReturn(doc(10L, 1L, 1));
        when(accessService.requireWritable(1L, 100L)).thenReturn(kb());
        KbIngestTask active = new KbIngestTask();
        active.setId(3L);
        active.setTaskNo("TASK20261215000000123456");
        active.setStatus(1);
        active.setProgress(10);
        when(taskMapper.findActiveByDocument(10L)).thenReturn(active);

        IngestTriggerVO vo = service.triggerIngest(10L, 100L);

        assertThat(vo.getTaskId()).isEqualTo("TASK20261215000000123456");
        assertThat(vo.getEstimatedSeconds()).isEqualTo(60L);
        verify(taskMapper, never()).insert(any());
        verify(ingestClient, never()).triggerIngest(anyLong(), anyLong(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void triggerIngestCreatesTaskCallsPythonAndMarksProcessing() {
        when(docMapper.findById(10L)).thenReturn(doc(10L, 1L, 0));
        when(accessService.requireWritable(1L, 100L)).thenReturn(kb());
        when(taskMapper.findActiveByDocument(10L)).thenReturn(null);
        when(fileMapper.selectById(5L)).thenReturn(file(5L, 100L, 1));
        when(taskMapper.insert(any(KbIngestTask.class))).thenAnswer(inv -> {
            KbIngestTask t = inv.getArgument(0);
            t.setId(7L);
            return 1;
        });

        IngestTriggerVO vo = service.triggerIngest(10L, 100L);

        assertThat(vo.getTaskId()).startsWith("TASK");
        assertThat(vo.getTaskId()).hasSizeLessThanOrEqualTo(32);
        verify(docMapper).updateIngestStatus(10L, 1, null);
        verify(ingestClient).triggerIngest(eq(10L), eq(1L), eq("documents"), eq("kb/2026/12/demo.md"),
                eq("md"), eq(vo.getTaskId()));
    }

    @Test
    void triggerIngestMarksTaskFailedWhenPythonUnavailable() {
        when(docMapper.findById(10L)).thenReturn(doc(10L, 1L, 0));
        when(accessService.requireWritable(1L, 100L)).thenReturn(kb());
        when(taskMapper.findActiveByDocument(10L)).thenReturn(null);
        when(fileMapper.selectById(5L)).thenReturn(file(5L, 100L, 1));
        when(taskMapper.insert(any(KbIngestTask.class))).thenAnswer(inv -> {
            KbIngestTask t = inv.getArgument(0);
            t.setId(7L);
            return 1;
        });
        doThrow(new IllegalStateException("连接被拒绝")).when(ingestClient)
                .triggerIngest(anyLong(), anyLong(), anyString(), anyString(), anyString(), anyString());

        assertThatThrownBy(() -> service.triggerIngest(10L, 100L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(9999);

        verify(taskMapper).updateStatus(eq(7L), eq(3), eq(100), anyString());
        verify(docMapper).updateIngestStatus(eq(10L), eq(3), anyString());
    }

    private IngestCallbackDTO callback(int status, String error, int chunkCount) {
        IngestCallbackDTO dto = new IngestCallbackDTO();
        dto.setIngestStatus(status);
        dto.setIngestError(error);
        if (chunkCount > 0) {
            List<IngestCallbackDTO.ChunkItem> items = new java.util.ArrayList<>();
            for (int i = 0; i < chunkCount; i++) {
                IngestCallbackDTO.ChunkItem item = new IngestCallbackDTO.ChunkItem();
                item.setChunkIndex(i);
                item.setContent("切片正文" + i);
                item.setContentSummary("摘要" + i);
                item.setSourcePage(1);
                item.setTokenCount(10 + i);
                item.setVectorId("uuid-" + i);
                items.add(item);
            }
            dto.setChunks(items);
        }
        return dto;
    }

    @Test
    void callbackSuccessWritesChunksUpdatesStatusAndTask() {
        when(docMapper.findAnyById(10L)).thenReturn(doc(10L, 1L, 1));
        when(docMapper.findAnyById(10L)).thenReturn(doc(10L, 1L, 1));
        when(kbMapper.findById(1L)).thenReturn(kb());
        KbIngestTask task = new KbIngestTask();
        task.setId(7L);
        task.setStatus(1);
        when(taskMapper.findLatestByDocument(10L)).thenReturn(task);

        IngestCallbackResultVO vo = service.handleCallback(10L, callback(2, null, 2));

        assertThat(vo.getDuplicate()).isFalse();
        assertThat(vo.getChunkCount()).isEqualTo(2L);
        verify(chunkMapper).softDeleteByDocument(10L);
        ArgumentCaptor<List<KnowledgeChunk>> captor = ArgumentCaptor.forClass(List.class);
        verify(chunkMapper).insertBatch(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue().get(0).getChunkIndex()).isZero();
        assertThat(captor.getValue().get(1).getVectorId()).isEqualTo("uuid-1");
        assertThat(captor.getValue().get(0).getDocumentId()).isEqualTo(10L);
        verify(docMapper).updateIngestStatus(10L, 2, null);
        verify(kbMapper).refreshDocCount(1L);
        verify(taskMapper).updateStatus(7L, 2, 100, "入库成功，共 2 个切片");
    }

    @Test
    void callbackDuplicateIsIdempotentAndDoesNotRewriteChunks() {
        when(docMapper.findAnyById(10L)).thenReturn(doc(10L, 1L, 2));
        when(kbMapper.findById(1L)).thenReturn(kb());
        when(chunkMapper.countActiveByDocument(10L)).thenReturn(2L);
        KbIngestTask task = new KbIngestTask();
        task.setId(7L);
        task.setStatus(2);
        when(taskMapper.findLatestByDocument(10L)).thenReturn(task);

        IngestCallbackResultVO vo = service.handleCallback(10L, callback(2, null, 2));

        assertThat(vo.getDuplicate()).isTrue();
        assertThat(vo.getChunkCount()).isEqualTo(2L);
        verify(chunkMapper, never()).softDeleteByDocument(10L);
        verify(chunkMapper, never()).insertBatch(any());
        verify(docMapper, never()).updateIngestStatus(anyLong(), anyInt(), any());
    }

    @Test
    void callbackFailureMarksFailedWithReasonAndClearsChunks() {
        when(docMapper.findAnyById(10L)).thenReturn(doc(10L, 1L, 1));
        when(kbMapper.findById(1L)).thenReturn(kb());
        KbIngestTask task = new KbIngestTask();
        task.setId(7L);
        task.setStatus(1);
        when(taskMapper.findLatestByDocument(10L)).thenReturn(task);

        IngestCallbackResultVO vo = service.handleCallback(10L, callback(3, "不支持的文档格式：pdf", 0));

        assertThat(vo.getDuplicate()).isFalse();
        assertThat(vo.getChunkCount()).isZero();
        verify(chunkMapper).softDeleteByDocument(10L);
        verify(chunkMapper, never()).insertBatch(any());
        verify(docMapper).updateIngestStatus(10L, 3, "不支持的文档格式：pdf");
        verify(taskMapper).updateStatus(7L, 3, 100, "不支持的文档格式：pdf");
    }

    @Test
    void callbackSuccessWithoutChunksIsRejected() {
        when(docMapper.findAnyById(10L)).thenReturn(doc(10L, 1L, 1));
        assertThatThrownBy(() -> service.handleCallback(10L, callback(2, null, 0)))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1001);
    }

    @Test
    void callbackForDeletedDocumentIsIgnored() {
        KnowledgeDocument deleted = doc(10L, 1L, 1);
        deleted.setIsDeleted(1);
        when(docMapper.findAnyById(10L)).thenReturn(deleted);
        when(kbMapper.findById(1L)).thenReturn(kb());

        IngestCallbackResultVO vo = service.handleCallback(10L, callback(2, null, 2));

        assertThat(vo.getDuplicate()).isTrue();
        verify(chunkMapper, never()).insertBatch(any());
        verify(docMapper, never()).updateIngestStatus(anyLong(), anyInt(), any());
    }

    @Test
    void callbackForMissingDocumentReturns1005() {
        when(docMapper.findAnyById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.handleCallback(404L, callback(2, null, 1)))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1005);
    }

    @Test
    void deleteSoftDeletesDocumentChunksAndNotifiesPython() {
        when(docMapper.findById(10L)).thenReturn(doc(10L, 1L, 2));
        when(accessService.requireExists(1L)).thenReturn(kb());
        when(accessService.canWrite(any(), eq(100L))).thenReturn(true);
        when(ingestClient.deleteDocumentVectors(10L)).thenReturn(true);

        service.delete(10L, 100L);

        verify(docMapper).logicalDelete(10L);
        verify(chunkMapper).softDeleteByDocument(10L);
        verify(kbMapper).refreshDocCount(1L);
        verify(ingestClient).deleteDocumentVectors(10L);
    }

    @Test
    void deleteRejectsNonOwner() {
        when(docMapper.findById(10L)).thenReturn(doc(10L, 1L, 2));
        when(accessService.requireExists(1L)).thenReturn(kb());
        when(accessService.canWrite(any(), eq(200L))).thenReturn(false);

        assertThatThrownBy(() -> service.delete(10L, 200L))
                .isInstanceOf(BusinessException.class).extracting("code").isEqualTo(1004);
        verify(docMapper, never()).logicalDelete(10L);
    }
}
