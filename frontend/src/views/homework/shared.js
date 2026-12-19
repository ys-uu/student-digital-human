const deadlineFormat = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  dateStyle: 'medium',
  timeStyle: 'short'
})

export const questionTypes = ['单选', '多选', '判断', '填空', '简答', '计算', '编程', '其他']
export const submissionLabels = ['未开始', '作答中', '已提交', '已迟交']
export const gradeLabels = ['待教师批改', '自动批改完成', '教师批改完成']
export const examPaperTypes = { 1: '历年真题', 2: '模拟卷', 3: '押题卷' }

export function questionChoices(options) {
  if (Array.isArray(options)) {
    return options.map((option, index) => {
      const fallback = String.fromCharCode(65 + index)
      if (typeof option === 'string') return { key: fallback, text: option }
      const key = option?.key ?? option?.label ?? fallback
      return { key, text: option?.text ?? option?.content ?? option?.value ?? '' }
    })
  }
  if (options && typeof options === 'object') {
    return Object.entries(options).sort(([first], [second]) => first.localeCompare(second))
      .map(([key, text]) => ({ key, text }))
  }
  return []
}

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
