import request from '@/utils/request'

// 可维护知识点的课程（教务看全部，教师看自己任课课程与自建课）
export function listMaintainableCourses(keyword) {
  return request.get('/api/v1/admin/knowledge-points/courses', { params: { keyword } })
}

// 目标课程的章节列表（customCourse=true 表示教师自建课）
export function listCourseChapters(courseId, customCourse = false) {
  return request.get(`/api/v1/admin/knowledge-points/courses/${courseId}/chapters`, {
    params: { customCourse }
  })
}

// 新增章节（自建课等尚无章节的课程先建章节再导入知识点）
export function addCourseChapter(courseId, data, customCourse = false) {
  return request.post(`/api/v1/admin/knowledge-points/courses/${courseId}/chapters`, data, {
    params: { customCourse }
  })
}

// 知识点 Excel / Word 批量导入
export function importKnowledgePoints(courseId, file, customCourse = false) {
  const form = new FormData()
  form.append('file', file)
  return request.post(`/api/v1/admin/knowledge-points/courses/${courseId}/import`, form, {
    params: { customCourse }
  })
}

// 下载知识点导入模板：format 支持 xlsx（默认）与 docx
export function downloadKnowledgePointTemplate(format = 'xlsx') {
  return request.get('/api/v1/admin/knowledge-points/template', {
    params: { format },
    responseType: 'blob'
  })
}

// 课程下的知识点列表（支持按章节与关键词筛选）
export function listKnowledgePoints(courseId, params = {}, customCourse = false) {
  return request.get('/api/v1/admin/knowledge-points', {
    params: { courseId, customCourse, ...params }
  })
}

// 手动新增单个知识点（挂到指定章节）
export function addKnowledgePoint(courseId, data, customCourse = false) {
  return request.post(`/api/v1/admin/knowledge-points/courses/${courseId}/knowledge-points`, data, {
    params: { customCourse }
  })
}

// 调整知识点标签与重要度（只传需要修改的字段）
export function updateKnowledgePointTags(kpId, data) {
  return request.patch(`/api/v1/admin/knowledge-points/${kpId}/tags`, data)
}
