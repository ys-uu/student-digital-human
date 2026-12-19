package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.module.file.entity.FileRecord;
import com.edu.aitutor.module.knowledge.entity.KbIngestTask;
import com.edu.aitutor.module.knowledge.entity.KnowledgeBase;
import com.edu.aitutor.module.knowledge.entity.KnowledgeDocument;
import com.edu.aitutor.module.knowledge.vo.DocumentDetailVO;
import com.edu.aitutor.module.knowledge.vo.DocumentVO;
import com.edu.aitutor.module.knowledge.vo.KbVO;
import com.edu.aitutor.module.knowledge.vo.TaskProgressVO;

/**
 * 实体到视图对象的转换：所有 ID 统一转字符串，避免前端大整数精度丢失。
 */
public final class KnowledgeConverter {

    private KnowledgeConverter() {
    }

    private static String str(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    public static KbVO toKbVO(KnowledgeBase kb) {
        KbVO vo = new KbVO();
        vo.setId(str(kb.getId()));
        vo.setKbName(kb.getKbName());
        vo.setDescription(kb.getDescription());
        vo.setOwnerId(str(kb.getOwnerId()));
        vo.setVisibility(kb.getVisibility());
        vo.setCourseId(str(kb.getCourseId()));
        vo.setDocCount(kb.getDocCount());
        vo.setStatus(kb.getStatus());
        vo.setCreateTime(kb.getCreateTime());
        vo.setUpdateTime(kb.getUpdateTime());
        return vo;
    }

    public static DocumentVO toDocumentVO(KnowledgeDocument doc) {
        DocumentVO vo = new DocumentVO();
        fillDocument(vo, doc);
        return vo;
    }

    public static DocumentDetailVO toDocumentDetailVO(KnowledgeDocument doc, long chunkCount, FileRecord file) {
        DocumentDetailVO vo = new DocumentDetailVO();
        fillDocument(vo, doc);
        vo.setChunkCount(chunkCount);
        if (file != null) {
            vo.setFileName(file.getFileName());
            vo.setBucketName(file.getBucketName());
            vo.setObjectKey(file.getObjectKey());
        }
        return vo;
    }

    private static void fillDocument(DocumentVO vo, KnowledgeDocument doc) {
        vo.setId(str(doc.getId()));
        vo.setKbId(str(doc.getKbId()));
        vo.setFileId(str(doc.getFileId()));
        vo.setDocName(doc.getDocName());
        vo.setDocType(doc.getDocType());
        vo.setFileType(doc.getFileType());
        vo.setFileSize(doc.getFileSize());
        vo.setChapterId(str(doc.getChapterId()));
        vo.setUploaderId(str(doc.getUploaderId()));
        vo.setAuditStatus(doc.getAuditStatus());
        vo.setIngestStatus(doc.getIngestStatus());
        vo.setIngestError(doc.getIngestError());
        vo.setCreateTime(doc.getCreateTime());
        vo.setUpdateTime(doc.getUpdateTime());
    }

    public static TaskProgressVO toTaskVO(KbIngestTask task) {
        TaskProgressVO vo = new TaskProgressVO();
        vo.setTaskId(task.getTaskNo());
        vo.setStatus(task.getStatus());
        vo.setProgress(task.getProgress());
        vo.setMsg(task.getMsg());
        vo.setDocumentId(str(task.getDocumentId()));
        vo.setKbId(str(task.getKbId()));
        vo.setCreateTime(task.getCreateTime());
        vo.setUpdateTime(task.getUpdateTime());
        return vo;
    }
}
