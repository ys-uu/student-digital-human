package com.edu.aitutor.module.knowledge.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.knowledge.dto.DocumentMountDTO;
import com.edu.aitutor.module.knowledge.service.KnowledgeDocumentService;
import com.edu.aitutor.module.knowledge.vo.DocumentDetailVO;
import com.edu.aitutor.module.knowledge.vo.DocumentVO;
import com.edu.aitutor.module.knowledge.vo.IngestTriggerVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识库文档接口（接口文档 17.4）：挂载、列表、详情、删除、触发入库。
 */
@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/kb")
public class KnowledgeDocumentController {

    @Resource
    private KnowledgeDocumentService knowledgeDocumentService;

    /** 17.4.1 挂载文档到知识库 */
    @OperationLog(title = "挂载知识库文档", businessType = BusinessType.INSERT)
    @PostMapping("/{kbId}/documents")
    public Result<DocumentVO> mount(@PathVariable Long kbId, @Valid @RequestBody DocumentMountDTO dto) {
        return Result.success(knowledgeDocumentService.mount(kbId, dto, SecurityUtils.currentUserId()));
    }

    /** 17.4.3 文档列表 */
    @GetMapping("/{kbId}/documents")
    public Result<PageResult<DocumentVO>> list(
            @PathVariable Long kbId,
            @RequestParam(required = false) Integer ingestStatus,
            @RequestParam(required = false) Integer docType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "10") int pageSize) {
        return Result.success(knowledgeDocumentService.list(
                kbId, ingestStatus, docType, keyword, page, pageSize, SecurityUtils.currentUserId()));
    }

    /** 17.4.4 文档详情 */
    @GetMapping("/documents/{id}")
    public Result<DocumentDetailVO> detail(@PathVariable Long id) {
        return Result.success(knowledgeDocumentService.detail(id, SecurityUtils.currentUserId()));
    }

    /** 17.4.4 删除文档（逻辑删文档与切片并清理向量） */
    @OperationLog(title = "移除知识库文档", businessType = BusinessType.DELETE)
    @DeleteMapping("/documents/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        knowledgeDocumentService.delete(id, SecurityUtils.currentUserId());
        return Result.success(null);
    }

    /** 17.4.2 触发 RAG 入库 */
    @OperationLog(title = "触发文档入库", businessType = BusinessType.OTHER)
    @PostMapping("/documents/{id}/ingest")
    public Result<IngestTriggerVO> ingest(@PathVariable Long id) {
        return Result.success(knowledgeDocumentService.triggerIngest(id, SecurityUtils.currentUserId()));
    }
}
