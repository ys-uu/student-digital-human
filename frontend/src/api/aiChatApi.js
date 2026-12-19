/**
 * 数字人与 AI 会话的非流式接口（接口文档第 5、6 章）
 *
 * 统一走 utils/request.js：自动带 token、401 静默刷新、X-Trace-Id 透传。
 * 流式对话单独在 aiChat.js，因为它需要 fetch + ReadableStream。
 */
import request from '@/utils/request'

// ---------- 第 5 章 数字人伴侣 ----------

/** 5.1 获取数字人配置 */
export function getAvatarConfig() {
  return request.get('/api/v1/digital-human/config')
}

/** 5.2 更新数字人配置（形象自定义） */
export function updateAvatarConfig(data) {
  return request.put('/api/v1/digital-human/config', data)
}

/** 5.3 数字人欢迎语（状态感知） */
export function getGreeting(sceneType) {
  return request.get('/api/v1/digital-human/greeting', { params: { sceneType } })
}

// ---------- 第 6 章 聊天与会话 ----------

/** 6.1 创建会话 */
export function createSession(data) {
  return request.post('/api/v1/chat/sessions', data)
}

/** 6.3 会话列表 */
export function listSessions(params) {
  return request.get('/api/v1/chat/sessions', { params })
}

/** 6.4 会话详情（消息历史） */
export function getSessionDetail(sessionId) {
  return request.get(`/api/v1/chat/sessions/${sessionId}`)
}

/** 6.5 消息反馈 */
export function submitFeedback(messageId, data) {
  return request.post(`/api/v1/chat/messages/${messageId}/feedback`, data)
}

/** 6.6 结束会话 */
export function closeSession(sessionId) {
  return request.post(`/api/v1/chat/sessions/${sessionId}/close`)
}

// ---------- 课程下拉（创建会话需要 courseId） ----------

/**
 * 学生已选课程：直接复用 courses.js 的既有接口，
 * 避免在这里另写一个路径可能对不上的 /api/v1/courses。
 */
/**
 * 查询课程挂载的课程知识库（6.7）。
 * 课程 id 与知识库 id 是两套编号（课程 2 → 知识库 3），不能直接互相代替。
 * 返回 { courseId, kbId }；kbId 为 null 表示该课程暂无知识库。
 */
/** 6.7 查询课程挂载的课程知识库（课程 id → 知识库 id，两套编号不能互相代替） */
export function getCourseKb(courseId) {
  return request.get('/api/v1/chat/course-kb', { params: { courseId } })
}

/** 6.9 删除历史会话（逻辑删除，服务端校验归属） */
export function deleteSession(sessionId) {
  return request.delete(`/api/v1/chat/sessions/${sessionId}`)
}

/**
 * 6.8 对话中切换课程知识库。
 *
 * 只传 courseId，知识库由后端反查——前端传 kbId 会被忽略。
 * courseId 传 null / undefined 表示取消挂载，回到通用问答。
 */
export function switchSessionCourseKb(sessionId, courseId) {
  return request.put(`/api/v1/chat/sessions/${sessionId}/course-kb`, {
    courseId: courseId ?? null
  })
}

export { listSelectedCourses as listCourses } from '@/api/v1/courses'

/**
 * 学生在读课程（按入班记录 class_member 取）。
 * AI 对话页的「课程」下拉用它：入班即可见，不依赖教师自建课 + 学生选课两个前置动作。
 * 返回 { total, list:[{ courseId, courseName, teacherName, classId, ... }] }。
 */
export { listCourses as listStudentCourses } from '@/api/v1/courseGuide'