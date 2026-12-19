import request from '@/utils/request'

// 知识点掌握度（API 文档 10.4，雷达图数据源）
export const listMastery = params => request.get('/api/v1/mastery', { params })
