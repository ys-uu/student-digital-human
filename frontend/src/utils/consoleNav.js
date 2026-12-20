/**
 * 工作台分组（group）的往返工具。
 *
 * 背景：工作台 `/student`、`/teacher`、`/admin` 都用 URL 上的 `?group=` 记录当前分组，
 * 没有 group 时会回落到第一组。如果「进入」内页时丢掉 group，
 * 内页的「返回工作台」就会把用户送回默认分组，用户会以为"退多了"。
 *
 * 约定：
 *   1. 所有从工作台进入内页的跳转，都走 consoleEntry()——它会把当前 group 挂到 query 上；
 *   2. 所有"返回工作台"的链接，都走 backToConsole()——它会把 group 原样带回去；
 *   3. group 值只做白名单校验，避免被人为塞进任意字符串。
 */

/** 各角色工作台的合法分组，与 config/menus.js 的 key 保持一致 */
const GROUPS = {
  // 'my-courses' / 'plan' 不在侧栏分组里，但对应真实页面（我的课程、学习计划），
  // 内页返回工作台时要能带上，否则会退回默认分组。
  student: ['my-courses', 'companion', 'guide', 'homework', 'preview', 'class', 'exam', 'report', 'plan', 'chat'],
  teacher: ['my-courses', 'kb', 'hw', 'plan', 'class', 'chat'],
  admin: ['course', 'avatar', 'data', 'system']
}

/** 角色 → 工作台首页路径 */
export const CONSOLE_HOME = {
  student: '/student',
  teacher: '/teacher',
  admin: '/admin'
}

/**
 * 归一化角色名。
 * 后端 UserInfoVO 给的是 'student' / 'teacher' / 'admin'，
 * 但路由守卫与部分页面用的是 roleName，这里统一兜底。
 */
export function normalizeRole(role) {
  const r = String(role || '').toLowerCase()
  if (r === 'student' || r === 'teacher' || r === 'admin') return r
  // 教师与教务共用 /teacher 工作台（见 router: meta.roles ['teacher','admin']）
  return 'student'
}

/**
 * 校验分组是否属于该角色。
 * @returns {string|null} 合法则原样返回，否则 null
 */
export function validGroup(role, group) {
  if (!group) return null
  const g = String(group)
  const list = GROUPS[normalizeRole(role)] || []
  return list.includes(g) ? g : null
}

/**
 * 进入内页时构造路由：把当前工作台分组带过去。
 *
 * @param {object} opts
 * @param {string} opts.role 当前角色
 * @param {string} opts.group 当前分组 key
 * @param {string} opts.path 目标路径
 * @param {object} [opts.query] 额外 query
 * @param {object} [opts.existingQuery] 原 route.query（保留已有参数，如 tab）
 * @returns {{path: string, query: object}}
 */
export function consoleEntry({ role, group, path, query = {}, existingQuery = {} }) {
  const g = validGroup(role, group)
  return {
    path,
    query: { ...existingQuery, ...query, ...(g ? { group: g, from: 'console' } : {}) }
  }
}

/**
 * 返回工作台的目标：带上来源分组；没有合法分组时回工作台首页。
 *
 * @param {object} opts
 * @param {string} opts.role 当前角色
 * @param {string} opts.home 工作台首页（默认按角色推导）
 * @param {object|string} [opts.route] 当前 route 或其 query
 * @returns {string|{path: string, query: object}}
 */
export function backToConsole({ role, home, route }) {
  const base = home || CONSOLE_HOME[normalizeRole(role)] || CONSOLE_HOME.student
  const source = typeof route === 'string' ? {} : route?.query || route || {}
  const g = validGroup(role, source.group)
  return g ? { path: base, query: { group: g } } : base
}

/**
 * 解析学生课程中心「返回工作台」的目标（学生/教务共用，保持原行为）。
 * @param {string} role
 * @param {object} query route.query
 */
export function studentCoursesBack(role, query) {
  return backToConsole({
    role: role === 'admin' ? 'admin' : 'student',
    home: '/student',
    route: query
  })
}

export default {
  CONSOLE_HOME,
  normalizeRole,
  validGroup,
  consoleEntry,
  backToConsole,
  studentCoursesBack
}
