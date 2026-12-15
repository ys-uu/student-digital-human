package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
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
import com.edu.aitutor.module.knowledge.vo.DocumentDetailVO;
import com.edu.aitutor.module.knowledge.vo.DocumentVO;
import com.edu.aitutor.module.knowledge.vo.IngestCallbackResultVO;
import com.edu.aitutor.module.knowledge.vo.IngestTriggerVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 知识库文档业务实现：挂载、列表、详情、删除、触发入库、回调落库。
 */
@Slf4j
@Service
public class KnowledgeDocumentServiceImpl implements KnowledgeDocumentService {

    private static final DateTimeFormatter TASK_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MAX_ERROR_LENGTH = 255;

    @Resource
    private KnowledgeDocumentMapper knowledgeDocumentMapper;
    @Resource
    private KnowledgeChunkMapper knowledgeChunkMapper;
    @Resource
    private KnowledgeBaseMapper knowledgeBaseMapper;
    @Resource
    private KbIngestTaskMapper ingestTaskMapper;
    @Resource
    private FileRecordMapper fileRecordMapper;
    @Resource
    private KnowledgeAccessService accessService;
    @Resource
    private KnowledgeIngestClient ingestClient;

    @Value("${aitutor.knowledge.ingest-estimated-seconds:60}")
    private long ingestEstimatedSeconds = 60L;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentVO mount(Long kbId, DocumentMountDTO dto, Long userId) {
        KnowledgeBase kb = accessService.requireWritable(kbId, userId);
        FileRecord file = fileRecordMapper.selectById(dto.getFileId());
        if (file == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文件不存在或已删除");
        }
        if (!userId.equals(file.getUploaderId())) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "无权使用他人上传的文件");
        }
        if (file.getBizType() == null || file.getBizType() != 1) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "文件业务类型必须为知识库文档（bizType=1）");
        }

        KnowledgeDocument doc = new KnowledgeDocument();
        doc.setKbId(kbId);
        doc.setCourseId(kb.getCourseId());
        doc.setChapterId(dto.getChapterId());
        doc.setDocName(dto.getDocName().trim());
        doc.setDocType(dto.getDocType());
        doc.setFileId(file.getId());
        doc.setFileUrl(file.getObjectKey());
        doc.setFileType(file.getFileType());
        doc.setFileSize(file.getFileSize());
        doc.setUploaderId(userId);
        doc.setVersionNo("v1.0");
        doc.setAuditStatus(0);
        doc.setIngestStatus(0);
        doc.setIngestError(null);
        knowledgeDocumentMapper.insert(doc);
        knowledgeBaseMapper.refreshDocCount(kbId);

        log.info("挂载文档成功 documentId={} kbId={} fileId={} docName={} operator={}",
                doc.getId(), kbId, file.getId(), doc.getDocName(), userId);
        return KnowledgeConverter.toDocumentVO(knowledgeDocumentMapper.findById(doc.getId()));
    }

    @Override
    public PageResult<DocumentVO> list(Long kbId, Integer ingestStatus, Integer docType, String keyword,
                                       int page, int pageSize, Long userId) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "分页参数非法");
        }
        if (ingestStatus != null && (ingestStatus < 0 || ingestStatus > 3)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "入库状态非法");
        }
        if (docType != null && (docType < 1 || docType > 5)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "文档类型非法");
        }
        accessService.requireReadable(kbId, userId);
        String kw = keyword == null ? null : keyword.trim();
        int offset = (page - 1) * pageSize;
        long total = knowledgeDocumentMapper.countPage(kbId, ingestStatus, docType, kw);
        List<DocumentVO> list = knowledgeDocumentMapper.selectPage(kbId, ingestStatus, docType, kw, offset, pageSize)
                .stream().map(KnowledgeConverter::toDocumentVO).toList();
        return new PageResult<>(total, list);
    }

    @Override
    public DocumentDetailVO detail(Long id, Long userId) {
        KnowledgeDocument doc = requireDocument(id);
        KnowledgeBase kb = accessService.requireReadable(doc.getKbId(), userId);
        long chunkCount = knowledgeChunkMapper.countActiveByDocument(id);
        FileRecord file = doc.getFileId() == null ? null : fileRecordMapper.selectById(doc.getFileId());
        DocumentDetailVO vo = KnowledgeConverter.toDocumentDetailVO(doc, chunkCount, file);
        if (vo.getKbId() == null) {
            vo.setKbId(String.valueOf(kb.getId()));
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long userId) {
        KnowledgeDocument doc = requireDocument(id);
        KnowledgeBase kb = accessService.requireExists(doc.getKbId());
        if (!accessService.canWrite(kb, userId)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "无权移除该文档");
        }
        knowledgeDocumentMapper.logicalDelete(id);
        knowledgeChunkMapper.softDeleteByDocument(id);
        knowledgeBaseMapper.refreshDocCount(kb.getId());

        KbIngestTask active = ingestTaskMapper.findActiveByDocument(id);
        if (active != null) {
            ingestTaskMapper.updateStatus(active.getId(), 3, 100, "文档已移除，入库任务终止");
        }
        log.info("移除知识库文档成功 documentId={} kbId={} operator={}", id, kb.getId(), userId);

        // 通知 Python 按 document_id 清理 Qdrant 向量；失败不阻塞移除，记录告警待人工核对
        if (ingestClient.deleteDocumentVectors(id)) {
            log.info("已通知 AI 服务清理文档向量 documentId={}", id);
        } else {
            log.warn("通知 AI 服务清理文档向量失败，请人工核对索引 documentId={}", id);
        }
    }

    @Override
    public IngestTriggerVO triggerIngest(Long id, Long userId) {
        KnowledgeDocument doc = requireDocument(id);
        KnowledgeBase kb = accessService.requireWritable(doc.getKbId(), userId);

        // 幂等：已有待处理/处理中任务时直接返回同一个任务，不重复触发
        KbIngestTask active = ingestTaskMapper.findActiveByDocument(id);
        if (active != null) {
            log.info("重复触发入库命中处理中任务 documentId={} taskNo={} operator={}",
                    id, active.getTaskNo(), userId);
            return buildTriggerVO(active.getTaskNo());
        }

        FileRecord file = doc.getFileId() == null ? null : fileRecordMapper.selectById(doc.getFileId());
        if (file == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文档来源文件不存在，无法入库");
        }
        String objectKey = file.getObjectKey() != null ? file.getObjectKey() : doc.getFileUrl();

        knowledgeDocumentMapper.updateIngestStatus(id, 1, null);
        KbIngestTask task = new KbIngestTask();
        task.setTaskNo(generateTaskNo());
        task.setDocumentId(id);
        task.setKbId(kb.getId());
        task.setUserId(userId);
        task.setStatus(1);
        task.setProgress(10);
        task.setMsg("已提交入库任务");
        ingestTaskMapper.insert(task);

        try {
            ingestClient.triggerIngest(id, kb.getId(), file.getBucketName(), objectKey,
                    doc.getFileType(), task.getTaskNo());
        } catch (Exception e) {
            String reason = abbreviate("触发入库失败：" + e.getMessage(), MAX_ERROR_LENGTH);
            ingestTaskMapper.updateStatus(task.getId(), 3, 100, reason);
            knowledgeDocumentMapper.updateIngestStatus(id, 3, reason);
            log.error("触发入库失败 documentId={} kbId={} taskNo={} operator={} err={}",
                    id, kb.getId(), task.getTaskNo(), userId, e.getMessage());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "触发入库失败，请稍后重试");
        }

        log.info("触发入库成功 documentId={} kbId={} taskNo={} operator={}",
                id, kb.getId(), task.getTaskNo(), userId);
        return buildTriggerVO(task.getTaskNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IngestCallbackResultVO handleCallback(Long documentId, IngestCallbackDTO dto) {
        KnowledgeDocument doc = knowledgeDocumentMapper.findAnyById(documentId);
        if (doc == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文档不存在");
        }
        int status = dto.getIngestStatus();
        if (status == 2 && (dto.getChunks() == null || dto.getChunks().isEmpty())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "成功回调必须包含切片列表");
        }

        // 文档已逻辑删除：忽略回调，不复活文档、不写切片
        if (doc.getIsDeleted() != null && doc.getIsDeleted() == 1) {
            log.info("入库回调忽略：文档已移除 documentId={} ingestStatus={}", documentId, status);
            IngestCallbackResultVO vo = new IngestCallbackResultVO();
            vo.setDocumentId(String.valueOf(documentId));
            vo.setIngestStatus(status);
            vo.setChunkCount(0L);
            vo.setDocCount(currentDocCount(doc.getKbId()));
            vo.setDuplicate(Boolean.TRUE);
            return vo;
        }

        // 幂等：文档已处于回调目标状态（重复回调 / 重试同结果），不重复写切片
        boolean duplicate = Objects.equals(doc.getIngestStatus(), status);
        if (duplicate) {
            syncTaskOnDuplicate(documentId, status, dto.getIngestError());
            log.info("入库回调重复，幂等跳过 documentId={} ingestStatus={}", documentId, status);
            IngestCallbackResultVO vo = new IngestCallbackResultVO();
            vo.setDocumentId(String.valueOf(documentId));
            vo.setIngestStatus(status);
            vo.setChunkCount(knowledgeChunkMapper.countActiveByDocument(documentId));
            vo.setDocCount(currentDocCount(doc.getKbId()));
            vo.setDuplicate(Boolean.TRUE);
            return vo;
        }

        // 先清旧切片：重试/失败时保证不残留旧切片，成功后写入新切片
        knowledgeChunkMapper.softDeleteByDocument(documentId);
        int inserted = 0;
        if (status == 2) {
            List<KnowledgeChunk> chunks = new ArrayList<>(dto.getChunks().size());
            for (IngestCallbackDTO.ChunkItem item : dto.getChunks()) {
                KnowledgeChunk chunk = new KnowledgeChunk();
                chunk.setDocumentId(documentId);
                chunk.setCourseId(doc.getCourseId());
                chunk.setChunkIndex(item.getChunkIndex());
                chunk.setContent(item.getContent());
                chunk.setContentSummary(abbreviate(item.getContentSummary(), 500));
                chunk.setSourcePage(item.getSourcePage());
                chunk.setTokenCount(item.getTokenCount());
                chunk.setVectorId(abbreviate(item.getVectorId(), 64));
                chunks.add(chunk);
            }
            knowledgeChunkMapper.insertBatch(chunks);
            inserted = chunks.size();
        }

        String error = null;
        if (status == 3) {
            String raw = dto.getIngestError();
            error = abbreviate(raw == null || raw.isBlank() ? "入库失败" : raw.trim(), MAX_ERROR_LENGTH);
        }
        knowledgeDocumentMapper.updateIngestStatus(documentId, status, error);
        knowledgeBaseMapper.refreshDocCount(doc.getKbId());

        KbIngestTask latest = ingestTaskMapper.findLatestByDocument(documentId);
        if (latest != null) {
            String msg = status == 2 ? "入库成功，共 " + inserted + " 个切片" : error;
            ingestTaskMapper.updateStatus(latest.getId(), status, 100, abbreviate(msg, MAX_ERROR_LENGTH));
        }

        log.info("入库回调落库完成 documentId={} kbId={} ingestStatus={} chunks={}",
                documentId, doc.getKbId(), status, inserted);
        IngestCallbackResultVO vo = new IngestCallbackResultVO();
        vo.setDocumentId(String.valueOf(documentId));
        vo.setIngestStatus(status);
        vo.setChunkCount(status == 2 ? (long) inserted : 0L);
        vo.setDocCount(currentDocCount(doc.getKbId()));
        vo.setDuplicate(Boolean.FALSE);
        return vo;
    }

    private void syncTaskOnDuplicate(Long documentId, int status, String ingestError) {
        KbIngestTask latest = ingestTaskMapper.findLatestByDocument(documentId);
        if (latest == null || Objects.equals(latest.getStatus(), status)) {
            return;
        }
        String msg = status == 2 ? "入库成功" : abbreviate(
                ingestError == null || ingestError.isBlank() ? "入库失败" : ingestError.trim(), MAX_ERROR_LENGTH);
        ingestTaskMapper.updateStatus(latest.getId(), status, 100, msg);
    }

    private int currentDocCount(Long kbId) {
        KnowledgeBase kb = kbId == null ? null : knowledgeBaseMapper.findById(kbId);
        return kb == null || kb.getDocCount() == null ? 0 : kb.getDocCount();
    }

    private KnowledgeDocument requireDocument(Long id) {
        KnowledgeDocument doc = id == null ? null : knowledgeDocumentMapper.findById(id);
        if (doc == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文档不存在");
        }
        if (doc.getKbId() == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "文档未挂载到知识库");
        }
        return doc;
    }

    private IngestTriggerVO buildTriggerVO(String taskNo) {
        IngestTriggerVO vo = new IngestTriggerVO();
        vo.setTaskId(taskNo);
        vo.setEstimatedSeconds(ingestEstimatedSeconds);
        return vo;
    }

    private String generateTaskNo() {
        return "TASK" + TASK_TIME.format(LocalDateTime.now())
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
