import request from '@/utils/request'

// 【教师/教务】发布页可选学生列表（角色学生、账号正常）
export function listPublishableStudents() {
  return request.get('/api/v1/study-plans/students')
}

// 【教师/教务】给指定学生发布学习任务（发布后自动生成记忆曲线提醒）
export function publishStudyPlan(userId, data) {
  return request.post('/api/v1/study-plans/admin/publish', data, { params: { userId } })
}
