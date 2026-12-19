<template>
  <main class="hw-workspace">
    <div class="hw-container narrow">
      <RouterLink class="es-back hw-back" to="/homework">← 返回作业列表</RouterLink>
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
            <el-tag :type="(['warning', 'info', 'success'])[row.mastery_status]">{{ masteryLabels[row.mastery_status] }}</el-tag>
            <span class="hw-muted">答错 {{ row.wrong_count }} 次</span>
          </div>
          <p class="hw-copy">{{ row.question_content }}</p>
          <p class="hw-copy">上次答案 · {{ row.user_answer || '—' }}</p>
          <p v-if="row.answer" class="hw-copy">参考答案 · {{ row.answer }}</p>
          <p v-if="row.analysis" class="hw-copy">解析 · {{ row.analysis }}</p>
          <div class="hw-toolbar">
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

  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { backToConsole } from '@/utils/consoleNav'
import { getWrongBook, getWrongStats, setWrongMastery } from '@/api/v1/homework'
import { useUserStore } from '@/stores/user'
import { applyTheme, currentTheme } from '@/config/themes'
import { homeworkData } from './shared'

// 错题本属于「作业与习题」分组：返回学生工作台并带回来源分组
const route = useRoute()
const backTarget = computed(() => backToConsole({ role: 'student', route }))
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
let listRequest = 0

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
.mastery-select { width: 130px; }
</style>
