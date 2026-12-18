import request from '@/utils/request'

/**
 * 知识库与资料入库接口（接口文档 17.2～17.4、4.9、17.3）。
 * 后端返回的 ID 均为字符串，前端不要转 Number，避免大整数精度丢失。
 */

/** 17.2.1 创建知识库 */
export function createKb(data) {
  return request.post('/api/v1/kb', data)
}

/** 17.2.2 知识库列表（按权限过滤） */
export function listKb(params = {}) {
  return request.get('/api/v1/kb', { params })
}

/** 17.2.3 知识库详情 */
export function getKb(id) {
  return request.get(`/api/v1/kb/${id}`)
}

/** 17.2.4 更新知识库 */
export function updateKb(id, data) {
  return request.put(`/api/v1/kb/${id}`, data)
}

/** 17.2.5 删除知识库 */
export function deleteKb(id) {
  return request.delete(`/api/v1/kb/${id}`)
}

/** 17.4.1 挂载文档到知识库 */
export function mountDocument(kbId, data) {
  return request.post(`/api/v1/kb/${kbId}/documents`, data)
}

/** 17.4.3 文档列表 */
export function listDocuments(kbId, params = {}) {
  return request.get(`/api/v1/kb/${kbId}/documents`, { params })
}

/** 17.4.4 文档详情 */
export function getDocument(id) {
  return request.get(`/api/v1/kb/documents/${id}`)
}

/** 17.4.4 删除文档 */
export function deleteDocument(id) {
  return request.delete(`/api/v1/kb/documents/${id}`)
}

/** 17.4.2 触发 RAG 入库 */
export function triggerIngest(id) {
  return request.post(`/api/v1/kb/documents/${id}/ingest`)
}

/** 4.9 异步任务进度查询 */
export function getTask(taskId) {
  return request.get(`/api/v1/tasks/${taskId}`)
}

/** 17.3.1 申请预签名上传 URL（bizType=1 知识库文档） */
export function presignFile(data) {
  return request.post('/api/v1/files/presign', data)
}

/** 17.3.2 上传完成确认 */
export function confirmFile(id, fileHash) {
  return request.post(`/api/v1/files/${id}/confirm`, null, {
    params: fileHash ? { fileHash } : {}
  })
}

/** 17.3.3 申请预签名下载 URL */
export function getDownloadUrl(id) {
  return request.get(`/api/v1/files/${id}/download-url`)
}

/**
 * 直传 MinIO（预签名 PUT）：不能走项目 axios 实例，否则会带上后端 Authorization。
 * @param {string} uploadUrl 预签名地址
 * @param {File} file 文件对象
 * @param {string} contentType 文件 MIME 类型
 */
export async function putFileToMinio(uploadUrl, file, contentType) {
  const resp = await fetch(uploadUrl, {
    method: 'PUT',
    headers: { 'Content-Type': contentType || 'application/octet-stream' },
    body: file
  })
  if (!resp.ok) {
    throw new Error(`文件直传 MinIO 失败（HTTP ${resp.status}）`)
  }
}

/** 计算文件 SHA-256（用于上传确认回写；浏览器不支持时返回空串） */
export async function sha256OfFile(file) {
  if (!window.crypto?.subtle) return ''
  try {
    const buffer = await file.arrayBuffer()
    const digest = await window.crypto.subtle.digest('SHA-256', buffer)
    return Array.from(new Uint8Array(digest)).map(b => b.toString(16).padStart(2, '0')).join('')
  } catch (e) {
    return ''
  }
}

/** 把业务响应里的错误转换为可读异常 */
export function ensureOk(resp, fallback = '操作失败，请稍后重试') {
  if (!resp || resp.code !== 200) {
    throw new Error(resp?.msg || fallback)
  }
  return resp.data
}
