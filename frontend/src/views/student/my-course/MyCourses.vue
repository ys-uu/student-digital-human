<template>
  <div class="yc-page">
    <!-- ==================== 课程列表 ==================== -->
    <template v-if="!selectedId">
      <div class="tmc-toolbar">
        <div class="tmc-filters" role="tablist" aria-label="课程类型">
          <button
            type="button"
            class="tmc-filter"
            :class="{ active: filter === 'all' }"
            role="tab"
            :aria-selected="filter === 'all'"
            @click="filter = 'all'"
          >
            全部课程
            <em>{{ courses.length + electives.length }}</em>
          </button>
          <button
            type="button"
            class="tmc-filter"
            :class="{ active: filter === 'class' }"
            role="tab"
            :aria-selected="filter === 'class'"
            @click="filter = 'class'"
          >
            班级课程
            <em>{{ courses.length }}</em>
          </button>
          <button
            type="button"
            class="tmc-filter"
            :class="{ active: filter === 'elective' }"
            role="tab"
            :aria-selected="filter === 'elective'"
            @click="filter = 'elective'"
          >
            自主选修
            <em>{{ electives.length }}</em>
          </button>
        </div>
        <div class="tmc-actions">
          <el-button :loading="loading" @click="loadCourses">刷新</el-button>
        </div>
      </div>

      <el-alert v-if="errors.length" :title="errors.join('、') + '加载失败，请刷新重试'" type="warning" :closable="false" />
      <div v-if="!loading && !errors.length && !visibleClasses.length && !visibleElectives.length" class="empty-panel">
        <div class="empty-icon" aria-hidden="true">旗</div>
        <p>暂无符合条件的课程</p>
        <small>加入班级或在课程中心选课后，课程会出现在这里</small>
      </div>

      <div v-else class="course-grid" v-loading="loading">
        <article
          v-for="c in visibleClasses"
          :key="'class-' + c.courseId"
          class="course-card"
          tabindex="0"
          role="button"
          @click="openCourse(c.courseId)"
          @keydown.enter="openCourse(c.courseId)"
          @keydown.space.prevent="openCourse(c.courseId)"
        >
          <header class="cc-head">
            <span class="cc-icon" aria-hidden="true"><Icon name="book" aria-hidden="true" /></span>
            <span class="cc-kind official">班级课程</span>
            <el-tag type="success" size="small">在学</el-tag>
          </header>
          <h3>{{ c.courseName }}</h3>
          <p class="cc-code">课程号：{{ c.courseCode || '—' }}</p>
          <p class="cc-meta">
            {{ c.teacherName ? '教师 ' + c.teacherName : '教师待定' }} · {{ c.academicTerm || '当前学期' }} · 学分 {{ c.credit ?? '—' }}
          </p>
          <p class="cc-intro">{{ c.className || '—' }} · {{ c.chapterCount }} 章 {{ c.knowledgePointCount }} 个知识点</p>
          <div class="cc-stats">
            <div>
              <strong>{{ formatMinutes(c.studyMinutes) }}</strong>
              <span>累计学习</span>
            </div>
            <div>
              <strong>{{ c.masteryRate == null ? '—' : c.masteryRate + '%' }}</strong>
              <span>掌握度</span>
            </div>
            <div>
              <strong>{{ c.planFinishedCount }}/{{ c.planItemCount }}</strong>
              <span>计划任务</span>
            </div>
            <div>
              <strong>{{ c.homeworkDoneCount }}/{{ c.homeworkCount }}</strong>
              <span>作业</span>
            </div>
          </div>
          <div class="progress-line">
            <div class="bar" :style="{ width: planPercent(c) + '%' }"></div>
          </div>
          <footer class="cc-foot">
            <span class="cc-status">
              <span class="muted">计划完成 {{ planPercent(c) }}%</span>
              <span v-if="c.overdueTaskCount > 0" class="tag danger">逾期 {{ c.overdueTaskCount }}</span>
              <span v-else-if="c.pendingTaskCount > 0" class="tag warn">待办 {{ c.pendingTaskCount }}</span>
              <span v-else class="tag ok">无待办</span>
            </span>
            <span class="cc-link">查看课程详情 <i aria-hidden="true">→</i></span>
          </footer>
        </article>
        <RouterLink v-for="c in visibleElectives" :key="'elective-' + c.id"
          class="course-card elective"
          :to="{ name: 'student-enrollment', query: { customCourseId: c.id, group: 'my-courses', from: 'console' } }">
          <header class="cc-head">
            <span class="cc-icon" aria-hidden="true"><Icon name="doc" aria-hidden="true" /></span>
            <span class="cc-kind custom">自主选修</span>
            <el-tag type="success" size="small">已选课</el-tag>
          </header>
          <h3>{{ c.courseName }}</h3>
          <p class="cc-code">课程号：{{ c.courseCode || '—' }}</p>
          <p class="cc-meta">
            {{ c.college || c.subjectType || '通识' }} · 学分 {{ c.credit ?? '—' }} · 教师 {{ c.teacherName || '待定' }}
          </p>
          <p class="cc-intro">{{ c.intro || '暂无课程简介' }}</p>
          <footer class="cc-foot">
            <span class="muted">自主选修课程</span>
            <span class="cc-link">查看课程详情 <i aria-hidden="true">→</i></span>
          </footer>
        </RouterLink>
      </div>
    </template>

    <!-- ==================== 课程详情 ==================== -->
    <template v-else>
      <section class="course-hero" v-loading="detailLoading">
        <div class="hero-main">
          <button class="back-link" type="button" @click="backToList">← 返回我的课程</button>
          <h2>{{ detail.course?.courseName || '课程' }}</h2>
          <p class="hero-sub">
            {{ detail.course?.academicTerm || '当前学期' }} · {{ detail.course?.className || '—' }}
          </p>
          <p class="hero-meta">
            <span>教师 {{ detail.course?.teacherName || '—' }}</span>
            <span class="sep" aria-hidden="true">|</span>
            <span>{{ detail.course?.chapterCount || 0 }} 个章节</span>
            <span class="sep" aria-hidden="true">|</span>
            <span>{{ detail.course?.knowledgePointCount || 0 }} 个知识点</span>
          </p>
        </div>
        <div class="hero-badge" aria-hidden="true">
          <span>{{ (detail.course?.courseName || '课').slice(0, 1) }}</span>
        </div>
      </section>

      <nav class="tabbar" aria-label="课程数据分区">
        <button
          v-for="t in tabs"
          :key="t.key"
          type="button"
          class="tab"
          :class="{ active: activeTab === t.key }"
          :aria-current="activeTab === t.key ? 'page' : undefined"
          @click="activeTab = t.key"
        >
          {{ t.label }}
          <em v-if="t.count">{{ t.count }}</em>
        </button>
      </nav>

      <div class="chipbar" v-if="activeTab === 'log'">
        <button
          v-for="chip in logChips"
          :key="chip.key"
          type="button"
          class="chip"
          :class="{ active: logFilter === chip.key }"
          @click="logFilter = chip.key"
        >
          {{ chip.label }}
        </button>
      </div>

      <!-- 未完成：按分类分列（对应学习日志上方的分类栏） -->
      <div class="chipbar" v-if="activeTab === 'todo'">
        <button
          v-for="chip in todoChips"
          :key="chip.key"
          type="button"
          class="chip"
          :class="{ active: todoFilter === chip.key }"
          @click="todoFilter = chip.key"
        >
          {{ chip.label }}
          <em v-if="chip.count">{{ chip.count }}</em>
        </button>
      </div>

      <!-- 学习日志 -->
      <section v-show="activeTab === 'log'" class="panel">
        <!-- 顶部四项：均针对当前登录学生在本课程内的数据 -->
        <div class="stat-strip">
          <div class="stat">
            <span>本课程学习时长</span>
            <b>{{ formatMinutes(detail.course?.studyMinutes) }}</b>
            <small>近 7 天 {{ formatMinutes(detail.weekMinutes) }}</small>
          </div>
          <div class="stat">
            <span>我的学习计划</span>
            <b class="primary">{{ planTotals.finished }}/{{ planTotals.total }}</b>
            <small>共 {{ detail.plans?.length || 0 }} 个计划 · 完成 {{ planTotals.percent }}%</small>
          </div>
          <div class="stat">
            <span>我的作业提交</span>
            <b class="primary">{{ homeworkTotals.submitted }}/{{ homeworkTotals.total }}</b>
            <small>已提交 / 本课程作业总数</small>
          </div>
          <div class="stat">
            <span>我的知识掌握度</span>
            <b class="primary">{{ detail.course?.masteryRate == null ? '暂无' : detail.course.masteryRate + '%' }}</b>
            <small>记忆保持率 {{ detail.retention == null ? '暂无' : detail.retention + '%' }}</small>
          </div>
        </div>

        <div v-if="logFilter === 'all' || logFilter === 'chapter'" class="block">
          <h3>章节掌握度</h3>
          <ul v-if="detail.chapters?.length" class="chapter-list">
            <li v-for="ch in detail.chapters" :key="ch.chapterId">
              <div class="chapter-row">
                <span class="chapter-name">{{ ch.chapterName }}</span>
                <span class="chapter-meta">{{ ch.knowledgePointCount }} 个知识点</span>
                <span class="chapter-score">{{ ch.masteryRate == null ? '暂无' : ch.masteryRate + '%' }}</span>
              </div>
              <div class="bar-track">
                <div
                  class="bar-fill"
                  :class="{ low: ch.masteryRate != null && ch.masteryRate < 40 }"
                  :style="{ width: (ch.masteryRate || 0) + '%' }"
                ></div>
              </div>
            </li>
          </ul>
          <p v-else class="empty-text">暂无章节掌握度记录</p>
        </div>

        <div v-if="logFilter === 'all' || logFilter === 'plan'" class="block">
          <h3>学习计划进度</h3>
          <table v-if="detail.plans?.length" class="data-table">
            <thead>
              <tr><th>计划</th><th>类型</th><th>完成</th><th>进度</th><th>状态</th></tr>
            </thead>
            <tbody>
              <tr v-for="p in visiblePlans" :key="p.planId">
                <td class="ellipsis">{{ p.title }}</td>
                <td>{{ planTypeLabel(p.planType) }}</td>
                <td>{{ p.finishedCount }}/{{ p.itemCount }}</td>
                <td>
                  <div class="bar-track small">
                    <div class="bar-fill" :style="{ width: (p.progress || 0) + '%' }"></div>
                  </div>
                </td>
                <td>{{ planStatusLabel(p.status) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="empty-text">该课程暂无学习计划</p>
        </div>

        <div v-if="logFilter === 'all' || logFilter === 'homework'" class="block">
          <h3>作业提交</h3>
          <table v-if="detail.homework?.length" class="data-table">
            <thead>
              <tr><th>作业</th><th>截止时间</th><th>状态</th><th>得分</th></tr>
            </thead>
            <tbody>
              <tr v-for="h in visibleHomework" :key="h.homeworkId">
                <td class="ellipsis">{{ h.title }}</td>
                <td>{{ formatTime(h.deadline) }}</td>
                <td>
                  <span class="tag" :class="homeworkTagClass(h.submitStatus)">{{ homeworkLabel(h.submitStatus) }}</span>
                </td>
                <td>{{ h.totalScore == null ? '—' : h.totalScore }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="empty-text">该课程暂无作业</p>
        </div>
      </section>

      <!-- 学习内容 -->
      <section v-show="activeTab === 'content'" class="panel">
        <h3>章节与知识点</h3>
        <table v-if="detail.chapters?.length" class="data-table">
          <thead>
            <tr><th>章节</th><th>知识点数</th><th>我的掌握度</th><th>状态</th></tr>
          </thead>
          <tbody>
            <tr v-for="ch in detail.chapters" :key="ch.chapterId">
              <td>{{ ch.chapterName }}</td>
              <td>{{ ch.knowledgePointCount }}</td>
              <td>{{ ch.masteryRate == null ? '暂无' : ch.masteryRate + '%' }}</td>
              <td>
                <span class="tag" :class="masteryTagClass(ch.masteryRate)">{{ masteryLabel(ch.masteryRate) }}</span>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty-text">暂无章节数据</p>
      </section>

      <!-- 未完成 -->
      <section v-show="activeTab === 'todo'" class="panel">
        <template v-if="todoFilter !== 'homework'">
          <h3>未完成的学习任务</h3>
          <div v-for="g in visibleUnfinishedGroups" :key="g.type" class="block type-block">
            <h4 class="group-title">
              {{ g.label }}
              <em class="group-count">{{ g.plans.length }}</em>
            </h4>
            <table class="data-table">
              <thead>
                <tr><th>计划</th><th>剩余任务</th><th>完成</th><th>进度</th><th>操作</th></tr>
              </thead>
              <tbody>
                <tr
                  v-for="p in g.plans"
                  :key="p.planId"
                  class="clickable-row"
                  tabindex="0"
                  @click="openPlanDetail(p.planId)"
                  @keydown.enter="openPlanDetail(p.planId)"
                >
                  <td class="ellipsis">{{ p.title }}</td>
                  <td>{{ Math.max((p.itemCount || 0) - (p.finishedCount || 0), 0) }}</td>
                  <td>{{ p.finishedCount }}/{{ p.itemCount }}</td>
                  <td>{{ p.progress || 0 }}%</td>
                  <td><span class="row-link">查看详情</span></td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-if="!visibleUnfinishedGroups.length" class="empty-text">该课程的计划任务均已全部完成</p>
        </template>

        <template v-if="todoFilter === 'all' || todoFilter === 'homework'">
          <h3 class="gap">
            未提交的作业
            <em class="group-count" v-if="unsubmittedHomework.length">{{ unsubmittedHomework.length }}</em>
          </h3>
          <table v-if="unsubmittedHomework.length" class="data-table">
            <thead>
              <tr><th>作业</th><th>截止时间</th><th>操作</th></tr>
            </thead>
            <tbody>
              <tr
                v-for="h in unsubmittedHomework"
                :key="h.homeworkId"
                class="clickable-row"
                tabindex="0"
                @click="openHomeworkDetail(h.homeworkId)"
                @keydown.enter="openHomeworkDetail(h.homeworkId)"
              >
                <td class="ellipsis">{{ h.title }}</td>
                <td>{{ formatTime(h.deadline) }}</td>
                <td><span class="row-link">去完成</span></td>
              </tr>
            </tbody>
          </table>
          <p v-else class="empty-text">该课程的作业均已提交</p>
        </template>
      </section>

      <!-- 成绩单 -->
      <section v-show="activeTab === 'score'" class="panel">
        <h3>作业成绩</h3>
        <table v-if="scoredHomework.length" class="data-table">
          <thead>
            <tr><th>作业</th><th>得分</th><th>状态</th></tr>
          </thead>
          <tbody>
            <tr v-for="h in scoredHomework" :key="h.homeworkId">
              <td class="ellipsis">{{ h.title }}</td>
              <td><b>{{ h.totalScore }}</b></td>
              <td><span class="tag ok">{{ homeworkLabel(h.submitStatus) }}</span></td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty-text">暂无已批改的作业成绩</p>
      </section>

      <!-- 学习资料 -->
      <section v-show="activeTab === 'material'" class="panel empty-panel">
        <div class="empty-icon" aria-hidden="true">资</div>
        <p>暂无学习资料</p>
        <small>课程资料发布后会在这里展示（只读）</small>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import Icon from '@/components/Icon.vue'
import { listMyCourses, getMyCourseDetail } from '@/api/v1/myCourse'
import { listSelectedCourses } from '@/api/v1/courses'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const detailLoading = ref(false)
const courses = ref([])
const electives = ref([])
const filter = ref('all')
const errors = ref([])
const visibleClasses = computed(() => filter.value === 'elective' ? [] : courses.value)
const visibleElectives = computed(() => filter.value === 'class' ? [] : electives.value)
const selectedId = ref(null)
const detail = reactive({})
// Tab 与 URL ?tab= 同步（规范 §7）：刷新 / 分享不丢位置
const TAB_KEYS = ['log', 'content', 'todo', 'score', 'material']
const activeTab = ref(
  TAB_KEYS.includes(String(route.query.tab || '')) ? String(route.query.tab) : 'log'
)

watch(activeTab, (v) => {
  if (route.query.tab === v) return
  router.replace({ query: { ...route.query, tab: v } })
})

watch(
  () => route.query.tab,
  (v) => {
    const key = TAB_KEYS.includes(String(v || '')) ? String(v) : 'log'
    if (activeTab.value !== key) activeTab.value = key
  }
)
const logFilter = ref('all')
const todoFilter = ref('all')
// 记住课程详情视图（课程、页签、筛选），从计划/作业详情返回时回到原来的“未完成”等页签
const VIEW_STATE_KEY = 'student:my-courses:view'

function saveViewState() {
  try {
    sessionStorage.setItem(VIEW_STATE_KEY, JSON.stringify({
      courseId: selectedId.value ? Number(selectedId.value) : null,
      activeTab: activeTab.value,
      logFilter: logFilter.value,
      todoFilter: todoFilter.value
    }))
  } catch (e) {
    // 忽略存储不可用
  }
}

function readViewState() {
  try {
    return JSON.parse(sessionStorage.getItem(VIEW_STATE_KEY) || 'null')
  } catch (e) {
    return null
  }
}

const tabs = computed(() => [
  { key: 'log', label: '学习日志' },
  { key: 'content', label: '学习内容' },
  { key: 'todo', label: '未完成', count: unfinishedPlans.value.length + unsubmittedHomework.value.length },
  { key: 'score', label: '成绩单' },
  { key: 'material', label: '学习资料' }
])

const logChips = [
  { key: 'all', label: '全部日志' },
  { key: 'chapter', label: '章节' },
  { key: 'plan', label: '计划' },
  { key: 'homework', label: '作业' }
]

const visiblePlans = computed(() => (detail.plans || []).slice(0, 10))
const visibleHomework = computed(() => (detail.homework || []).slice(0, 10))
const unfinishedPlans = computed(() => (detail.plans || []).filter((p) => (p.progress || 0) < 100))
const unsubmittedHomework = computed(() => (detail.homework || []).filter((h) => (h.submitStatus || 0) === 0))
const scoredHomework = computed(() => (detail.homework || []).filter((h) => h.totalScore != null))

/** 本课程该学生的学习计划任务汇总 */
const planTotals = computed(() => {
  const plans = detail.plans || []
  const total = plans.reduce((sum, p) => sum + Number(p.itemCount || 0), 0)
  const finished = plans.reduce((sum, p) => sum + Number(p.finishedCount || 0), 0)
  return { total, finished, percent: total ? Math.min(100, Math.round((finished * 100) / total)) : 0 }
})

/** 本课程该学生的作业提交汇总 */
const homeworkTotals = computed(() => {
  const homework = detail.homework || []
  const submitted = homework.filter((h) => Number(h.submitStatus || 0) >= 1).length
  return { total: homework.length, submitted }
})

/** 未完成任务按计划类型分组：预习 / 复习 / 备考，无数据的分组不展示 */
const unfinishedGroups = computed(() =>
  [
    { type: 1, label: '预习' },
    { type: 2, label: '复习' },
    { type: 3, label: '备考' }
  ]
    .map((g) => ({ ...g, plans: unfinishedPlans.value.filter((p) => Number(p.planType) === g.type) }))
    .filter((g) => g.plans.length)
)

/** 未完成分类栏：全部 / 预习 / 复习 / 备考 / 作业 */
const todoChips = computed(() => {
  const countByType = (type) => unfinishedPlans.value.filter((p) => Number(p.planType) === type).length
  return [
    { key: 'all', label: '全部', count: unfinishedPlans.value.length + unsubmittedHomework.value.length },
    { key: '1', label: '预习', count: countByType(1) },
    { key: '2', label: '复习', count: countByType(2) },
    { key: '3', label: '备考', count: countByType(3) },
    { key: 'homework', label: '作业', count: unsubmittedHomework.value.length }
  ]
})

const visibleUnfinishedGroups = computed(() => {
  if (todoFilter.value === 'all' || todoFilter.value === 'homework') return unfinishedGroups.value
  return unfinishedGroups.value.filter((g) => String(g.type) === todoFilter.value)
})

function openPlanDetail(planId) {
  if (!planId) return
  router.push(`/student/plans/${planId}`)
}

function openHomeworkDetail(homeworkId) {
  if (!homeworkId) return
  router.push(`/homework/${homeworkId}`)
}

function planPercent(c) {
  const total = Number(c.planItemCount || 0)
  if (!total) return 0
  return Math.min(100, Math.round((Number(c.planFinishedCount || 0) * 100) / total))
}

function formatMinutes(minutes) {
  const m = Number(minutes || 0)
  if (m < 60) return m + ' min'
  const h = Math.floor(m / 60)
  const rest = m % 60
  return rest ? `${h}h${rest}m` : `${h}h`
}

function formatTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

function planTypeLabel(type) {
  return { 1: '预习', 2: '复习', 3: '备考' }[type] || '计划'
}

function planStatusLabel(status) {
  return { 0: '未开始', 1: '进行中', 2: '已完成' }[status] || '—'
}

function homeworkLabel(status) {
  return { 0: '未提交', 1: '已提交', 2: '已批改' }[status] || '未提交'
}

function homeworkTagClass(status) {
  return { 0: 'warn', 1: 'info', 2: 'ok' }[status] || 'info'
}

function masteryLabel(rate) {
  if (rate == null) return '暂无记录'
  if (rate >= 80) return '掌握良好'
  if (rate >= 40) return '仍需巩固'
  return '薄弱'
}

function masteryTagClass(rate) {
  if (rate == null) return 'info'
  if (rate >= 80) return 'ok'
  if (rate >= 40) return 'warn'
  return 'danger'
}

async function loadCourses() {
  loading.value = true
  errors.value = []
  const [classes, selected] = await Promise.allSettled([listMyCourses(), listSelectedCourses()])
  courses.value = classes.status === 'fulfilled' && classes.value?.code === 200 ? classes.value.data || [] : []
  electives.value = selected.status === 'fulfilled' ? selected.value || [] : []
  if (classes.status === 'rejected' || classes.value?.code !== 200) errors.value.push('班级课程')
  if (selected.status === 'rejected') errors.value.push('自主选修')
  loading.value = false
}

async function openCourse(courseId, restore = null) {
  if (!courseId) return
  selectedId.value = courseId
  activeTab.value = restore?.activeTab || 'log'
  logFilter.value = restore?.logFilter || 'all'
  todoFilter.value = restore?.todoFilter || 'all'
  detailLoading.value = true
  try {
    const res = await getMyCourseDetail(courseId)
    if (res.code === 200) {
      Object.keys(detail).forEach((k) => delete detail[k])
      Object.assign(detail, res.data || {})
    } else {
      ElMessage.error(res.msg || '加载课程数据失败')
      selectedId.value = null
    }
  } catch (e) {
    ElMessage.error('加载课程数据失败：' + (e.response?.data?.msg || e.message))
    selectedId.value = null
  } finally {
    detailLoading.value = false
  }
}

function backToList() {
  selectedId.value = null
  Object.keys(detail).forEach((k) => delete detail[k])
}

watch([selectedId, activeTab, logFilter, todoFilter], saveViewState)

onMounted(async () => {
  await loadCourses()
  const saved = readViewState()
  if (saved?.courseId && courses.value.some((c) => Number(c.courseId) === Number(saved.courseId))) {
    await openCourse(Number(saved.courseId), saved)
  }
})
</script>

<style scoped>
.yc-page {
  display: grid;
  gap: var(--space-4);
  padding: 0 0 var(--space-5);
  color: var(--color-text-strong);
}

/* ===== 列表 ===== */
.tmc-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  flex-wrap: wrap;
}

.tmc-filters {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.tmc-filter {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  min-height: 36px;
  padding: 0 var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  font-family: inherit;
  cursor: pointer;
}

.tmc-filter em {
  font-style: normal;
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.tmc-filter.active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary-border);
  font-weight: var(--weight-semibold);
}

.tmc-filter.active em {
  color: var(--color-primary);
}

.tmc-actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.hint {
  margin: 0;
  font-size: var(--text-sm);
  color: var(--color-muted);
}

.elective {
  color: inherit;
  text-decoration: none;
}

.course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: var(--space-3);
}

.course-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  cursor: pointer;
  transition: border-color var(--duration-fast) var(--easing-standard), box-shadow var(--duration-fast) var(--easing-standard), transform var(--duration-fast) var(--easing-standard);
}

