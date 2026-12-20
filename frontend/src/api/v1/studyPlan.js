import request from '@/utils/request'

// 【教师/教务】发布页可选学生列表（角色学生、账号正常）
export function listPublishableStudents() {
  return request.get('/api/v1/study-plans/students')
}

// 【教师/教务】给指定学生发布学习任务（发布后自动生成记忆曲线提醒）
export function publishStudyPlan(userId, data) {
  return request.post('/api/v1/study-plans/admin/publish', data, { params: { userId } })
}

// 【教师】按班级发布学习任务：可传 studentIds 只发给选中的学生，每人生成一份计划+提醒
export function publishToClass(classId, data, studentIds) {
  return request.post('/api/v1/study-plans/admin/publish-to-class', data, {
    params: { classId, studentIds: studentIds?.length ? studentIds.join(',') : undefined }
  })
}

// 【学生】我的学习计划列表（9.1，分页，可按 courseId/planType/status 过滤）
export function listMyPlans(params) {
  return request.get('/api/v1/study-plans', { params })
}

// 【学生】学习计划详情（9.3，含任务项）
export function getPlanDetail(planId) {
  return request.get(`/api/v1/study-plans/${planId}`)
}

// 【学生】给自己创建学习计划（9.2 复用，无需传 userId）
export function createMyPlan(data) {
  return request.post('/api/v1/study-plans', data)
}

export function deletePlan(planId) {
  return request.delete(`/api/v1/study-plans/${planId}`)
}
