import assert from 'node:assert/strict'
import { setTimeout as wait } from 'node:timers/promises'

const api = new URL('/api/v1', process.env.HOMEWORK_SMOKE_URL ?? 'http://127.0.0.1:8080').href
const password = process.env.HOMEWORK_SMOKE_PASSWORD
assert.ok(password, 'Set HOMEWORK_SMOKE_PASSWORD for the isolated demo database accounts.')
const run = Date.now()
const privateText = `AUDIT_PRIVATE_CONTENT_${run}`
const writes = []

async function request(path, { token, method = 'GET', json } = {}) {
  const headers = { Accept: 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  if (json !== undefined) headers['Content-Type'] = 'application/json'
  const res = await fetch(api + path, {
    method, headers, body: json === undefined ? undefined : JSON.stringify(json)
  })
  return { payload: await res.json(), trace: res.headers.get('x-trace-id'), status: res.status }
}

async function good(path, options) {
  const { payload } = await request(path, options)
  assert.equal(payload.code, 200, `${options?.method ?? 'GET'} ${path}: ${payload.code} ${payload.msg}`)
  return payload.data
}

async function audit(title, method, path, token, json, { hidesParams = false, status = 1 } = {}) {
  const { payload, trace } = await request(path, { token, method, json })
  assert.match(trace ?? '', /^[a-f0-9]{16}$/i, `${title}: trace ID missing`)
  assert.notEqual(payload.code, 9999, `${title}: ${payload.msg}`)
  assert.equal(payload.code === 200 ? 1 : 0, status, `${title}: ${payload.code} ${payload.msg}`)
  writes.push({ title, trace, hidesParams, status })
  return payload.data
}

async function login(username) {
  const session = await good('/auth/login', { method: 'POST', json: {
    username, password, loginType: 1, deviceId: 'member-c-smoke-' + run
  } })
  return session.accessToken
}

const teacher = await login('T20001')
const student = await login('S2024001')
const outsider = await login('S2024005')
const admin = await login('DEMO_ADMIN')

const demoName = '数据结构模拟卷（成员 C 验收）'
const listed = await good('/exam-papers?paper_type=2&year=2025&page_size=100', { token: student })
const summary = listed.list.find(item => item.paper_name === demoName)
assert.ok(summary, 'Load docs/sql/demo/exam-papers.sql into the demo database.')
const courseId = summary.course_id
const filter = '/exam-papers?course_id=' + courseId
const filtered = await good(filter + '&paper_type=2&year=2025&page_size=1', { token: student })
assert.equal(filtered.total, 1)
assert.equal(filtered.list[0].id, summary.id)
assert.equal((await good(filter + '&paper_type=1', { token: student })).total, 0)
assert.equal((await good(filter + '&year=2024', { token: student })).total, 0)
assert.equal((await good(filter + '&page=2&page_size=1', { token: student })).list.length, 0)
assert.equal((await good(filter, { token: outsider })).total, 0)
assert.equal((await request('/exam-papers')).status, 401)
assert.equal((await request('/exam-papers', { token: teacher })).status, 403)
const paperPath = '/exam-papers/' + summary.id
assert.equal((await request(paperPath, { token: outsider })).payload.code, 1005)
const demoPaper = await good(paperPath, { token: student })
assert.deepEqual(demoPaper.questions.map(question => question.sort_order), [1, 2])
assert.deepEqual(demoPaper.questions.map(question => question.answer), ['C', 'A'])
assert.ok(demoPaper.questions.every(question => question.analysis && question.kp_name))
console.log('PASS: Exam filters, page boundaries, access scope, original order and explanations.')

const kpId = demoPaper.questions[0].exam_kp[0]
assert.ok(kpId)
const bankPath = `/teacher/questions?course_id=${courseId}&page_size=100`
const objectiveName = `审计验收单选 ${run}`
const subjectiveName = `审计验收简答 ${run}`
const disposableName = `审计验收待删除 ${run}`
const choice = { question_type: 1, difficulty: 3, kp_id: kpId, options: { A: '选项甲', B: '选项乙' }, answer: 'A', analysis: privateText }
await audit('新增题目', 'POST', bankPath, teacher, { ...choice, content: objectiveName }, { hidesParams: true })
const imported = await audit('批量导入题目', 'POST', '/teacher/questions/batch-import', teacher, {
  course_id: courseId,
  questions: [
    { question_type: 5, difficulty: 2, content: subjectiveName, answer: privateText, analysis: privateText },
    { ...choice, content: disposableName },
    { ...choice, content: '同类练习 ' + run },
    { ...choice, content: '校验拒绝项', answer: 'Z' }
  ]
}, { hidesParams: true })
assert.equal(imported.success_count, 3)
assert.equal(imported.fail_count, 1)

const bank = (await good(bankPath, { token: teacher })).list
const question = name => {
  const row = bank.find(item => item.content === name)
  assert.ok(row, 'A seeded question is missing.')
  return row.question_id
}
const objective = question(objectiveName)
const subjective = question(subjectiveName)
const disposable = question(disposableName)
await audit('编辑题目', 'PUT', `/teacher/questions/${objective}`, teacher,
  { ...choice, content: objectiveName + ' 已编辑' }, { hidesParams: true })
await audit('删除题目', 'DELETE', `/teacher/questions/${disposable}`, teacher)

const homeworkForm = {
  course_id: courseId, title: `成员 C 审计验收 ${run}`, homework_type: 1,
  deadline: new Date(Date.now() + 3_600_000).toISOString(), allow_late: 0,
  questions: [{ question_id: objective, score: 4, sort_order: 1 }, { question_id: subjective, score: 8, sort_order: 2 }]
}
const disposableHomework = await audit('发布作业', 'POST', '/homeworks', teacher,
  { ...homeworkForm, title: `成员 C 审计归档 ${run}` })
await audit('删除作业', 'DELETE', `/teacher/homeworks/${disposableHomework.id}`, teacher)
const homework = await audit('发布作业', 'POST', '/homeworks', teacher, homeworkForm)
const editedHomework = await audit('编辑作业', 'PUT', `/teacher/homeworks/${homework.id}`, teacher,
  { ...homeworkForm, title: homeworkForm.title + ' 已编辑' })
assert.equal(editedHomework.title, homeworkForm.title + ' 已编辑')

const startPath = `/homeworks/${homework.id}/start`
const started = await audit('开始作答', 'POST', startPath, student)
assert.equal((await audit('开始作答', 'POST', startPath, student)).submission_id, started.submission_id)
const submissionId = started.submission_id
const answerPath = `/homeworks/submissions/${submissionId}/answers`
await audit('记录作答', 'POST', answerPath, student,
  { question_id: objective, user_answer: privateText, is_final: 0 }, { hidesParams: true })
const restoredHomework = await good(`/homeworks/${homework.id}`, { token: student })
const restoredAnswer = restoredHomework.questions.find(item => item.question_id === objective)
assert.equal(restoredAnswer.user_answer, privateText)
// HomeworkViews.Item omits null fields. A draft must not reveal grading or solutions.
assert.equal(restoredHomework.questions.length, 2)
for (const item of restoredHomework.questions) {
  for (const field of ['is_correct', 'awarded_score', 'answer', 'analysis']) {
    assert.equal(item[field] ?? null, null, 'Unexpected draft field: ' + field)
  }
}

const submitPath = `/homeworks/submissions/${submissionId}/submit`
const submitForm = { answers: [
  { question_id: objective, user_answer: 'B' },
  { question_id: subjective, user_answer: privateText }
] }
const pending = await audit('提交作业', 'POST', submitPath, student, submitForm, { hidesParams: true })
assert.equal(pending.grade_status, 0)
assert.equal(pending.total_score, null)
const statsPath = `/teacher/homeworks/${homework.id}/stats`
const beforeGrade = await good(statsPath, { token: teacher })
assert.equal(beforeGrade.distribution.reduce((sum, band) => sum + band.count, 0), 0)
assert.equal(beforeGrade.avg_score, null)
const submittedHomework = await good(`/homeworks/${homework.id}`, { token: student })
const judged = submittedHomework.questions.find(item => item.question_id === objective)
assert.equal(judged.user_answer, 'B')
assert.equal(judged.is_correct, 0)
assert.equal(judged.awarded_score, 0)
assert.equal((await audit('提交作业', 'POST', submitPath, student, submitForm, { hidesParams: true })).submission_id, submissionId)
const graded = await audit('批改作业', 'PATCH', `/homeworks/submissions/${submissionId}/grade`, teacher,
  { subjective_score: 7, total_score: 7, teacher_comment: privateText }, { hidesParams: true })
assert.equal(graded.submission.total_score, 7)
const studentScore = await good(`/homeworks/${homework.id}/submission`, { token: student })
assert.equal(studentScore.total_score, 7)
const stats = await good(`/teacher/homeworks/${homework.id}/stats`, { token: teacher })
assert.equal(stats.submitted, 1)
assert.equal(stats.avg_score, 7)
assert.deepEqual(stats.distribution.map(band => band.count), [1, 0, 0, 0, 0])
assert.deepEqual(stats.question_rates.map(q => [q.question_id, q.correct, q.judged, q.correct_rate]),
  [[objective, 0, 1, 0], [subjective, 0, 0, null]])
assert.equal((await request(statsPath, { token: student })).status, 403)

const wrong = (await good('/wrong-book?page_size=100', { token: student })).list.find(item => item.question_id === objective)
assert.ok(wrong)
await audit('更新错题复习状态', 'PATCH', `/wrong-book/${wrong.id}/mastery`, student, { status: 1 })
const reviewing = await good('/wrong-book?mastery_status=1&page_size=100', { token: student })
assert.ok(reviewing.list.some(item => item.id === wrong.id && item.mastery_status === 1))
await audit('更新错题复习状态', 'PATCH', `/wrong-book/${wrong.id}/mastery`, student, { status: 2 })
const mastered = await good('/wrong-book?mastery_status=2&page_size=100', { token: student })
assert.ok(mastered.list.some(item => item.id === wrong.id && item.mastery_status === 2))
await audit('删除题目', 'DELETE', `/teacher/questions/${objective}`, teacher, undefined, { status: 0 })

const topics = await good('/wrong-book/topics', { token: student })
assert.ok(topics.some(topic => String(topic.id) === String(kpId)))
const topicPath = '/wrong-book?kp_id=' + kpId
const byTopic = await good(topicPath, { token: student })
assert.ok(byTopic.list.some(row => row.id === wrong.id))
assert.ok(byTopic.list.every(row => String(row.kp_id) === String(kpId)))
assert.equal((await good('/wrong-book/stats?kp_id=' + kpId, { token: student })).total, byTopic.total)
assert.equal((await good('/wrong-book?kp_id=99999999', { token: student })).total, 0)
const base = '/questions/' + objective
const practice = (id, answer, token = student) => ({
  token, method: 'POST', json: { question_id: id, user_answer: answer }
})
const retry = await good(base + '/retry', { token: student })
assert.equal(retry[0].question_id, objective)
assert.ok(!('answer' in retry[0]) && !('analysis' in retry[0]))
const similar = await good(base + '/similar?limit=5', { token: student })
const target = question('同类练习 ' + run)
assert.ok(similar.list.some(q => q.question_id === target))
assert.ok(similar.list.every(q => q.question_id !== objective && !('answer' in q) && !('analysis' in q)))
assert.notEqual((await request(base + '/similar', { token: outsider })).payload.code, 200)
assert.notEqual((await request(base + '/practice', practice(target, 'A', outsider))).payload.code, 200)
assert.notEqual((await request(base + '/practice', practice(subjective, 'A'))).payload.code, 200)
assert.notEqual((await request(base + '/practice', practice(objective, ' '))).payload.code, 200)
// A newly assigned question must stop being available even if it was already recommended.
const reserved = await good('/homeworks', { token: teacher, method: 'POST', json: {
  ...homeworkForm, title: '待交作业保护 ' + run,
  questions: [{ question_id: target, score: 5, sort_order: 1 }]
} })
try {
  const protectedList = await good(base + '/similar', { token: student })
  assert.ok(protectedList.list.every(q => q.question_id !== target))
  assert.equal((await request(base + '/practice', practice(target, 'A'))).payload.code, 1005)
} finally {
  await good('/teacher/homeworks/' + reserved.id, { token: teacher, method: 'DELETE' })
}
const answerPractice = (id, answer) => audit('提交错题练习', 'POST', base + '/practice', student,
  practice(id, answer).json, { hidesParams: true })
const incorrect = await answerPractice(objective, 'B')
assert.equal(incorrect.correct, false)
assert.equal(incorrect.answer, 'A')
const refreshed = (await good(topicPath + '&mastery_status=0', { token: student })).list.find(row => row.id === wrong.id)
assert.equal(refreshed.wrong_count, wrong.wrong_count + 1)
assert.equal((await answerPractice(objective, 'A')).correct, true)
assert.ok((await good(topicPath + '&mastery_status=2', { token: student })).list.some(row => row.id === wrong.id))
assert.equal((await answerPractice(target, 'B')).correct, false)
assert.ok((await good(topicPath + '&mastery_status=0', { token: student })).list.some(row => row.question_id === target))
assert.deepEqual(await good(statsPath, { token: teacher }), stats)
console.log('PASS: topic filters, retry, similar practice, scope, mastery and independent grade statistics.')
const second = await login('S2024002')
const otherId = (await good(startPath, { token: second, method: 'POST' })).submission_id
await good(`/homeworks/submissions/${otherId}/submit`, {
  token: second, method: 'POST', json: { answers: [
    { question_id: objective, user_answer: 'A' }, { question_id: subjective, user_answer: '第二份简答' }
  ] }
})
const mixed = await good(statsPath, { token: teacher })
assert.equal(mixed.submitted, 2)
assert.equal(mixed.avg_score, 7)
assert.deepEqual(mixed.distribution, stats.distribution)
assert.equal(mixed.question_rates[0].correct_rate, 50)
assert.equal(mixed.question_rates[0].judged, 2)
for (const points of [5, 8]) {
  await good(`/homeworks/submissions/${otherId}/grade`, {
    token: teacher, method: 'PATCH', json: { subjective_score: points, total_score: points + 4 }
  })
  const updated = await good(statsPath, { token: teacher })
  assert.deepEqual(updated.distribution.map(b => b.count),
    points === 5 ? [1, 0, 1, 0, 0] : [1, 0, 0, 0, 1])
  assert.equal(updated.avg_score, (11 + points) / 2)
  assert.deepEqual(updated.question_rates, mixed.question_rates)
}
console.log('PASS: mixed grading, two students, grade updates, 50% correct and full marks.')
for (const row of writes) {
  let operation
  for (let attempt = 0; attempt < 10; attempt++) {
    const { list } = await good('/logs/operation?traceId=' + row.trace, { token: admin })
    operation = list.find(item => item.title === row.title)
    if (operation) break
    await wait(250)
  }
  assert.ok(operation, row.title + ': missing operation log for ' + row.trace)
  assert.equal(operation.traceId, row.trace)
  assert.equal(operation.status, row.status)
  if (row.hidesParams) assert.ok(!operation.requestParam)
  assert.ok(!JSON.stringify(operation).includes(privateText))

  const runtime = await good('/logs/locate?traceId=' + row.trace, { token: admin })
  assert.equal(runtime.state, 'FOUND', row.title + ': ' + runtime.state)
  const expected = row.status === 1
    ? /(?:INFO|WARN).*(?:TeacherHomeworkService|StudentHomeworkWorkService|HomeworkQuestionService|HomeworkWrongService).*(?:teacherId|studentId)=/
    : /WARN.*业务异常/
  assert.ok(runtime.lines.some(line => expected.test(line)), row.title + ': missing runtime entry')
  assert.ok(runtime.lines.every(line => !line.includes(privateText)))
}
assert.equal(new Set(writes.map(item => item.title)).size, 13)
console.log('PASS: Draft, hand-in, grading, score, wrong book and review status.')
console.log('PASS: ' + writes.length + ' requests across 13 audited write actions, with trace correlation and sensitive payload checks.')
