import request from '@/utils/request'

/** 我的课程列表：已加入班级的开课课程 + 课程内学习数据 */
export const listMyCourses = () => request.get('/api/v1/student/my-courses')

/** 单门课程的学习数据 */
export const getMyCourseDetail = (courseId) => request.get(`/api/v1/student/my-courses/${courseId}`)
