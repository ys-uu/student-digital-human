<template>
  <div class="yc-page">
    <!-- ==================== 课程列表 ==================== -->
    <template v-if="!selectedId">
      <div class="page-head">
        <el-radio-group v-model="filter" aria-label="课程类型">
          <el-radio-button value="all">全部课程 ({{ courses.length + electives.length }})</el-radio-button>
          <el-radio-button value="class">班级课程 ({{ courses.length }})</el-radio-button>
          <el-radio-button value="elective">自主选修 ({{ electives.length }})</el-radio-button>
        </el-radio-group>
        <button class="ghost-btn" type="button" :disabled="loading" @click="loadCourses">刷新</button>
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
        >
          <div class="cover" :class="coverClass(c.subjectType)">
            <span class="cover-title">{{ c.courseName }}</span>
            <span class="cover-sub">班级课程 · {{ c.className || '—' }}</span>
            <span class="cover-teacher">{{ c.teacherName || '—' }}</span>
          </div>
          <div class="card-body">
            <div class="meta-line">
              <span>{{ c.academicTerm || '当前学期' }}</span>
              <span class="dot" aria-hidden="true">·</span>
              <span>{{ c.chapterCount }} 章 {{ c.knowledgePointCount }} 个知识点</span>
            </div>
            <div class="metric-row">
              <div class="metric">
                <b>{{ formatMinutes(c.studyMinutes) }}</b>
                <span>累计学习</span>
              </div>
              <div class="metric">
                <b>{{ c.masteryRate == null ? '—' : c.masteryRate + '%' }}</b>
                <span>掌握度</span>
              </div>
              <div class="metric">
                <b>{{ c.planFinishedCount }}/{{ c.planItemCount }}</b>
                <span>计划任务</span>
              </div>
              <div class="metric">
                <b>{{ c.homeworkDoneCount }}/{{ c.homeworkCount }}</b>
                <span>作业</span>
              </div>
            </div>
            <div class="progress-line">
              <div class="bar" :style="{ width: planPercent(c) + '%' }"></div>
            </div>
            <div class="card-foot">
              <span class="muted">计划完成 {{ planPercent(c) }}%</span>
              <span v-if="c.overdueTaskCount > 0" class="tag danger">逾期 {{ c.overdueTaskCount }}</span>
              <span v-else-if="c.pendingTaskCount > 0" class="tag warn">待办 {{ c.pendingTaskCount }}</span>
              <span v-else class="tag ok">无待办</span>
            </div>
          </div>
        </article>
        <RouterLink v-for="c in visibleElectives" :key="'elective-' + c.id"
          class="course-card elective"
          :to="{ name: 'student-enrollment', query: { customCourseId: c.id, group: 'my-courses', from: 'console' } }">
          <div class="cover" :class="coverClass(c.subjectType)">
            <span class="cover-title">{{ c.courseName }}</span>
            <span class="cover-sub">自主选修 · {{ c.college || c.subjectType || '通识' }}</span>
            <span class="cover-teacher">{{ c.teacherName || '教师待定' }}</span>
          </div>
          <div class="card-body">
            <div class="meta-line">{{ c.subjectType }} {{ c.credit != null ? '· ' + c.credit + ' 学分' : '' }}</div>
            <p class="intro">{{ c.intro || '暂无课程简介' }}</p>
            <div class="card-foot">查看课程详情 →</div>
          </div>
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
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listMyCourses, getMyCourseDetail } from '@/api/v1/myCourse'
import { listSelectedCourses } from '@/api/v1/courses'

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
const activeTab = ref('log')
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

function coverClass(subjectType) {
  return ['cover-blue', 'cover-teal', 'cover-indigo', 'cover-amber', 'cover-rose', 'cover-slate'][
    ((Number(subjectType) || 1) - 1) % 6
  ]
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
  padding: 0 0 28px;
  color: #1f2d3d;
}

/* ===== 列表 ===== */
.page-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.page-head h2 {
  margin: 0 0 6px;
  font-size: 20px;
  color: #101c33;
}

