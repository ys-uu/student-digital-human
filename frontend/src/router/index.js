import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/views/login.vue') },
    { path: '/activate', name: 'activate', component: () => import('@/views/activate.vue') },
    { path: '/register', redirect: '/activate' },
    {
      path: '/admin',
      name: 'admin',
      component: () => import('@/views/admin/index.vue'),
      // 路由 meta：roles 限定可访问角色；permissions 同理可写权限码数组，命中其一即可
      meta: { roles: ['teacher', 'admin'] }
    },
    {
      path: '/admin/role',
      name: 'admin-role',
      component: () => import('@/views/admin/role/index.vue'),
      // 角色授权管理：仅教务可访问
      meta: { roles: ['admin'], permissions: ['system:role:list'] }
    },
    {
      path: '/admin/user',
      name: 'admin-user',
      component: () => import('@/views/admin/user/index.vue'),
      // 用户角色分配：仅教务可访问
      meta: { roles: ['admin'], permissions: ['system:user:list'] }
    },
    {
      path: '/admin/log',
      name: 'admin-log',
      component: () => import('@/views/admin/log/index.vue'),
      // 日志管理：登录/操作/运行日志统一查询，仅教务可访问
      meta: { roles: ['admin'], permissions: ['system:log:list'] }
    },
    {
      path: '/admin/dashboard',
      name: 'admin-dashboard',
      component: () => import('@/views/admin/dashboard/index.vue'),
      // 数据大屏：仅教务可访问
      meta: { roles: ['admin'] }
    },
    {
      path: '/admin/enrollment',
      name: 'admin-enrollment',
      component: () => import('@/views/admin/TeachingSetup.vue'),
      meta: { roles: ['admin'] }
    },
    {
      path: '/teacher',
      name: 'teacher',
      // 与教师登录后的工作台一致，重定向时保留来源分组。
      redirect: '/admin'
    },
    {
      path: '/teacher/quick-homework',
      component: () => import('@/views/teacher/index.vue'),
      meta: { roles: ['teacher', 'admin'] }
    },
    {
      path: '/teacher/study-plan',
      name: 'teacher-study-plan',
      component: () => import('@/views/teacher/study-plan/index.vue'),
      // 学习任务发布：教师发布给指定学生，教务也可访问
      meta: { roles: ['teacher', 'admin'] }
    },
    {
      path: '/teacher/knowledge-points',
      name: 'teacher-knowledge-points',
      component: () => import('@/views/teacher/knowledge/KnowledgePoints.vue'),
      // 知识点批量导入（14.5）：教师维护自己任课课程，教务可维护全部
      meta: { roles: ['teacher', 'admin'] }
    },
    {
      path: '/student',
      name: 'student',
      component: () => import('@/views/student/index.vue'),
      meta: { roles: ['student'] }
    },
    {
      path: '/demo/keyword-rank-search',
      name: 'keyword-rank-search-demo',
      component: () => import('@/views/demo/KeywordRankSearchDemo.vue'),
      meta: { roles: ['student', 'teacher', 'admin'] }
    },
    {
      path: '/student/join-class',
      name: 'student-join-class',
      component: () => import('@/views/student/Classes.vue'),
      meta: { roles: ['student'] }
    },
    {
      path: '/courses',
      name: 'student-enrollment',
      component: () => import('@/views/student/Classes.vue'),
      meta: { roles: ['student', 'admin'] },
      beforeEnter: () => useUserStore().hasRole('admin')
        ? { name: 'admin-enrollment', query: { tab: 'courses' } }
        : true
    },
    {
      path: '/teacher/custom-courses',
      name: 'teacher-custom-courses',
      component: () => import('@/views/teacher/CustomCourses.vue'),
      meta: { roles: ['teacher'] }
    },
    {
      path: '/teacher/custom-courses/:courseId',
      name: 'teacher-custom-course-detail',
      component: () => import('@/views/teacher/CustomCourseDetail.vue'),
      // 自建课详情：班级管理、知识点联动、按班级发布学习任务
      meta: { roles: ['teacher'] }
    },
    {
      path: '/teacher/join-requests',
      name: 'teacher-enrollment',
      component: () => import('@/views/teacher/ClassJoinRequests.vue'),
      meta: { roles: ['teacher'] }
    },
    {
      path: '/student/notifications',
      name: 'student-notifications',
      component: () => import('@/views/student/notifications/index.vue'),
      // 完成提醒 / 通知中心：学生查看自己的到期提醒
      meta: { roles: ['student'] }
    },
    {
      path: '/student/report',
      name: 'student-report',
      component: () => import('@/views/student/report/index.vue'),
      // 学情统计与成长报告（FR-08，成员D）：今日指标 / 趋势 / 掌握度雷达 / 周报
      meta: { roles: ['student'] }
    },
    {
      path: '/teacher/analytics',
      name: 'teacher-analytics',
      component: () => import('@/views/teacher/analytics/index.vue'),
      // 班级学情（FR-10，成员D）：教师工作台 / 班级分析 / 学生画像
      meta: { roles: ['teacher'] }
    },
    {
      path: '/chat',
      name: 'chat',
      component: () => import('@/views/chat/index.vue'),
      // 私信：学生与教师可用；管理员不参与私信（接口层返回 1017），故不开放
      meta: { roles: ['student', 'teacher'] }
    },
    {
      // 数字人 AI 答疑：与 /chat（师生私信）是两条独立链路，
      // 流式对话走 Python 服务 /api/v1/ai/chat/sessions/{id}/stream（接口文档 17.5.1）
      path: '/ai-chat',
      name: 'ai-chat',
      component: () => import('@/views/ai-chat/index.vue'),
      meta: { roles: ['student', 'teacher'] }
    },
    {
      // 快捷提问：常用问题一键发起，点选后自动建会话并跳转对话页作答
      path: '/quick-ask',
      name: 'quick-ask',
      component: () => import('@/views/quick-ask/index.vue'),
      meta: { roles: ['student', 'teacher'] }
    },
    {
      path: '/homework',
      name: 'student-homework',
      component: () => import('@/views/homework/index.vue'),
      meta: { roles: ['student'], permissions: ['homework:list'] }
    },
    {
      path: '/homework/:homeworkId',
      name: 'student-homework-detail',
      component: () => import('@/views/homework/StudentHomeworkDetail.vue'),
      meta: { roles: ['student'], permissions: ['homework:view'] }
    },
    {
      path: '/wrongbook',
      name: 'student-wrong-book',
      component: () => import('@/views/homework/WrongBook.vue'),
      meta: { roles: ['student'], permissions: ['homework:view'] }
    },
    {
      path: '/exam',
      name: 'student-exam-papers',
      component: () => import('@/views/homework/ExamPapers.vue'),
      meta: { roles: ['student'], permissions: ['exam:list'] }
    },
    {
      path: '/exam/:paperId',
      name: 'student-exam-paper',
      component: () => import('@/views/homework/ExamPaperDetail.vue'),
      meta: { roles: ['student'], permissions: ['exam:view'] }
    },
    {
      path: '/teacher/homework',
      name: 'teacher-homework',
      component: () => import('@/views/teacher/homework/index.vue'),
      meta: { roles: ['teacher'], permissions: ['homework:list'] }
    },
    {
      path: '/teacher/homework/:homeworkId/submissions',
      name: 'teacher-homework-submissions',
      component: () => import('@/views/teacher/homework/Submissions.vue'),
      meta: { roles: ['teacher'], permissions: ['homework:view'] }
    },
    {
      path: '/teacher/questions',
      name: 'teacher-question-bank',
      component: () => import('@/views/teacher/homework/QuestionBank.vue'),
      meta: { roles: ['teacher'], permissions: ['question:list'] }
    },
    {
      path: '/student/course/:courseId',
      name: 'student-course-detail',
      component: () => import('@/views/student/course/Detail.vue'),
      // 课程详情：章节树 + 知识点标签 + 导学总览（4.2 / 4.4 / 4.5）
      meta: { roles: ['student'] }
    },
    {
      path: '/student/plans',
      name: 'student-plans',
      component: () => import('@/views/student/plan/List.vue'),
      // 我的学习计划列表（9.1）
      meta: { roles: ['student'] }
    },
    {
      path: '/student/plans/create',
      name: 'student-plan-create',
      component: () => import('@/views/student/plan/Create.vue'),
      // 创建学习计划：选课程 → 选知识点（9.2 复用）
      meta: { roles: ['student'] }
    },
    {
      path: '/student/plans/:planId',
      name: 'student-plan-detail',
      component: () => import('@/views/student/plan/Detail.vue'),
      // 学习计划详情（9.3）
      meta: { roles: ['student'] }
    },
    {
      path: '/student/tasks/today',
      name: 'student-today-tasks',
      component: () => import('@/views/student/task/Today.vue'),
      // 今日任务：到期状态、完成与刷新确认（9.4 / 9.5）
      meta: { roles: ['student'] }
    },
    {
      path: '/kb',
      name: 'kb-list',
      component: () => import('@/views/kb/KnowledgeBaseList.vue'),
      // 知识库管理：教师 / 学生 / 教务均可访问，后端按可见范围过滤（17.2.2）
      meta: { roles: ['student', 'teacher', 'admin'] }
    },
    {
      path: '/kb/:id',
      name: 'kb-detail',
      component: () => import('@/views/kb/KnowledgeBaseDetail.vue'),
      // 知识库详情：文档上传挂载、触发入库、进度与失败原因（17.4）
      meta: { roles: ['student', 'teacher', 'admin'] }
    },
    {
      path: '/digital-human',
      name: 'digital-human',
      component: () => import('@/views/digital-human/index.vue'),
      // 形象与情绪（FR-01 形象自定义）：形象风格、音色、语气、语速与表情规则
      meta: { roles: ['student', 'teacher', 'admin'] }
    },
    { path: '/', redirect: '/login' }
  ]
})

