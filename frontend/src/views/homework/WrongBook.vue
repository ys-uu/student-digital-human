<template>
  <main class="hw-workspace">
    <div class="hw-container">
      <BackLink page-title="错题本" class="hw-back" :to="'/student?group=homework'" />
      <header class="card-hero">
        <div>
          <h1>错题本</h1>
          <p>查看错答与解析，重做错题并记录掌握情况</p>
        </div>
        <Icon name="book" class="header-icon" aria-hidden="true" />
      </header>
      <section class="hw-panel wrong-list">
        <div v-if="stats" class="hw-toolbar">
          <el-tag effect="plain">全部 {{ stats.total }} 题</el-tag>
          <el-tag type="warning" effect="plain">待掌握 {{ stats.unmastered }}</el-tag>
          <el-tag type="info" effect="plain">复习中 {{ stats.reviewing }}</el-tag>
          <el-tag type="success" effect="plain">已掌握 {{ stats.mastered }}</el-tag>
        </div>

        <div class="hw-toolbar">
          <CourseFilter @change="changeCourse" />
          <span id="topic-filter">知识点</span>
          <el-select v-model="kp" placeholder="全部知识点" aria-labelledby="topic-filter" filterable style="width: min(100%, 285px)" @change="changeFilter">
            <el-option label="全部知识点" value="" />
            <el-option v-for="topic in visibleTopics" :key="topic.id" :label="topic.label" :value="topic.id" />
          </el-select>
          <span id="mastery-filter">掌握状态</span>
          <el-select v-model="mastery" placeholder="全部" aria-labelledby="mastery-filter" style="width: 145px" @change="changeFilter">
            <el-option label="全部" value="" />
            <el-option v-for="(label, index) in masteryLabels" :key="index" :label="label" :value="index" />
          </el-select>
        </div>
        <el-alert v-if="error" class="hw-error" :title="error" type="error" show-icon :closable="false" />
        <p v-if="loading" role="status">正在加载错题…</p>
        <el-empty v-else-if="!rows.length" description="暂无错题" />
        <article v-for="row in rows" v-else :key="row.id" class="hw-question">
          <div class="hw-toolbar">
            <strong>{{ row.course_name }}<template v-if="row.kp_name"> · {{ row.kp_name }}</template></strong>
            <el-tag :type="(['warning', 'info', 'success'])[row.mastery_status]">{{ masteryLabels[row.mastery_status] }}</el-tag>
            <span class="hw-muted">答错 {{ row.wrong_count }} 次</span>
          </div>
          <p class="hw-copy">{{ row.question_content }}</p>
          <ol v-if="row.choices.length" class="choices" aria-label="题目选项">
            <li v-for="choice in row.choices" :key="choice.key">
              <strong>{{ choice.key }}.</strong> <span>{{ choice.text }}</span>
            </li>
          </ol>
          <p v-else-if="[1, 2].includes(row.question_type)" class="hw-muted">该题暂无选项</p>
          <details>
            <summary>查看上次错答与解析</summary>
            <p class="hw-copy">上次错答 · {{ row.user_answer || '—' }}</p>
            <p v-if="row.answer" class="hw-copy">参考答案 · {{ row.answer }}</p>
            <p v-if="row.analysis" class="hw-copy">解析 · {{ row.analysis }}</p>
          </details>
          <div class="hw-toolbar">
            <el-button type="primary" :disabled="busy || !canUpdate" @click="practice.open(row)">重做</el-button>
            <el-select :model-value="row.mastery_status" aria-label="设置错题复习状态" size="small"
                       :disabled="busy || !canUpdate" class="mastery-select" @change="changeMastery(row, $event)">
              <el-option v-for="(label, index) in masteryLabels" :key="index" :label="label" :value="index" />
            </el-select>
          </div>
        </article>
        <el-pagination v-if="total > pageSize" class="hw-pagination" v-model:current-page="page"
                       :page-size="pageSize" :total="total" layout="prev, pager, next" @current-change="load" />
      </section>
    </div>

    <PracticeDialog ref="practice" @saved="load" />
  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import CourseFilter from './CourseFilter.vue'
import Icon from '@/components/Icon.vue'
import PracticeDialog from './PracticeDialog.vue'
import { getWrongTopics, getWrongBook, getWrongStats, setWrongMastery } from '@/api/v1/homework'
import { useUserStore } from '@/stores/user'
import { applyTheme, currentTheme } from '@/config/themes'
import { homeworkData, questionChoices } from './shared'

import './workspace.css'
import BackLink from '@/components/BackLink.vue'

const user = useUserStore()
const canUpdate = computed(() => user.hasPermission('homework:submit'))
const masteryLabels = ['待掌握', '复习中', '已掌握']
const pageSize = 12
const page = ref(1)
const total = ref(0)
const practice = ref(null)
const kp = ref('')
const topics = ref([])
const courseId = ref('')
const courseName = ref('')
const visibleTopics = computed(() => courseName.value
  ? topics.value.filter(topic => topic.label.startsWith(courseName.value + ' · '))
  : topics.value)

function changeCourse(id, name) {
  courseId.value = id
  courseName.value = name
  kp.value = ''
  changeFilter()
}
const mastery = ref('')
const rows = ref([])
const stats = ref(null)
const error = ref('')
const loading = ref(true)
const busy = ref(false)
let listRequest = 0

async function load() {
  const request = ++listRequest
  loading.value = true
  error.value = ''
  try {
    const filters = { course_id: courseId.value || undefined, kp_id: kp.value || undefined }
    const [pageData, counts, choices] = await Promise.all([
      homeworkData(getWrongBook({ ...filters, mastery_status: mastery.value === '' ? undefined : mastery.value, page: page.value, page_size: pageSize })),
      homeworkData(getWrongStats(filters)),
      homeworkData(getWrongTopics())
    ])
    if (request !== listRequest) return
    if (page.value > 1 && !pageData.list.length) {
      page.value = Math.max(1, Math.ceil(pageData.total / pageSize))
      return await load()
    }
    rows.value = pageData.list.map(row => ({ ...row, choices: questionChoices(row.options) }))
    total.value = pageData.total
    stats.value = counts
    topics.value = choices
  } catch (cause) {
    if (request === listRequest) error.value = cause.message
  } finally {
    if (request === listRequest) loading.value = false
  }
}

function changeFilter() {
  page.value = 1
  load()
}

async function changeMastery(row, status) {
  busy.value = true
  try {
    await homeworkData(setWrongMastery(row.id, status))
    await load()
  } catch (cause) {
    error.value = cause.message
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  applyTheme(currentTheme())
  load()
})
</script>

<style scoped>
.wrong-list { padding-block: 16px; }
.wrong-list > .hw-toolbar + .hw-toolbar { margin-top: 14px; }
.hw-question strong { font-size: 16px; }
.choices {
  display: grid;
  gap: 6px;
  list-style: none;
  margin: 0 0 12px;
  padding: 0;
}
.choices li { display: flex; gap: 8px; line-height: 1.6; }
.choices li strong { font-size: inherit; color: var(--color-text-secondary); }
.choices span { white-space: pre-wrap; overflow-wrap: anywhere; }
details { margin: 8px 0 14px; }
summary { cursor: pointer; color: var(--muted); }
.mastery-select { width: 130px; }
</style>
