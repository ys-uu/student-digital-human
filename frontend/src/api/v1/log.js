import request from '@/utils/request'

// 登录日志分页
export function pageLoginLog(params) {
  return request.get('/api/v1/logs/login', { params })
}

// 操作日志分页
export function pageOperationLog(params) {
  return request.get('/api/v1/logs/operation', { params })
}

// 运行日志：从全量日志尾部倒读，支持级别下限与关键字（含 traceId）过滤
export function listErrorLines(params) {
  return request.get('/api/v1/logs/errors', { params })
}

// 运行日志文件列表：当前主文件 + 按天滚动的历史分片
export function listLogFiles() {
  return request.get('/api/v1/logs/files')
}

// 按 traceId + 日期定位运行日志：历史记录点 TraceId 跳转时使用
export function locateTrace(params) {
  return request.get('/api/v1/logs/locate', { params })
}
