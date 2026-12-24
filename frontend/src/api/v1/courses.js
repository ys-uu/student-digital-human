import request from '@/utils/request'

async function courseRequest(config) {
  const result = await request(config)
  if (result.code !== 200) throw new Error(result.msg || '请求失败')
  return result.data
}

const studentCoursesUrl = '/api/v1/student/custom-courses'
const teacherCoursesUrl = '/api/v1/teacher/custom-courses'
export const courseSubjects = ['理工', '文史', '经管', '艺术', '教育', '其他']

export const getCourseRecommendations = (subjectType) =>
  courseRequest({ url: studentCoursesUrl + '/recommendations', params: { subjectType } })

export const searchPublishedCourses = (keyword, subjectType, page = 0, size = 10) =>
  courseRequest({ url: studentCoursesUrl + '/search', params: { keyword, subjectType, page, size } })

export const searchPublishedCoursesCursor = (keyword, subjectType, cursor, size = 4) =>
  courseRequest({ url: studentCoursesUrl + '/search/cursor', params: { keyword, subjectType, cursor, size } })

export const closePublishedCourseSearchCursor = (cursor) =>
  courseRequest({ url: studentCoursesUrl + '/search/cursor', method: 'delete', params: { cursor } })

export const searchKeywordRankDemo = (keyword, page = 1, size = 10) =>
  courseRequest({ url: '/api/v1/demo/keyword-rank-search', params: { keyword, page, size } })

export const suggestPublishedCourses = (keyword, subjectType) =>
  courseRequest({ url: studentCoursesUrl + '/suggestions', params: { keyword, subjectType } })

export const discoverCustomCourses = (keyword) =>
  courseRequest({ url: studentCoursesUrl + '/discover', params: { keyword } })

export const getPublishedCourse = (id) => courseRequest({ url: studentCoursesUrl + '/' + id })

export const listSelectedCourses = () => courseRequest({ url: studentCoursesUrl + '/selected' })

export const setCourseReaction = (id, type, active, sessionId) =>
  courseRequest({ url: studentCoursesUrl + '/' + id + '/reactions/' + type, method: 'put', data: { active, sessionId } })

export const listCustomCourses = () => courseRequest({ url: teacherCoursesUrl, params: { all: true } })

export const createCustomCourse = (data) => courseRequest({ url: '/api/v1/courses', method: 'post', data })

export const updateCustomCourse = (id, data) =>
  courseRequest({ url: teacherCoursesUrl + '/' + id, method: 'put', data })

export const setCoursePublication = (id, published) =>
  courseRequest({ url: teacherCoursesUrl + '/' + id + '/publication', method: 'put', data: { published } })

export const listCustomCourseClasses = (courseId) =>
  courseRequest({ url: teacherCoursesUrl + '/' + courseId + '/classes' })

export const createCustomCourseClass = (courseId, data) =>
  courseRequest({ url: teacherCoursesUrl + '/' + courseId + '/classes', method: 'post', data })
