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
