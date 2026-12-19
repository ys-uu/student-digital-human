import request from '@/utils/request'

// 预习与复习（FR-05）页面聚合接口，均为只读

// 顶栏概览：今日学习 / 待完成作业 / 连续打卡 / 掌握度 / 今日预习复习数
export function getLearningOverview() {
  return request.get('/api/v1/student/learning/overview')
}

// 记忆曲线：6 个复习节点完成率 + 保持率 + 最需补强阶段
export function getMemoryCurve() {
  return request.get('/api/v1/student/learning/memory-curve')
}
