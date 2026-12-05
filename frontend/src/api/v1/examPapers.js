import request from '@/utils/request'

const papers = '/api/v1/exam-papers'

export const listExamPapers = params => request.get(papers, { params })
export const listExamCourses = () => request.get(`${papers}/courses`)
export const getExamPaper = id => request.get(`${papers}/${id}`)
