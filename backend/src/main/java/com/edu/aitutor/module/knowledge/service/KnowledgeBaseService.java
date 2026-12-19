package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.knowledge.dto.KbCreateDTO;
import com.edu.aitutor.module.knowledge.dto.KbUpdateDTO;
import com.edu.aitutor.module.knowledge.vo.KbVO;

/**
 * 知识库管理业务（接口文档 17.2）。
 */
public interface KnowledgeBaseService {

    KbVO create(KbCreateDTO dto, Long userId);

    PageResult<KbVO> list(Long userId, Integer visibility, String keyword, int page, int pageSize);

    KbVO detail(Long id, Long userId);

    KbVO update(Long id, KbUpdateDTO dto, Long userId);

    void delete(Long id, Long userId);
}