.hint {
  margin: 0;
  font-size: 13px;
  color: #7a8699;
}

.ghost-btn {
  min-height: 34px;
  padding: 0 14px;
  border-radius: 6px;
  border: 1px solid #d3dce8;
  background: #fff;
  color: #33475b;
  font-size: 13px;
  cursor: pointer;
}

.ghost-btn:hover {
  border-color: #2f6feb;
  color: #2f6feb;
}

.elective { color: inherit; text-decoration: none; }
.intro {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 14px;
  line-height: 1.6;
  color: #536580;
}
.course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 16px;
}

.course-card {
  background: #fff;
  border: 1px solid #e6ecf5;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
  transition: box-shadow 0.18s ease, transform 0.18s ease;
}

.course-card:hover {
  box-shadow: 0 8px 20px rgba(47, 111, 235, 0.12);
  transform: translateY(-2px);
}

.course-card:focus-visible {
  outline: 2px solid #2f6feb;
  outline-offset: 2px;
}

.cover {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 18px 16px 16px;
  color: #fff;
}

.cover-blue { background: linear-gradient(135deg, #4a86f7, #2f6feb); }
.cover-teal { background: linear-gradient(135deg, #38b2ac, #1f9d9a); }
.cover-indigo { background: linear-gradient(135deg, #667eea, #4c5fd5); }
.cover-amber { background: linear-gradient(135deg, #f6ad55, #dd8a2b); }
.cover-rose { background: linear-gradient(135deg, #f687b3, #dd5f8e); }
.cover-slate { background: linear-gradient(135deg, #8fa3bf, #6b7f9e); }

.cover-title {
  font-size: 17px;
  font-weight: 600;
  line-height: 1.3;
}

.cover-sub {
  font-size: 12px;
  opacity: 0.9;
}

.cover-teacher {
  font-size: 12px;
  opacity: 0.85;
}

.card-body {
  padding: 14px 16px 16px;
}

.meta-line {
  font-size: 12px;
  color: #7a8699;
  margin-bottom: 12px;
}

.meta-line .dot {
  margin: 0 6px;
}

.metric-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
  margin-bottom: 12px;
}

.metric {
  display: grid;
  gap: 2px;
  text-align: center;
}

.metric b {
  font-size: 14px;
  color: #1f2d3d;
}

.metric span {
  font-size: 11px;
  color: #8f9bab;
}

.progress-line {
  height: 6px;
  border-radius: 99px;
  background: #eef3fa;
  overflow: hidden;
  margin-bottom: 10px;
}

.progress-line .bar {
  height: 100%;
  border-radius: 99px;
  background: linear-gradient(90deg, #6fa8ff, #2f6feb);
}

.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
}

.muted {
  color: #8f9bab;
}

.stat small {
  display: block;
  margin-top: 4px;
  font-size: 11px;
  color: #8f9bab;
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
  color: #2f6feb;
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
  padding: 18px 22px 20px;
  border-radius: 10px 10px 0 0;
  background: linear-gradient(180deg, #dbe9fd 0%, #eaf2ff 62%, #f5f9ff 100%);
  border: 1px solid #dbe6f5;
  border-bottom: 0;
}

.back-link {
  padding: 0 0 8px;
  border: 0;
  background: transparent;
  color: #2f6feb;
  font-size: 12px;
  cursor: pointer;
}

.back-link:hover {
  text-decoration: underline;
}

.hero-main h2 {
  margin: 0 0 6px;
  font-size: 22px;
  color: #12233d;
  letter-spacing: 0.2px;
}

.hero-sub {
  margin: 0 0 6px;
  font-size: 12px;
  color: #55647a;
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
  border: 2px solid #ffffff;
  box-shadow: 0 2px 8px rgba(47, 111, 235, 0.14);
}

.hero-badge span {
  font-size: 22px;
  font-weight: 700;
  color: #2f6feb;
}

/* ===== 标签栏 ===== */
.tabbar {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 0 14px;
  background: #fff;
  border: 1px solid #dbe6f5;
  border-bottom: 1px solid #e8eef7;
  overflow-x: auto;
}

.tab {
  position: relative;
  padding: 12px 14px;
  border: 0;
  background: transparent;
  color: #4a5a70;
  font-size: 13px;
  cursor: pointer;
  white-space: nowrap;
}

.tab:hover {
  color: #2f6feb;
}

.tab.active {
  color: #2f6feb;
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
  background: #2f6feb;
}

.tab em {
  margin-left: 4px;
  font-style: normal;
  font-size: 11px;
  padding: 0 5px;
  border-radius: 99px;
  background: #fdecec;
  color: #d64545;
}

.chipbar {
  display: flex;
  gap: 8px;
  padding: 12px 14px;
  background: #f7faff;
  border-left: 1px solid #dbe6f5;
  border-right: 1px solid #dbe6f5;
}

.chip {
  padding: 4px 12px;
  border-radius: 4px;
  border: 1px solid #dbe6f5;
  background: #fff;
  color: #55647a;
  font-size: 12px;
  cursor: pointer;
}

.chip.active {
  border-color: #2f6feb;
  color: #2f6feb;
  background: #eef4ff;
}

.chip em {
  margin-left: 4px;
  font-style: normal;
  font-size: 11px;
  color: #8f9bab;
}

.chip.active em {
  color: #2f6feb;
}

/* ===== 内容面板 ===== */
.panel {
  padding: 20px 22px 26px;
  background: #fff;
  border: 1px solid #dbe6f5;
  border-top: 0;
  border-radius: 0 0 10px 10px;
  min-height: 320px;
}

.stat-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 22px;
}

.stat {
  padding: 12px 14px;
  border-radius: 8px;
  background: #f6f9ff;
  border: 1px solid #e4ecfa;
  display: grid;
  gap: 4px;
}

.stat span {
  font-size: 12px;
  color: #7a8699;
}

.stat b {
  font-size: 20px;
  color: #12233d;
}

.stat b.primary {
  color: #2f6feb;
}

.block {
  margin-bottom: 22px;
}

.block h3,
.panel h3 {
  margin: 0 0 10px;
  font-size: 14px;
  color: #12233d;
  font-weight: 600;
}

.panel h3.gap {
  margin-top: 22px;
}

.type-block + .type-block {
  margin-top: 18px;
}

.group-title {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 0 8px;
  padding-left: 8px;
  border-left: 3px solid #2f6feb;
  font-size: 13px;
  font-weight: 600;
  color: #12233d;
}

.group-count {
  font-style: normal;
  font-size: 11px;
  line-height: 18px;
  padding: 0 6px;
  border-radius: 99px;
  background: #eef4ff;
  color: #2f6feb;
}

.chapter-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 12px;
}

.chapter-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  margin-bottom: 6px;
}

.chapter-name {
  color: #1f2d3d;
}

.chapter-meta {
  color: #8f9bab;
  font-size: 12px;
}

.chapter-score {
  margin-left: auto;
  font-weight: 600;
  color: #2f6feb;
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
  font-size: 13px;
}

.data-table th,
.data-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #eef2f8;
  text-align: left;
  vertical-align: middle;
}

.data-table th {
  font-weight: 500;
  color: #7a8699;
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
  padding: 1px 8px;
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
  background: #fdf3e2;
}

.tag.danger {
  color: #c0392b;
  background: #fdeceb;
}

.tag.info {
  color: #5a6b82;
  background: #eef2f8;
}

.empty-text {
  margin: 0;
  padding: 26px 0;
  text-align: center;
  color: #9aa6b6;
  font-size: 13px;
}

.empty-panel {
  display: grid;
  justify-items: center;
  gap: 6px;
  padding: 56px 0;
  background: #fff;
  border: 1px solid #dbe6f5;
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
  color: #2f6feb;
  font-size: 15px;
  font-weight: 600;
}

.empty-panel p {
  margin: 6px 0 0;
  color: #55647a;
  font-size: 14px;
}

.empty-panel small {
  color: #9aa6b6;
  font-size: 12px;
}

@media (max-width: 1024px) {
  .stat-strip,
  .metric-row {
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
