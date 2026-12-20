// 按《大学生辅助学习 AI 数字人系统需求分析说明书》整理的功能菜单（界面占位）
const tint = {
  blue: 'linear-gradient(135deg, #8bb8ff, #5f8bff)',
  cyan: 'linear-gradient(135deg, #8bf1ff, #4fd6e8)',
  mint: 'linear-gradient(135deg, #9dffd9, #48d9a6)',
  violet: 'linear-gradient(135deg, #c9b2ff, #9b7bff)',
  amber: 'linear-gradient(135deg, #ffe0a3, #f5b955)',
  coral: 'linear-gradient(135deg, #ffc4ae, #ff8f6b)'
}

const privateChat = { key: 'chat', title: '私信', icon: 'chat', features: [] }

const student = {
  meta: {
    label: '学生'
  },
  groups: [
    {
      key: 'my-courses', title: '我的课程', icon: 'book', tag: '—',
      desc: '查看班级课程的学习进度和自主选修的课程详情。',
      features: []
    },
    {
      key: 'companion', title: '数字人陪伴', icon: 'chat', tag: 'FR-01',
      desc: '文字与图片提问、快捷提问、形象与情绪，学习统一入口。',
      // 不配 path：点侧栏时留在工作台内，由 RoleConsole 直接内嵌对话面板，
      // 这样侧栏不动、可随时切到其他分组（跳页会丢掉侧栏）。
      features: [
        {
          name: '数字人陪伴',
          desc: '文字 / 图片提问，可按对话选择知识库；常用问题一键发起，形象与情绪可自定义。',
          icon: 'chat',
          prio: 'P0',
          tint: tint.blue,
          path: '/ai-chat'
        }
      ]
    },
    {
      key: 'guide', title: '课程智能导学', icon: 'route', tag: 'FR-02',
      desc: '选择课程与班级，查阅学习资料，管理学习计划。',
      features: [
        { name: '课程与班级', desc: '查看热门课程、选择自建课或申请加入班级。', icon: 'book', tint: tint.blue, path: '/courses', enrollment: true },
        { name: '知识库', desc: '查看公共与课程知识库，浏览已入库的学习资料。', icon: 'book', prio: 'P1', tint: tint.cyan, path: '/kb' },
        { name: '我的学习计划', desc: '查看自建与教师发布的学习计划及完成进度，可新建计划。', icon: 'task', prio: 'P0', tint: tint.mint, path: '/student/plans' }
      ]
    },
    {
      key: 'homework', title: '作业与习题', icon: 'task', tag: 'FR-04',
      desc: '查看作业和试卷题解，复习错题，跟进学习任务与提醒。',
      features: [
        { name: '作业列表', desc: '作业任务、截止提醒与完成状态一览。', icon: 'task', prio: 'P0', tint: tint.amber },
        { name: '错题本', desc: '错题自动收录，按考点筛选与重做。', icon: 'book', prio: 'P0', tint: tint.coral },
        { name: '试卷与题解', desc: '浏览课程试卷，查看原题、参考答案和考点。', icon: 'doc', tint: tint.amber, path: '/exam' },
        {
          name: '今日任务',
          desc: '今日到期与逾期复习任务，完成并刷新确认状态。',
          icon: 'clock',
          prio: 'P0',
          tint: tint.amber,
          path: '/student/tasks/today'
        },
        {
          name: '完成提醒',
          desc: '作业截止与学习计划到点提醒，实时同步。',
          icon: 'bell',
          prio: 'P1',
          tint: tint.blue,
          path: '/student/notifications',
          noticeBadge: true
        }
      ]
    },
    {
      key: 'preview', title: '预习与复习', icon: 'calendar', tag: 'FR-05',
      desc: '预习清单、复习计划、记忆曲线与抽背默写速记。',
      features: [
        { name: '预习清单', desc: '课前预习任务与导学材料自动生成。', icon: 'calendar', prio: 'P0', tint: tint.cyan, path: '/student/plans?type=1' },
        { name: '复习计划', desc: '按遗忘曲线安排复习节奏。', icon: 'clock', prio: 'P0', tint: tint.blue, path: '/student/plans?type=2' },
        { name: '记忆曲线', desc: '可视化记忆保持率与最佳复习时点。', icon: 'chart', prio: 'P0', tint: tint.violet },
        { name: '抽背默写', desc: '考点抽背、公式速记与默写批改。', icon: 'doc', prio: 'P0', tint: tint.mint }
      ]
    },
    privateChat
  ]
}

