import request from '@/utils/request'

export function listStudentHomework(params) {
  return request.get('/api/v1/homeworks', { params })
}

const homework = '/api/v1/homeworks'
const teacher = '/api/v1/teacher/homeworks'
const questions = '/api/v1/teacher/questions'
const wrongBook = '/api/v1/wrong-book'

export const getStudentHomework = id => request.get(`${homework}/${id}`)
export const startHomework = id => request.post(`${homework}/${id}/start`)
export const saveHomeworkAnswer = (id, form) => request.post(`${homework}/submissions/${id}/answers`, form)
export const submitHomework = (id, form) => request.post(`${homework}/submissions/${id}/submit`, form)
export const getTeacherCourses = () => request.get(`${teacher}/courses`)
export const listTeacherHomework = params => request.get(teacher, { params })
export const getTeacherHomework = id => request.get(`${teacher}/${id}`)
export const publishHomework = form => request.post(homework, form)
export const updateHomework = (id, form) => request.put(`${teacher}/${id}`, form)
export const archiveHomework = id => request.delete(`${teacher}/${id}`)
export const getHomeworkStats = id => request.get(`${teacher}/${id}/stats`)
export const listHomeworkSubmissions = (id, params) => request.get(`${teacher}/${id}/submissions`, { params })
export const getHomeworkReview = id => request.get(`${teacher}/submissions/${id}`)
export const gradeHomework = (id, form) => request.patch(`${homework}/submissions/${id}/grade`, form)
export const listBankQuestions = params => request.get(questions, { params })
export const listQuestionBankCourses = () => request.get(`${questions}/courses`)
export const createBankQuestion = (courseId, form, customCourse = false) => request.post(questions, form, {
  params: { course_id: courseId, custom_course: customCourse }
})
export const editBankQuestion = (id, form) => request.put(`${questions}/${id}`, form)
export const removeBankQuestion = id => request.delete(`${questions}/${id}`)
export const importBankQuestions = form => request.post(`${questions}/batch-import`, form)
export const listSharedQuestionCategories = () => request.get(`${questions}/shared/categories`)
export const listSharedQuestions = params => request.get(`${questions}/shared`, { params })
export const copySharedQuestions = form => request.post(`${questions}/shared/copy`, form)
export const getWrongBook = params => request.get(wrongBook, { params })
export const getWrongStats = params => request.get(`${wrongBook}/stats`, { params })
export const getWrongTopics = () => request.get(`${wrongBook}/topics`)
export const retryQuestion = id => request.get(`/api/v1/questions/${id}/retry`)
export const similarQuestions = id => request.get(`/api/v1/questions/${id}/similar`)
export const submitPractice = (id, form) => request.post(`/api/v1/questions/${id}/practice`, form)
export const setWrongMastery = (id, status) => request.patch(`${wrongBook}/${id}/mastery`, { status })