.course-card:hover,
.course-card:focus-visible {
  border-color: var(--color-primary-border);
  box-shadow: var(--shadow-md);
  transform: translateY(-1px);
  outline: none;
}

.cc-head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.cc-icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: var(--radius-md);
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary-border);
  flex: none;
}

.cc-icon :deep(.ic) {
  width: 19px;
  height: 19px;
}

.cc-kind {
  display: inline-flex;
  align-items: center;
  padding: var(--space-1) 8px;
  border-radius: var(--radius-sm);
  font-size: var(--text-xs);
  font-weight: var(--weight-semibold);
}

.cc-kind.official {
  color: #1d6f42;
  background: #e8f7ef;
}

.cc-kind.custom {
  color: #5b45b8;
  background: #efebff;
}

.cc-head .el-tag {
  margin-left: auto;
}

.course-card h3 {
  margin: 0;
  font-size: var(--text-md);
  color: var(--color-text-strong);
}

.cc-code,
.cc-meta,
.cc-intro {
  margin: 0;
  font-size: var(--text-xs);
  color: var(--color-muted);
  line-height: var(--leading-normal);
}

.cc-code {
  color: var(--color-text-secondary);
  font-weight: var(--weight-medium);
}

.cc-intro {
  min-height: 36px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.cc-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-2);
  padding: var(--space-2) 0;
  border-top: 1px solid var(--color-border);
  border-bottom: 1px solid var(--color-border);
}

