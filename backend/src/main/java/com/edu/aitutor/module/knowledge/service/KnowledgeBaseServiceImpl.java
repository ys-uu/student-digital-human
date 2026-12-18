package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.knowledge.dto.KbCreateDTO;
import com.edu.aitutor.module.knowledge.dto.KbUpdateDTO;
import com.edu.aitutor.module.knowledge.entity.KnowledgeBase;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeAccessMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeBaseMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeDocumentMapper;
import com.edu.aitutor.module.knowledge.vo.KbVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 知识库管理业务实现：创建、权限过滤列表、详情、更新、逻辑删除。
 */
@Slf4j
@Service
public class KnowledgeBaseServiceImpl implements KnowledgeBaseService {

    @Resource
    private KnowledgeBaseMapper knowledgeBaseMapper;
    @Resource
    private KnowledgeAccessMapper knowledgeAccessMapper;
    @Resource
    private KnowledgeDocumentMapper knowledgeDocumentMapper;
    @Resource
    private KnowledgeAccessService accessService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public KbVO create(KbCreateDTO dto, Long userId) {
        int visibility = dto.getVisibility();
        Integer role = accessService.roleOf(userId);
        if (visibility == 2 && (role == null
                || (role != KnowledgeAccessService.ROLE_TEACHER && role != KnowledgeAccessService.ROLE_ADMIN))) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "仅教师或教务可创建公共知识库");
        }
        Long courseId = dto.getCourseId();
        if (visibility == 3) {
            if (courseId == null) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "课程库必须指定关联课程");
            }
            if (!knowledgeAccessMapper.courseExists(courseId)) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "关联课程不存在");
            }
        } else {
            // 私有/公共库不关联课程
            courseId = null;
        }

        KnowledgeBase kb = new KnowledgeBase();
        kb.setKbName(dto.getKbName().trim());
        kb.setDescription(dto.getDescription());
        kb.setOwnerId(userId);
        kb.setVisibility(visibility);
        kb.setCourseId(courseId);
        kb.setDocCount(0);
        kb.setStatus(1);
        knowledgeBaseMapper.insert(kb);

        log.info("创建知识库成功 kbId={} kbName={} visibility={} courseId={} operator={}",
                kb.getId(), kb.getKbName(), visibility, courseId, userId);
        return KnowledgeConverter.toKbVO(knowledgeBaseMapper.findById(kb.getId()));
    }

    @Override
    public PageResult<KbVO> list(Long userId, Integer visibility, String keyword, int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "分页参数非法");
        }
        if (visibility != null && (visibility < 1 || visibility > 3)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "可见范围非法");
        }
        String kw = keyword == null ? null : keyword.trim();
        int admin = accessService.isAdmin(userId) ? 1 : 0;
        int offset = (page - 1) * pageSize;
        long total = knowledgeBaseMapper.countAccessible(userId, admin, visibility, kw);
        List<KbVO> list = knowledgeBaseMapper.selectAccessible(userId, admin, visibility, kw, offset, pageSize)
                .stream().map(KnowledgeConverter::toKbVO).toList();
        return new PageResult<>(total, list);
    }

    @Override
    public KbVO detail(Long id, Long userId) {
        KnowledgeBase kb = accessService.requireReadable(id, userId);
        return KnowledgeConverter.toKbVO(kb);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public KbVO update(Long id, KbUpdateDTO dto, Long userId) {
        KnowledgeBase existing = accessService.requireExists(id);
        if (!accessService.canWrite(existing, userId)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "仅所有者或教务可修改知识库");
        }
        if (dto.getKbName() != null && dto.getKbName().isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "知识库名称不能为空");
        }
        KnowledgeBase patch = new KnowledgeBase();
        patch.setId(id);
        patch.setKbName(dto.getKbName() == null ? null : dto.getKbName().trim());
        patch.setDescription(dto.getDescription());
        patch.setStatus(dto.getStatus());
        knowledgeBaseMapper.update(patch);

        log.info("更新知识库成功 kbId={} kbName={} status={} operator={}",
                id, dto.getKbName(), dto.getStatus(), userId);
        return KnowledgeConverter.toKbVO(accessService.requireExists(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long userId) {
        KnowledgeBase kb = accessService.requireExists(id);
        if (!accessService.canWrite(kb, userId)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "仅所有者或教务可删除知识库");
        }
        long activeDocs = knowledgeDocumentMapper.countActiveByKb(id);
        if (activeDocs > 0) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "知识库内仍有 " + activeDocs + " 份文档，请先移除文档后再删除知识库");
        }
        knowledgeBaseMapper.logicalDelete(id);
        log.info("删除知识库成功 kbId={} kbName={} operator={}", id, kb.getKbName(), userId);
    }
}
