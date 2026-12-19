import request from '@/utils/request'

async function enrollmentRequest(config) {
  const result = await request(config)
  if (result.code !== 200) throw new Error(result.msg || '请求失败')
  return result.data
}

export const listColleges = () => enrollmentRequest({ url: '/api/v1/enrollment/colleges' })
export const listCatalogTeachers = () => enrollmentRequest({ url: '/api/v1/admin/catalog-teachers' })
export const setCatalogTeachers = (id, teacherIds) => enrollmentRequest({
  url: '/api/v1/admin/course-catalog/' + id + '/teachers', method: 'put', data: { teacherIds }
})
export const listTeachingCourses = () => enrollmentRequest({ url: '/api/v1/teacher/teaching-courses' })
export const listCourseTemplates = () => enrollmentRequest({ url: '/api/v1/teacher/course-templates' })
export const listAdminClasses = () => enrollmentRequest({ url: '/api/v1/admin/classes' })
export const listCourseCatalog = () => enrollmentRequest({ url: '/api/v1/admin/course-catalog' })
export const listAdminCourses = () => enrollmentRequest({ url: '/api/v1/admin/courses' })
export const createClass = (data) => enrollmentRequest({ url: '/api/v1/admin/classes', method: 'post', data })
export const createCourseCatalog = (data) => enrollmentRequest({ url: '/api/v1/admin/course-catalog', method: 'post', data })
export const createCourseOffering = (data) => enrollmentRequest({ url: '/api/v1/admin/courses', method: 'post', data })
export const deleteClass = (id) => enrollmentRequest({ url: `/api/v1/admin/classes/${id}`, method: 'delete' })
export const deleteCourse = (id) => enrollmentRequest({ url: `/api/v1/admin/courses/${id}`, method: 'delete' })
export const assignCourse = (id, data) => enrollmentRequest({
  url: `/api/v1/admin/courses/${id}/assignment`, method: 'put', data
})
export const findAccounts = (teachers, keyword) => enrollmentRequest({
  url: '/api/v1/admin/enrollment/accounts', params: { teachers, keyword }
})
export const listClassStudents = (id) => enrollmentRequest({ url: `/api/v1/admin/classes/${id}/students` })
export const assignStudents = (id, studentIds) => enrollmentRequest({
  url: `/api/v1/admin/classes/${id}/students`, method: 'post', data: { studentIds }
})
export const listStudentClasses = (params) => enrollmentRequest({ url: '/api/v1/student/classes', params })
export const requestJoin = (id) => enrollmentRequest({
  url: `/api/v1/student/classes/${id}/join-requests`, method: 'post'
})
export const joinClassByCode = (classCode) => enrollmentRequest({
  url: '/api/v1/student/classes/join-by-code', method: 'post', data: { classCode }
})
export const listTeacherClasses = () => enrollmentRequest({ url: '/api/v1/teacher/classes' })
export const listTeacherClassStudents = (id) => enrollmentRequest({ url: `/api/v1/teacher/classes/${id}/students` })
export const getPendingSummary = () => enrollmentRequest({ url: '/api/v1/teacher/class-join-requests/summary' })
export const listPendingApplications = (params) => enrollmentRequest({ url: '/api/v1/teacher/class-join-requests', params })
export const reviewApplication = (id, decision) => enrollmentRequest({
  url: `/api/v1/teacher/class-join-requests/${id}`, method: 'put', data: { decision }
})

export function enrollmentError(error) {
  return error.response?.data?.msg || (error.response ? '请求失败' : error.message)
}
