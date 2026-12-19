/**
 * consoleNav.js 的单元自测（Node 直接跑，无需 vitest）。
 * 运行：node scripts/test-console-nav.mjs
 *
 * 覆盖：
 *   1. 各角色的合法分组白名单
 *   2. 非法分组必须被丢弃，不能塞进 URL
 *   3. 进入内页时 group 被带上；返回时原样带回
 *   4. 没有 group 时回落到工作台首页字符串（保持旧行为）
 */
import assert from 'node:assert/strict'

import {
  CONSOLE_HOME,
  backToConsole,
  consoleEntry,
  normalizeRole,
  studentCoursesBack,
  validGroup
} from '../frontend/src/utils/consoleNav.js'

let passed = 0
function t(name, fn) {
  try {
    fn()
    passed += 1
    console.log('  ✓', name)
  } catch (e) {
    console.log('  ✗', name)
    console.log('    ', e.message)
    process.exitCode = 1
  }
}

console.log('consoleNav 自测')

t('合法分组：学生 guide', () => {
  assert.equal(validGroup('student', 'guide'), 'guide')
  assert.equal(validGroup('student', 'my-courses'), 'my-courses')
})
t('合法分组：教师 hw', () => {
  assert.equal(validGroup('teacher', 'hw'), 'hw')
})
t('合法分组：管理员 avatar', () => {
  assert.equal(validGroup('admin', 'avatar'), 'avatar')
})
t('非法分组被丢弃（防注入）', () => {
  assert.equal(validGroup('student', '../admin'), null)
  assert.equal(validGroup('student', 'avatar'), null)
  assert.equal(validGroup('teacher', 'guide'), null)
})
t('空分组返回 null', () => {
  assert.equal(validGroup('student', ''), null)
  assert.equal(validGroup('student', undefined), null)
})

t('进入内页带上 group 与 from', () => {
  const r = consoleEntry({ role: 'student', group: 'guide', path: '/kb' })
  assert.deepEqual(r, { path: '/kb', query: { group: 'guide', from: 'console' } })
})
t('进入内页保留原有 query（如 tab）', () => {
  const r = consoleEntry({
    role: 'admin',
    group: 'data',
    path: '/admin/dashboard',
    existingQuery: { tab: 'error' }
  })
  assert.deepEqual(r.query, { tab: 'error', group: 'data', from: 'console' })
})
t('非法分组不写进 query', () => {
  const r = consoleEntry({ role: 'student', group: 'hack', path: '/kb' })
  assert.deepEqual(r.query, {})
})

t('返回工作台：带来源分组', () => {
  const r = backToConsole({ role: 'student', route: { query: { group: 'guide' } } })
  assert.deepEqual(r, { path: '/student', query: { group: 'guide' } })
})
t('返回工作台：无分组回首页字符串', () => {
  assert.equal(backToConsole({ role: 'student', route: { query: {} } }), '/student')
  assert.equal(backToConsole({ role: 'teacher', route: {} }), '/teacher')
})
t('返回工作台：非法分组不采信', () => {
  assert.equal(backToConsole({ role: 'student', route: { query: { group: 'avatar' } } }), '/student')
})
t('返回工作台：教师/管理员走各自首页', () => {
  assert.deepEqual(
    backToConsole({ role: 'admin', route: { query: { group: 'data' } } }),
    { path: '/admin', query: { group: 'data' } }
  )
  assert.deepEqual(
    backToConsole({ role: 'teacher', route: { query: { group: 'hw' } } }),
    { path: '/teacher', query: { group: 'hw' } }
  )
})

t('课程中心返回：学生保持 /student', () => {
  const r = studentCoursesBack('student', { group: 'guide' })
  assert.deepEqual(r, { path: '/student', query: { group: 'guide' } })
})
t('课程中心返回：教务仍回 /student（与原行为一致）', () => {
  const r = studentCoursesBack('admin', { group: 'guide' })
  assert.equal(r, '/student')
})

t('角色归一化', () => {
  assert.equal(normalizeRole('student'), 'student')
  assert.equal(normalizeRole('TEACHER'), 'teacher')
  assert.equal(normalizeRole(''), 'student')
  assert.equal(normalizeRole(null), 'student')
})
t('工作台首页常量', () => {
  assert.equal(CONSOLE_HOME.student, '/student')
  assert.equal(CONSOLE_HOME.teacher, '/teacher')
  assert.equal(CONSOLE_HOME.admin, '/admin')
})

console.log(`\n通过 ${passed} 项`)