.cc-stats div {
  display: grid;
  gap: var(--space-1);
  text-align: center;
}

.cc-stats strong {
  font-size: var(--text-sm);
  color: var(--color-text-strong);
}

.cc-stats span {
  font-size: var(--text-2xs);
  color: var(--color-muted);
}

.progress-line {
  height: 6px;
  border-radius: 99px;
  background: #eef3fa;
  overflow: hidden;
}

.progress-line .bar {
  height: 100%;
  border-radius: 99px;
  background: linear-gradient(90deg, #6fa8ff, #2f6feb);
}

.cc-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: var(--text-sm);
  font-weight: var(--weight-medium);
  color: var(--color-primary);
}

.cc-status {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.cc-status .muted {
  font-size: var(--text-xs);
}

.cc-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  white-space: nowrap;
}

.cc-link i {
  font-style: normal;
  transition: transform var(--duration-fast) var(--easing-standard);
}

.course-card:hover .cc-link i {
  transform: translateX(3px);
}

.muted {
  color: var(--color-muted);
}

.stat small {
  display: block;
  margin-top: 4px;
  font-size: 11px;
  color: var(--color-muted);
}

.clickable-row {
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.clickable-row:hover,
.clickable-row:focus-visible {
  background: #f2f7ff;
  outline: none;
}

.row-link {
  color: var(--color-primary);
  font-size: 12px;
  white-space: nowrap;
}

/* ===== 详情：横幅 ===== */
.course-hero {
  position: relative;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: var(--space-4) var(--space-4) var(--space-4);
  border-radius: 10px 10px 0 0;
  background: linear-gradient(180deg, #dbe9fd 0%, #eaf2ff 62%, #f5f9ff 100%);
  border: 1px solid var(--color-border);
  border-bottom: 0;
}

.back-link {
  padding: 0 0 8px;
  border: 0;
  background: transparent;
  color: var(--color-primary);
  font-size: 12px;
  cursor: pointer;
}

.back-link:hover {
  text-decoration: underline;
}

.hero-main h2 {
  margin: 0 0 var(--space-2);
  font-size: var(--text-lg);
  color: var(--color-text-strong);
  letter-spacing: 0.2px;
}

.hero-sub {
  margin: 0 0 var(--space-2);
  font-size: 12px;
  color: var(--color-text);
}

.hero-meta {
  margin: 0;
  font-size: 12px;
  color: #6b7a90;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.hero-meta .sep {
  color: #b8c4d6;
}

.hero-badge {
  flex: none;
  width: 62px;
  height: 62px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, 0.75);
  border: 2px solid var(--color-surface);
  box-shadow: 0 2px 8px rgba(47, 111, 235, 0.14);
}

.hero-badge span {
  font-size: var(--text-lg);
  font-weight: 700;
  color: var(--color-primary);
}

/* ===== 标签栏 ===== */
.tabbar {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 0 var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-bottom: 1px solid #e8eef7;
  overflow-x: auto;
}

.tab {
  position: relative;
  padding: var(--space-3) var(--space-3);
  border: 0;
  background: transparent;
  color: #4a5a70;
  font-size: var(--text-sm);
  cursor: pointer;
  white-space: nowrap;
}

.tab:hover {
  color: var(--color-primary);
}

.tab.active {
  color: var(--color-primary);
  font-weight: 600;
}

.tab.active::after {
  content: '';
  position: absolute;
  left: 12px;
  right: 12px;
  bottom: 0;
  height: 2px;
  border-radius: 2px;
  background: var(--color-primary);
}

.tab em {
  margin-left: 4px;
  font-style: normal;
  font-size: 11px;
  padding: 0 var(--space-1);
  border-radius: 99px;
  background: #fdecec;
  color: #d64545;
}

.chipbar {
  display: flex;
  gap: 8px;
  padding: var(--space-3) var(--space-3);
  background: #f7faff;
  border-left: 1px solid var(--color-border);
  border-right: 1px solid var(--color-border);
}

.chip {
  padding: 4px var(--space-3);
  border-radius: 4px;
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text);
  font-size: 12px;
  cursor: pointer;
}

