import request from '@/utils/request'

// 【admin】手动触发一次到期提醒扫描
export function scanRemindersNow() {
  return request.post('/api/v1/reminder/admin/scan-now')
}

// 【admin】造演示数据：给指定学生生成 N 秒后到期的复习提醒
export function createDemoReminder(params) {
  return request.post('/api/v1/reminder/admin/demo-create', null, { params })
}
