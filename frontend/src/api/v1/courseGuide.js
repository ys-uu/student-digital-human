import request from '@/utils/request'

// 课程导学（接口文档 4.1 / 4.2 / 4.4 / 4.5 / 4.6），courseId 指向开课记录 course.id

// 4.1 学生可浏览的开课记录列表（分页）
export function listCourses(params) {
  return request.get('/api/v1/student/courses', { params })
}

// 4.2 课程详情 + 导学总览
export function getCourseDetail(courseId) {
  return request.get(`/api/v1/student/courses/${courseId}`)
}

// 4.4 章节树
export function listChapters(courseId) {
  return request.get(`/api/v1/student/courses/${courseId}/chapters`)
}

// 4.5 知识点列表（可按章节过滤）
export function listKnowledgePoints(courseId, chapterId) {
  return request.get(`/api/v1/student/courses/${courseId}/knowledge-points`, {
    params: chapterId ? { chapterId } : {}
  })
}

// 4.6 班级归属：当前学生是否在该课的开课班级
export function getCourseMembership(courseId) {
  return request.get(`/api/v1/student/courses/${courseId}/membership`)
}
