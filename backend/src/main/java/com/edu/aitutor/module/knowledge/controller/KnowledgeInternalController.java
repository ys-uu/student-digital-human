package com.edu.aitutor.module.knowledge.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.knowledge.dto.IngestCallbackDTO;
import com.edu.aitutor.module.knowledge.service.KnowledgeAccessService;
import com.edu.aitutor.module.knowledge.service.KnowledgeDocumentService;
import com.edu.aitutor.module.knowledge.vo.IngestCallbackResultVO;
import com.edu.aitutor.module.knowledge.vo.KbAccessVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（接口文档 17.6.3 / 17.6.5），仅 Docker 内部网络可达：
 * 不做用户 JWT 校验，但由 InternalTokenFilter 强制校验 X-Internal-Token；外部经 Nginx 返回 404。
 */
@RestController
@RequestMapping("/internal")
public class KnowledgeInternalController {

    @Resource
    private KnowledgeAccessService accessService;
    @Resource
    private KnowledgeDocumentService knowledgeDocumentService;

    /** 17.6.3 知识库访问校验：{allowed, visibility}，allowed=false 时调用方不可检索 */
    @GetMapping("/kb/{kbId}/access")
    public Result<KbAccessVO> kbAccess(@PathVariable Long kbId,
                                       @RequestParam("userId") Long userId) {
        return Result.success(accessService.checkAccess(kbId, userId));
    }

    /** 17.6.5 入库结果回调：写切片、更新文档状态与 docCount，重复回调幂等 */
    @OperationLog(title = "文档入库结果回调", businessType = BusinessType.UPDATE)
    @PutMapping("/documents/{documentId}/ingest-callback")
    public Result<IngestCallbackResultVO> ingestCallback(@PathVariable Long documentId,
                                                         @Valid @RequestBody IngestCallbackDTO dto) {
        return Result.success(knowledgeDocumentService.handleCallback(documentId, dto));
    }
}
