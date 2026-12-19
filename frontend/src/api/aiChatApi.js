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

// 仅使用正式课程 ID，课程归属和知识库绑定由服务端统一校验。
export async function listCourses() {
  const res = await request.get('/api/v1/chat/available-courses')
  if (res.code !== 200 || !Array.isArray(res.data)) {
    throw new Error(res.msg || '课程列表加载失败')
  }
  return res.data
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

/**
 * 学生课程列表的兼容别名。
 * listCourses 已统一走 /chat/available-courses（按入班/任课授权，附 kbId 与 hasChunks），
 * 这里保留旧名字，避免其它页面的历史引用失效。
 */
export { listCourses as listStudentCourses }
