const deadlineFormat = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  dateStyle: 'medium',
  timeStyle: 'short'
})

export const questionTypes = ['单选', '多选', '判断', '填空', '简答', '计算', '编程', '其他']
export const submissionLabels = ['未开始', '作答中', '已提交', '已迟交']
export const gradeLabels = ['待教师批改', '自动批改完成', '教师批改完成']

export function formatTime(value) {
  return value == null ? '—' : deadlineFormat.format(new Date(value))
}

export async function homeworkData(request) {
  try {
    const result = await request
    if (result.code !== 200) throw new Error(result.msg || '操作失败')
    return result.data
  } catch (error) {
    throw new Error(error.response?.data?.msg || error.message || '请求失败')
  }
}
