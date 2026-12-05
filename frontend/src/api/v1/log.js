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