.chip.active {
  border-color: var(--color-primary);
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

.chip em {
  margin-left: 4px;
  font-style: normal;
  font-size: 11px;
  color: var(--color-muted);
}

.chip.active em {
  color: var(--color-primary);
}

/* ===== 内容面板 ===== */
.panel {
  padding: var(--space-4) var(--space-4) var(--space-5);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-top: 0;
  border-radius: 0 0 10px 10px;
  min-height: 320px;
}

.stat-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.stat {
  padding: var(--space-3) var(--space-3);
  border-radius: 8px;
  background: #f6f9ff;
  border: 1px solid #e4ecfa;
  display: grid;
  gap: 4px;
}

.stat span {
  font-size: 12px;
  color: var(--color-muted);
}

.stat b {
  font-size: 20px;
  color: var(--color-text-strong);
}

.stat b.primary {
  color: var(--color-primary);
}

.block {
  margin-bottom: var(--space-4);
}

.block h3,
.panel h3 {
  margin: 0 0 var(--space-2);
  font-size: 14px;
  color: var(--color-text-strong);
  font-weight: 600;
}

.panel h3.gap {
  margin-top: var(--space-4);
}

.type-block + .type-block {
  margin-top: var(--space-4);
}

.group-title {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin: 0 0 8px;
  padding-left: 8px;
  border-left: 3px solid var(--color-primary);
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-text-strong);
}

