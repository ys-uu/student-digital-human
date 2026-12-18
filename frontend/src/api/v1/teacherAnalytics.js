import request from '@/utils/request'

// 教师端学情（API 文档第 14 章）
export const getTeacherDashboard = () => request.get('/api/v1/teacher/dashboard')
export const getClassAnalysis = classId => request.get(`/api/v1/teacher/classes/${classId}/analysis`)
export const getStudentProfile = userId => request.get(`/api/v1/teacher/students/${userId}/profile`)
