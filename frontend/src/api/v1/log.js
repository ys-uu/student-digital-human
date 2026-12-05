import request from '@/utils/request'

// 登录日志分页
export function pageLoginLog(params) {
  return request.get('/api/v1/logs/login', { params })
}

// 操作日志分页
export function pageOperationLog(params) {
  return request.get('/api/v1/logs/operation', { params })
}

// 异常日志：读取 error 文件最后 N 行
export function listErrorLines(params) {
  return request.get('/api/v1/logs/errors', { params })
}
