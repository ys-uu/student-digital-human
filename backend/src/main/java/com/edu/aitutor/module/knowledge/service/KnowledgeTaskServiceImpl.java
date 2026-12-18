package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.knowledge.entity.KbIngestTask;
import com.edu.aitutor.module.knowledge.mapper.KbIngestTaskMapper;
import com.edu.aitutor.module.knowledge.vo.TaskProgressVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

/**
 * 任务进度查询：校验任务归属（仅触发人或教务可查），口径对齐 4.9。
 */
@Service
public class KnowledgeTaskServiceImpl implements KnowledgeTaskService {

    @Resource
    private KbIngestTaskMapper ingestTaskMapper;
    @Resource
    private KnowledgeAccessService accessService;

    @Override
    public TaskProgressVO getTask(String taskNo, Long userId) {
        if (taskNo == null || taskNo.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "任务编号不能为空");
        }
        KbIngestTask task = ingestTaskMapper.findByTaskNo(taskNo.trim());
        if (task == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "任务不存在");
        }
        if (!userId.equals(task.getUserId()) && !accessService.isAdmin(userId)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "无权查看该任务");
        }
        return KnowledgeConverter.toTaskVO(task);
    }
}
