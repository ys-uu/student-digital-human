<template>
  <main class="homework-page">
    <div class="homework-content">
      <div class="homework-navigation">
        <BackLink class="back" :to="backToConsole({ role: 'student', route })" />
        <RouterLink v-if="canView" class="back" to="/wrongbook">错题本</RouterLink>
      </div>

      <header class="page-header">
        <div>
          <h1>作业列表</h1>
          <p>查看课程作业、提交进度和成绩</p>
        </div>
        <Icon name="task" class="header-icon" aria-hidden="true" />
      </header>

      <section class="work-panel" aria-label="学生作业">
        <div class="filters">
          <CourseFilter @change="changeCourse" />
          <label>
            截止状态
            <el-select v-model="status" style="width: 115px" @change="applyFilters">
              <el-option :value="0" label="全部" />
              <el-option :value="1" label="进行中" />
              <el-option :value="2" label="已截止" />
            </el-select>
          </label>
          <label>
            作业类型
            <el-select v-model="homeworkType" style="width: 115px" @change="applyFilters">
              <el-option :value="0" label="全部" />
              <el-option :value="1" label="普通作业" />
              <el-option :value="2" label="模拟卷" />
            </el-select>
          </label>
          <span v-if="!loading && !error" class="result-count">共 {{ total }} 份作业</span>
        </div>

        <div v-if="loading" class="message" role="status">正在加载作业…</div>
        <div v-else-if="error" class="message" role="alert">
          <p>{{ error }}</p>
          <button type="button" @click="loadHomework">重新加载</button>
        </div>
        <div v-else-if="!rows.length" class="message" role="status">当前筛选条件下暂无作业</div>
        <ul v-else class="work-list">
          <li v-for="row in rows" :key="row.homework_id" class="work-item">
            <div>
              <p class="course">{{ row.course_name }} · {{ types[row.homework_type] }}</p>
              <h2>
                <RouterLink v-if="canView" class="title-link" :to="{ name: 'student-homework-detail', params: { homeworkId: row.homework_id } }">{{ row.title }}</RouterLink>
                <template v-else>{{ row.title }}</template>
              </h2>
              <p class="details">
                {{ row.question_count }} 题
                <span v-if="row.estimated_minutes != null"> · 预计 {{ row.estimated_minutes }} 分钟</span>
              </p>
            </div>
            <div class="due">
              <span>截止时间（北京时间）</span>
              <time :datetime="row.deadline">{{ formatDeadline(row.deadline) }}</time>
            </div>
            <div class="progress">
              <span class="state" :class="{ closed: row.status === 2 }">
                {{ row.status === 2 ? '已截止' : '进行中' }}
              </span>
              <span>{{ submissionLabels[row.submission_status] ?? '未开始' }}</span>
              <strong v-if="row.total_score != null">{{ row.total_score }} 分</strong>
            </div>
          </li>
        </ul>

        <nav v-if="!loading && !error && total > pageSize" class="pagination" aria-label="作业列表分页">
          <button type="button" :disabled="page === 1" @click="goToPage(page - 1)">上一页</button>
          <span>{{ page }} / {{ pageCount }}</span>
          <button type="button" :disabled="page === pageCount" @click="goToPage(page + 1)">下一页</button>
        </nav>
      </section>
    </div>
  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { listStudentHomework } from '@/api/v1/homework'
import CourseFilter from './CourseFilter.vue'
import Icon from '@/components/Icon.vue'
import { applyTheme, currentTheme } from '@/config/themes'
import { useUserStore } from '@/stores/user'
import { backToConsole } from '@/utils/consoleNav'
import BackLink from '@/components/BackLink.vue'

const types = { 1: '普通作业', 2: '模拟卷' }
const submissionLabels = ['未开始', '作答中', '已提交', '已迟交']
const dateFormatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  month: '2-digit',
  day: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23'
})

const pageSize = 10
const courseId = ref('')
const status = ref(0)
const homeworkType = ref(0)
const page = ref(1)
const total = ref(0)
const rows = ref([])
const loading = ref(true)
const error = ref('')
const pageCount = computed(() => Math.ceil(total.value / pageSize))
const user = useUserStore()
// 「返回学生工作台」带回来源分组（作业与习题组），避免落到默认分组
const route = useRoute()
const canView = computed(() => user.hasPermission('homework:view'))
let latestRequest = 0