// 无需登录即可访问的页面
const whiteList = ['/login', '/activate']

// 按角色返回默认主页
function homePath(roleName) {
  return roleName === 'teacher' || roleName === 'admin' ? '/admin' : '/student'
}

router.beforeEach(async (to) => {
  const userStore = useUserStore()

  if (whiteList.includes(to.path)) {
    return userStore.token ? homePath(userStore.roleName) : true
  }
  if (!to.matched.length) return '/login'

  // 直接打开或刷新受保护页面时，凭 HttpOnly cookie 恢复内存中的 access token。
  if (!userStore.token) {
    try {
      await userStore.trySilentRefresh()
    } catch {
      return '/login'
    }
  }

  // 刷新或旧会话导致权限为空时，先拉取 /auth/me 补全，失败则回登录页
  if (!userStore.permissions || userStore.permissions.length === 0) {
    try {
      await userStore.fetchUserInfo()
    } catch (e) {
      return '/login'
    }
  }
  // 角色校验：meta.roles 命中其一即可
  if (to.meta?.roles && !userStore.hasRole(to.meta.roles)) {
    return homePath(userStore.roleName)
  }
  // 权限校验：meta.permissions 命中其一即可（*:* 通配由 hasPermission 统一处理）
  if (to.meta?.permissions) {
    const allowed = to.meta.permissions.some((code) => userStore.hasPermission(code))
    if (!allowed) {
      return homePath(userStore.roleName)
    }
  }
  return true
})

export default router
