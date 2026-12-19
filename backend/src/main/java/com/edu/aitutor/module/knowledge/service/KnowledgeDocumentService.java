package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.knowledge.dto.DocumentMountDTO;
import com.edu.aitutor.module.knowledge.dto.IngestCallbackDTO;
import com.edu.aitutor.module.knowledge.vo.DocumentDetailVO;
import com.edu.aitutor.module.knowledge.vo.DocumentVO;
import com.edu.aitutor.module.knowledge.vo.IngestCallbackResultVO;
import com.edu.aitutor.module.knowledge.vo.IngestTriggerVO;

/**
 * 知识库文档业务（接口文档 17.4 / 17.6.5）。
 */
public interface KnowledgeDocumentService {

    /** 17.4.1 挂载文档到知识库 */
    DocumentVO mount(Long kbId, DocumentMountDTO dto, Long userId);

    /** 17.4.3 文档列表 */
    PageResult<DocumentVO> list(Long kbId, Integer ingestStatus, Integer docType, String keyword,
                                int page, int pageSize, Long userId);

    /** 17.4.4 文档详情 */
    DocumentDetailVO detail(Long id, Long userId);

    /** 17.4.4 文档删除（逻辑删文档与切片，通知 Python 清向量） */
    void delete(Long id, Long userId);

    /** 17.4.2 触发 RAG 入库 */
    IngestTriggerVO triggerIngest(Long id, Long userId);

    /** 17.6.5 入库结果回调（幂等） */
    IngestCallbackResultVO handleCallback(Long documentId, IngestCallbackDTO dto);
}
