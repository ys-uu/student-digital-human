import request from '@/utils/request'

// 管理端用户分页（支持关键字与状态过滤）
export function pageAdminUsers(params) {
  return request.get('/api/v1/admin/users', { params })
}

// 手动新增单个账号（创建后为待激活）
export function createUser(data) {
  return request.post('/api/v1/admin/users', data)
}

// Excel 批量导入
export function importUsers(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/api/v1/admin/users/import', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

// 下载导入模板（blob）
export function downloadTemplate() {
  return request.get('/api/v1/admin/users/import-template', { responseType: 'blob' })
}

// 启用 / 禁用
export function updateUserStatus(id, status) {
  return request.put(`/api/v1/admin/users/${id}/status`, { status })
}

// 重置密码（留空使用系统默认初始密码，账号回到待激活）
export function resetUserPassword(id, newPassword) {
  return request.put(`/api/v1/admin/users/${id}/reset-password`, { newPassword })
}
