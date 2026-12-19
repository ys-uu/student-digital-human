package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.knowledge.entity.KnowledgeBase;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeAccessMapper;
import com.edu.aitutor.module.knowledge.mapper.KnowledgeBaseMapper;
import com.edu.aitutor.module.knowledge.vo.KbAccessVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

/**
 * 知识库访问控制：统一可见范围判定与写权限判定，供对外接口与内部访问校验共用。
 *
 * <p>可见范围（接口文档 17.2.2 / 17.6.3）：
 * 私有库（1）仅所有者；公共库（2）全体登录用户；课程库（3）限课程成员/任课教师；
 * 教务管理员（role=3）可维护全部知识库。</p>
 */
@Service
public class KnowledgeAccessService {

    /** 教务 / 管理员角色值 */
    public static final int ROLE_ADMIN = 3;
    public static final int ROLE_TEACHER = 2;

    @Resource
    private KnowledgeBaseMapper knowledgeBaseMapper;
    @Resource
    private KnowledgeAccessMapper knowledgeAccessMapper;

    public Integer roleOf(Long userId) {
        return userId == null ? null : knowledgeAccessMapper.selectRole(userId);
    }

    public boolean isAdmin(Long userId) {
        Integer role = roleOf(userId);
        return role != null && role == ROLE_ADMIN;
    }

    /** 查询未删除知识库，不存在抛 1005 */
    public KnowledgeBase requireExists(Long kbId) {
        KnowledgeBase kb = kbId == null ? null : knowledgeBaseMapper.findById(kbId);
        if (kb == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "知识库不存在");
        }
        return kb;
    }

    public boolean canRead(KnowledgeBase kb, Long userId) {
        if (kb == null || userId == null) {
            return false;
        }
        if (isAdmin(userId)) {
            return true;
        }
        if (userId.equals(kb.getOwnerId())) {
            return true;
        }
        Integer visibility = kb.getVisibility();
        if (visibility == null) {
            return false;
        }
        return switch (visibility) {
            case 2 -> true;
            case 3 -> kb.getCourseId() != null
                    && knowledgeAccessMapper.isCourseMember(kb.getCourseId(), userId);
            default -> false;
        };
    }

    /** 写权限：所有者或教务管理员 */
    public boolean canWrite(KnowledgeBase kb, Long userId) {
        if (kb == null || userId == null) {
            return false;
        }
        return userId.equals(kb.getOwnerId()) || isAdmin(userId);
    }

    public KnowledgeBase requireReadable(Long kbId, Long userId) {
        KnowledgeBase kb = requireExists(kbId);
        if (!canRead(kb, userId)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "无权访问该知识库");
        }
        return kb;
    }

    /**
     * 内部接口 17.6.3：判断 userId 能否访问 kbId，返回 {allowed, visibility}。
     * 知识库不存在或已删除时 allowed=false；判定口径与 17.2.2 列表一致。
     */
    public KbAccessVO checkAccess(Long kbId, Long userId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "userId 不能为空");
        }
        KbAccessVO vo = new KbAccessVO();
        KnowledgeBase kb = kbId == null ? null : knowledgeBaseMapper.findById(kbId);
        if (kb == null) {
            vo.setAllowed(false);
            vo.setVisibility(null);
            return vo;
        }
        vo.setVisibility(kb.getVisibility());
        vo.setAllowed(canRead(kb, userId));
        return vo;
    }

    public KnowledgeBase requireWritable(Long kbId, Long userId) {
        KnowledgeBase kb = requireExists(kbId);
        if (!canWrite(kb, userId)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "无权修改该知识库");
        }
        return kb;
    }
}