function formatDeadline(value) {
  return dateFormatter.format(new Date(value))
}

function changeCourse(id) {
  courseId.value = id
  applyFilters()
}

async function loadHomework() {
  const requestId = ++latestRequest
  loading.value = true
  error.value = ''
  try {
    const response = await listStudentHomework({
      course_id: courseId.value || undefined,
      status: status.value,
      homework_type: homeworkType.value || undefined,
      page: page.value,
      page_size: pageSize
    })
    if (requestId !== latestRequest) return
    if (response.code !== 200 || !response.data) {
      error.value = response.msg || '作业列表加载失败'
      return
    }
    total.value = response.data.total
    const lastPage = Math.max(1, pageCount.value)
    if (page.value > lastPage) {
      goToPage(lastPage)
      return
    }
    rows.value = response.data.list
  } catch (cause) {
    if (requestId === latestRequest) {
      error.value = cause.response?.data?.msg || '作业列表加载失败，请稍后重试'
    }
  } finally {
    if (requestId === latestRequest) loading.value = false
  }
}

function goToPage(value) {
  page.value = value
  return loadHomework()
}

function applyFilters() {
  goToPage(1)
}

onMounted(() => {
  applyTheme(currentTheme())
  loadHomework()
})
</script>

<style scoped>
.homework-page {
  box-sizing: border-box;
  min-height: 100vh;
  padding: clamp(20px, 5vw, 64px);
  background-color: var(--bg);
  background-image: var(--bg-image);
  color: var(--text);
  text-align: left;
  font-family: var(--font-head);
}

.homework-content { max-width: 980px; margin: 0 auto; }
.homework-navigation { display: flex; justify-content: space-between; gap: 12px; }
.title-link { color: inherit; text-decoration: none; }
.title-link:hover { color: var(--accent); text-decoration: underline; }
/* 返回链接统一走全局 .es-back */
.back { margin-bottom: 8px; }

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  margin: var(--space-4) 0;
  padding: clamp(18px, 4vw, 34px);
  background: var(--accent-soft);
  border-radius: var(--radius);
}

.page-header h1 { margin: 0 0 6px; color: var(--text); font: 700 clamp(26px, 5vw, 38px)/1.2 var(--font-head); letter-spacing: 0; }
.page-header p { margin: 0; font-size: 14px; color: var(--muted); }
.page-header .header-icon { width: 42px; height: 42px; color: var(--accent); flex: none; }

.work-panel {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow);
}

.filters, .work-item, .pagination { padding: 16px clamp(16px, 4vw, 28px); }
.filters, .filters label, .pagination { display: flex; align-items: center; gap: 10px; }
.filters { gap: 10px; flex-wrap: wrap; border-bottom: 1px solid var(--border); font-size: 14px; }
.result-count { margin-left: auto; color: var(--muted); }
button {
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: var(--space-2) var(--space-2);
  background: var(--surface);
  color: var(--text);
  font: inherit;
}
button { cursor: pointer; }
button:disabled { cursor: default; opacity: .55; }
.message { padding: 38px 20px; text-align: center; color: var(--muted); }
.message p { margin: 0 0 12px; }
.work-list { list-style: none; margin: 0; padding: 0; }
.work-item {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(135px, 1fr) minmax(96px, auto);
  align-items: center;
  gap: var(--space-3);
  font-size: 14px;
}
.work-item + .work-item { border-top: 1px solid var(--border); }
.work-item h2 { margin: 3px 0; color: var(--text); font: 650 17px/1.4 var(--font-head); letter-spacing: 0; overflow-wrap: anywhere; }
.course, .details { margin: 0; color: var(--muted); font-size: var(--text-xs); overflow-wrap: anywhere; }
.due, .progress { display: grid; justify-items: start; gap: 3px; }
.due span, .progress span { color: var(--muted); font-size: var(--text-xs); }
.progress .state { padding: 0 8px; border-radius: 999px; background: var(--accent-soft); color: var(--accent); }
.progress .closed { background: var(--surface-2); color: var(--muted); }
.pagination { justify-content: center; border-top: 1px solid var(--border); font-size: var(--text-sm); }

@media (max-width: 610px) {
  .work-item { grid-template-columns: 1fr 1fr; }
  .work-item > :first-child { grid-column: 1 / -1; }
  .result-count { margin-left: 0; }
}
</style>
