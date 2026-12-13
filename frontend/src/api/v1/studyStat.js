import request from '@/utils/request'

// 学生学情统计（API 文档第 10 章）
const base = '/api/v1/study-stats'

export const getTodayStat = params => request.get(`${base}/today`, { params })
export const getDailyStat = params => request.get(`${base}/daily`, { params })
export const getTotalStat = params => request.get(`${base}/total`, { params })
export const getMyCourses = () => request.get(`${base}/courses`)
