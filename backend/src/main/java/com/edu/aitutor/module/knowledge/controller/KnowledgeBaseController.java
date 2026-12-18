package com.edu.aitutor.module.knowledge.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.knowledge.dto.KbCreateDTO;
import com.edu.aitutor.module.knowledge.dto.KbUpdateDTO;
import com.edu.aitutor.module.knowledge.service.KnowledgeBaseService;
import com.edu.aitutor.module.knowledge.vo.KbVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识库管理接口（接口文档 17.2）：创建、权限过滤列表、详情、更新、删除。
 */
@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/kb")
public class KnowledgeBaseController {

    @Resource
    private KnowledgeBaseService knowledgeBaseService;

    /** 17.2.1 创建知识库 */
    @OperationLog(title = "创建知识库", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<KbVO> create(@Valid @RequestBody KbCreateDTO dto) {
        return Result.success(knowledgeBaseService.create(dto, SecurityUtils.currentUserId()));
    }

    /** 17.2.2 知识库列表（按权限过滤） */
    @GetMapping
    public Result<PageResult<KbVO>> list(
            @RequestParam(required = false) Integer visibility,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "10") int pageSize) {
        return Result.success(knowledgeBaseService.list(
                SecurityUtils.currentUserId(), visibility, keyword, page, pageSize));
    }

    /** 17.2.3 知识库详情 */
    @GetMapping("/{id}")
    public Result<KbVO> detail(@PathVariable Long id) {
        return Result.success(knowledgeBaseService.detail(id, SecurityUtils.currentUserId()));
    }

    /** 17.2.4 更新知识库 */
    @OperationLog(title = "更新知识库", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}")
    public Result<KbVO> update(@PathVariable Long id, @Valid @RequestBody KbUpdateDTO dto) {
        return Result.success(knowledgeBaseService.update(id, dto, SecurityUtils.currentUserId()));
    }

    /** 17.2.5 删除知识库 */
    @OperationLog(title = "删除知识库", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        knowledgeBaseService.delete(id, SecurityUtils.currentUserId());
        return Result.success(null);
    }
}