const homeworkListEntry = student.groups
  .find((group) => group.key === 'homework')?.features.find((feature) => feature.name === '作业列表')
if (homeworkListEntry) homeworkListEntry.path = '/homework'

const wrongBookEntry = student.groups
  .find((group) => group.key === 'homework')?.features.find((feature) => feature.name === '错题本')
if (wrongBookEntry) wrongBookEntry.path = '/wrongbook'

const teacher = {
  meta: {
    label: '教师'
  },
  groups: [
    {
      key: 'my-courses', title: '我的课程', icon: 'graduation', tag: '—',
      desc: '查看我所教的课程与自建课程，点击课程查看班级、章节与知识点信息。',
      features: []
    },
    {
      key: 'kb', title: '知识库维护', icon: 'book', tag: 'FR-10',
      desc: '创建自建课，维护课程课件与题库。',
      features: [
        { name: '我教的课', desc: '查看任教班级和学生人数，创建与发布自建课程。', icon: 'book', tint: tint.blue, path: '/teacher/custom-courses' },
        { name: '知识点维护', desc: '按章节批量导入知识点，调整重点、难点、考点与易错点标签。', icon: 'target', tint: tint.mint, path: '/teacher/knowledge-points' },
        { name: '课件管理', desc: '上传、解析与更新课程课件资料。', icon: 'doc', prio: 'P2', tint: tint.violet, path: '/kb' },
        { name: '题库维护', desc: '题目录入、标签标注与难度分级。', icon: 'book', prio: 'P2', tint: tint.blue }
      ]
    },
    {
      key: 'hw', title: '作业管理', icon: 'task', tag: 'FR-10',
      desc: '作业发布、批阅与成绩统计，减轻重复性工作。',
      features: [
        { name: '发布作业', desc: '选择班级与题库，设置截止时间发布。', icon: 'task', prio: 'P2', tint: tint.mint },
        { name: '作业管理', desc: '逐份批阅、评分与评语，支持 AI 辅助。', icon: 'doc', prio: 'P2', tint: tint.amber },
        { name: '成绩统计', desc: '班级成绩分布、题目正确率统计。', icon: 'chart', prio: 'P2', tint: tint.coral }
      ]
    },
    {
      key: 'plan', title: '学习计划', icon: 'clock', tag: 'FR-05',
      desc: '发布预习/复习任务，按艾宾浩斯记忆曲线自动生成复习提醒。',
      features: [
        {
          name: '发布学习任务',
          desc: '选择学生与知识点，发布后自动生成 6 次复习提醒。',
          icon: 'task',
          prio: 'P1',
          tint: tint.mint,
          path: '/teacher/study-plan'
        }
      ]
    },
    privateChat
  ]
}

for (const item of teacher.groups.find((group) => group.key === 'hw')?.features ?? []) {
  item.path = '/teacher/homework'
}
const questionBankEntry = teacher.groups
  .find((group) => group.key === 'kb')?.features.find((feature) => feature.name === '题库维护')
if (questionBankEntry) questionBankEntry.path = '/teacher/questions'

const admin = {
  meta: {
    label: '管理员'
  },
  groups: [
    {
      key: 'course', title: '课程与班级', icon: 'book', tag: 'FR-10',
      desc: '管理课程、班级和开课安排。',
      features: []
    },
    {
      key: 'data', title: '数据大屏', icon: 'chart', tag: 'FR-10',
      desc: '实时查看班级学情与课程数据。',
      features: []
    },
    {
      key: 'system', title: '权限与系统', icon: 'shield', tag: '—',
      desc: '角色权限与操作日志，保障系统安全合规。',
      features: [
        { name: '角色授权', desc: '角色与权限码绑定，支持按角色查看。', icon: 'shield', prio: 'P2', tint: tint.violet, path: '/admin/role' },
        { name: '用户管理', desc: '用户列表与角色分配。', icon: 'users', prio: 'P2', tint: tint.blue, path: '/admin/user' },
        { name: '日志管理', desc: '登录、操作、运行日志统一查询。', icon: 'doc', prio: 'P2', tint: tint.amber, path: '/admin/log' }
      ]
    }
  ]
}

export default { student, teacher, admin }
