import request from '@/utils/request'

// 今日任务与任务完成（接口文档 9.4 / 9.5）

// 9.4 今日任务：今日/逾期未完成 + 今日已完成
export function getTodayTasks() {
  return request.get('/api/v1/plan-tasks/today')
}

// 9.5 完成任务（校验本人归属，重复提交保持同一完成状态）
export function finishTask(taskId) {
  return request.post(`/api/v1/plan-tasks/${taskId}/finish`)
}
