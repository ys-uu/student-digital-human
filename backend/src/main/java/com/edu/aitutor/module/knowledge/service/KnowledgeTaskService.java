package com.edu.aitutor.module.knowledge.service;

import com.edu.aitutor.module.knowledge.vo.TaskProgressVO;

/**
 * 通用异步任务进度查询（接口文档 4.9），当前承接文档入库任务 kb_ingest_task。
 */
public interface KnowledgeTaskService {

    TaskProgressVO getTask(String taskNo, Long userId);
}
