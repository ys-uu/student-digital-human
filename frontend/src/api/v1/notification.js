import request from '@/utils/request'

// 当前用户通知列表（倒序）
export function listNotifications() {
  return request.get('/api/v1/notification/mine')
}

// 当前用户未读通知数（红点轮询用）
export function getUnreadCount() {
  return request.get('/api/v1/notification/unread-count')
}

// 标记某条通知已读
export function markNotificationRead(id) {
  return request.put(`/api/v1/notification/read/${id}`)
}

// 删除自己的一条通知
export function deleteMyNotification(id) {
  return request.delete(`/api/v1/notification/${id}`)
}

// 【admin】查看指定学生的通知列表与未读数（演示控制台用）
export function listUserNotifications(userId) {
  return request.get('/api/v1/notification/admin/list', { params: { userId } })
}

// 【admin】删除指定学生的一条通知
export function deleteUserNotification(id, userId) {
  return request.delete(`/api/v1/notification/admin/${id}`, { params: { userId } })
}

// 【admin】清空指定学生的全部通知
export function clearUserNotifications(userId) {
  return request.delete('/api/v1/notification/admin/clear', { params: { userId } })
}
