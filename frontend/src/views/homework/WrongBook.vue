<template>
  <main class="hw-workspace">
    <div class="hw-container narrow">
      <RouterLink class="hw-back" to="/homework">← 返回作业列表</RouterLink>
      <header class="hw-header">
        <h1>错题本</h1>
        <div v-if="stats" class="hw-toolbar">
          <el-tag effect="plain">全部 {{ stats.total }} 题</el-tag>
          <el-tag type="warning" effect="plain">待掌握 {{ stats.unmastered }}</el-tag>
          <el-tag type="info" effect="plain">复习中 {{ stats.reviewing }}</el-tag>
          <el-tag type="success" effect="plain">已掌握 {{ stats.mastered }}</el-tag>
        </div>
      </header>
      <section class="hw-panel">
        <div class="hw-toolbar">
          <span id="mastery-filter">掌握状态</span>
          <el-select v-model="mastery" aria-labelledby="mastery-filter" style="width: 145px" @change="changeFilter">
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
            <el-tag :type="row.mastery_status === 2 ? 'success' : 'warning'">{{ masteryLabels[row.mastery_status] }}</el-tag>
            <span class="hw-muted">答错 {{ row.wrong_count }} 次</span>
          </div>
          <p class="hw-copy">{{ row.question_content }}</p>
          <p class="hw-copy">上次答案 · {{ row.user_answer || '—' }}</p>
          <p v-if="row.answer" class="hw-copy">参考答案 · {{ row.answer }}</p>
          <p v-if="row.analysis" class="hw-copy">解析 · {{ row.analysis }}</p>
          <div class="hw-toolbar">
            <el-button size="small" :disabled="busy || !canUpdate || row.mastery_status === 2" @click="resolve(row)">标记已掌握</el-button>
            <el-button size="small" :disabled="busy" @click="openPractice(row)">同类题练习</el-button>
          </div>
        </article>
        <el-pagination v-if="total > pageSize" class="hw-pagination" v-model:current-page="page"
                       :page-size="pageSize" :total="total" layout="prev, pager, next" @current-change="load" />
      </section>
    </div>

    <el-dialog v-model="showPractice" title="同类题练习" width="min(640px, 92vw)">
      <p v-if="practiceLoading" role="status">正在查找同类题…</p>
      <el-alert v-else-if="practiceError" :title="practiceError" type="error" show-icon :closable="false" />
      <el-empty v-else-if="!similar.length" description="暂无可练习的同类题" />
      <article v-for="question in similar" v-else :key="question.question_id" class="hw-question">
        <span class="hw-muted">{{ questionTypes[question.question_type - 1] }} · 难度 {{ question.difficulty }}</span>
        <p class="hw-copy">{{ question.content }}</p>
        <AnswerField v-model="drafts[question.question_id]" :question="question" :disabled="busy || Boolean(results[question.question_id])" />
        <p v-if="results[question.question_id]" role="status">
          {{ results[question.question_id].is_correct ? '回答正确' : '回答错误' }}
          <template v-if="results[question.question_id].analysis"> · {{ results[question.question_id].analysis }}</template>
        </p>
        <el-button v-else size="small" class="practice-submit" type="primary"
                   :disabled="!canUpdate || busy || !drafts[question.question_id]?.trim()" @click="practice(question)">提交练习</el-button>
      </article>
    </el-dialog>
  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getWrongBook, getWrongStats, getSimilarQuestions, resolveWrong, submitPractice } from '@/api/v1/homework'
import { useUserStore } from '@/stores/user'
import { applyTheme, currentTheme } from '@/config/themes'
import AnswerField from './AnswerField.vue'
import { homeworkData, questionTypes } from './shared'
import './workspace.css'

const user = useUserStore()
const canUpdate = computed(() => user.hasPermission('homework:submit'))
const masteryLabels = ['待掌握', '复习中', '已掌握']
const pageSize = 12
const page = ref(1)
const total = ref(0)
const mastery = ref('')
const rows = ref([])
const stats = ref(null)
const error = ref('')
const loading = ref(true)
const busy = ref(false)
const showPractice = ref(false)
const practiceLoading = ref(false)
const practiceError = ref('')
const active = ref(null)
const similar = ref([])
const drafts = ref({})
const results = ref({})
let listRequest = 0
let practiceRequest = 0

async function load() {
  const request = ++listRequest
  loading.value = true
  error.value = ''
  try {
    const [pageData, counts] = await Promise.all([
      homeworkData(getWrongBook({ mastery_status: mastery.value === '' ? undefined : mastery.value, page: page.value, page_size: pageSize })),
      homeworkData(getWrongStats())
    ])
    if (request !== listRequest) return
    if (page.value > 1 && !pageData.list.length) {
      page.value = Math.max(1, Math.ceil(pageData.total / pageSize))
      return await load()
    }
    rows.value = pageData.list
    total.value = pageData.total
    stats.value = counts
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

async function resolve(row) {
  busy.value = true
  try {
    await homeworkData(resolveWrong(row.id))
    await load()
  } catch (cause) {
    error.value = cause.message
  } finally {
    busy.value = false
  }
}

async function openPractice(row) {
  const request = ++practiceRequest
  active.value = row
  similar.value = []
  drafts.value = {}
  results.value = {}
  practiceError.value = ''
  practiceLoading.value = true
  showPractice.value = true
  try {
    const items = await homeworkData(getSimilarQuestions(row.id))
    if (request === practiceRequest) similar.value = items
  } catch (cause) {
    if (request === practiceRequest) practiceError.value = cause.message
  } finally {
    if (request === practiceRequest) practiceLoading.value = false
  }
}

async function practice(question) {
  busy.value = true
  try {
    results.value[question.question_id] = await homeworkData(submitPractice(active.value.id, question.question_id, {
      answer: drafts.value[question.question_id]
    }))
  } catch (cause) {
    practiceError.value = cause.message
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
.practice-submit { margin-top: 10px; }
</style>