.group-count {
  font-style: normal;
  font-size: 11px;
  line-height: 18px;
  padding: 0 var(--space-2);
  border-radius: 99px;
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.chapter-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: var(--space-3);
}

.chapter-row {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--text-sm);
  margin-bottom: var(--space-2);
}

.chapter-name {
  color: var(--color-text-strong);
}

.chapter-meta {
  color: var(--color-muted);
  font-size: 12px;
}

.chapter-score {
  margin-left: auto;
  font-weight: 600;
  color: var(--color-primary);
}

.bar-track {
  height: 6px;
  border-radius: 99px;
  background: #eef3fa;
  overflow: hidden;
}

.bar-track.small {
  height: 5px;
  min-width: 70px;
}

.bar-fill {
  height: 100%;
  border-radius: 99px;
  background: linear-gradient(90deg, #6fa8ff, #2f6feb);
}

.bar-fill.low {
  background: linear-gradient(90deg, #ffb27a, #f0842c);
}

.data-table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--text-sm);
}

.data-table th,
.data-table td {
  padding: var(--space-2) var(--space-2);
  border-bottom: 1px solid #eef2f8;
  text-align: left;
  vertical-align: middle;
}

.data-table th {
  font-weight: 500;
  color: var(--color-muted);
  font-size: 12px;
  background: #fafcff;
}

