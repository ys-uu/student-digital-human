import request from '@/utils/request'

// 成长报告（API 文档第 11 章）
const base = '/api/v1/growth-reports'

export const listGrowthReports = params => request.get(base, { params })
export const getGrowthReport = id => request.get(`${base}/${id}`)
export const generateGrowthReport = form => request.post(`${base}/generate`, form)
export const getReportTask = taskNo => request.get(`${base}/tasks/${taskNo}`)