.data-table tbody tr:hover {
  background: #f9fbff;
}

.ellipsis {
  max-width: 320px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag {
  display: inline-block;
  padding: var(--space-1) 8px;
  border-radius: 3px;
  font-size: 12px;
  line-height: 18px;
}

.tag.ok {
  color: #1a7f4b;
  background: #e9f8ef;
}

.tag.warn {
  color: #a8620a;
  background: var(--color-warning-soft);
}

.tag.danger {
  color: #c0392b;
  background: var(--color-danger-soft);
}

.tag.info {
  color: #5a6b82;
  background: #eef2f8;
}

.empty-text {
  margin: 0;
  padding: var(--space-5) 0;
  text-align: center;
  color: #9aa6b6;
  font-size: var(--text-sm);
}

.empty-panel {
  display: grid;
  justify-items: center;
  gap: var(--space-2);
  padding: var(--space-6) 0;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 10px;
  text-align: center;
}

.empty-icon {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: #e8f0fe;
  color: var(--color-primary);
  font-size: var(--text-md);
  font-weight: 600;
}

.empty-panel p {
  margin: var(--space-2) 0 0;
  color: var(--color-text);
  font-size: 14px;
}

.empty-panel small {
  color: #9aa6b6;
  font-size: 12px;
}

@media (max-width: 1024px) {
  .stat-strip,
  .cc-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .course-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .ellipsis {
    max-width: 160px;
  }
}
</style>
