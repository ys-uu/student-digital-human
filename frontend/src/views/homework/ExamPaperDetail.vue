<template>
  <main class="hw-workspace">
    <div class="hw-container narrow">
      <BackLink page-title="试卷详情" v-if="canList" class="hw-back" :to="{ name: 'student-exam-papers', query: route.query }" />
      <BackLink page-title="试卷详情" v-else class="hw-back" :to="backToConsole({ role: 'student', route })" />
      <p v-if="loading" role="status">正在加载试卷…</p>
      <el-alert v-else-if="error" class="hw-error" :title="error" type="error" :closable="false" show-icon>
        <el-button text @click="loadPaper">重试</el-button>
      </el-alert>

      <template v-else-if="paper">
        <header class="hw-header">
          <p class="hw-muted">{{ paper.course_name }} · {{ examPaperTypes[paper.paper_type] }}<template v-if="paper.year"> · {{ paper.year }} 年</template></p>
          <h1>{{ paper.paper_name }}</h1>
          <p>{{ paper.questions.length }} 题 · {{ paper.total_score }} 分 · {{ paper.duration_minutes }} 分钟</p>
          <p v-if="paper.source_desc" class="hw-muted">来源 · {{ paper.source_desc }}</p>
          <a v-if="analysisHref" class="hw-link" :href="analysisHref" target="_blank" rel="noopener noreferrer">打开配套解析资料</a>
        </header>

        <section class="hw-panel" aria-labelledby="paper-questions">
          <h2 id="paper-questions">题目与解析</h2>
          <el-empty v-if="!paper.questions.length" description="这份试卷暂无可展示的题目" />
          <article v-for="question in paper.questions" :key="question.sort_order" class="hw-question">
            <div class="hw-toolbar">
              <strong>第 {{ question.sort_order }} 题</strong>
              <el-tag size="small" effect="plain">{{ questionTypes[question.question_type - 1] }}</el-tag>
              <span v-if="question.kp_name" class="hw-muted">考点 · {{ question.kp_name }}</span>
            </div>
            <p class="hw-copy">{{ question.content }}</p>
            <ul v-if="question.choices.length" class="choices">
              <li v-for="choice in question.choices" :key="choice.key" class="hw-copy">{{ choice.key }}. {{ choice.text }}</li>
            </ul>
            <p v-if="question.answer" class="hw-copy"><strong>参考答案</strong> · {{ question.answer }}</p>
            <p v-if="question.analysis" class="hw-copy"><strong>解析</strong> · {{ question.analysis }}</p>
            <p v-else class="hw-muted">暂无解析</p>
          </article>
        </section>
      </template>
    </div>
  </main>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getExamPaper } from '@/api/v1/examPapers'
import { applyTheme, currentTheme } from '@/config/themes'
import { useUserStore } from '@/stores/user'
import { examPaperTypes, homeworkData, questionChoices, questionTypes } from './shared'
import { backToConsole } from '@/utils/consoleNav'
import './workspace.css'
import BackLink from '@/components/BackLink.vue'

const route = useRoute()
const user = useUserStore()
const canList = computed(() => user.hasPermission('exam:list'))
const paper = ref(null)
const loading = ref(true)
const error = ref('')
let latestRequest = 0

const analysisHref = computed(() => {
  if (!paper.value?.analysis_url) return ''
  try {
    const url = new URL(paper.value.analysis_url, window.location.origin)
    return url.protocol === 'http:' || url.protocol === 'https:' ? url.href : ''
  } catch {
    return ''
  }
})

async function loadPaper() {
  const requestId = ++latestRequest
  loading.value = true
  error.value = ''
  paper.value = null
  try {
    const data = await homeworkData(getExamPaper(route.params.paperId))
    if (requestId === latestRequest) {
      data.questions = data.questions.map(question => ({ ...question, choices: questionChoices(question.options) }))
      paper.value = data
    }
  } catch (exception) {
    if (requestId === latestRequest) error.value = exception.message
  } finally {
    if (requestId === latestRequest) loading.value = false
  }
}

watch(() => route.params.paperId, loadPaper, { immediate: true })
onMounted(() => applyTheme(currentTheme()))
</script>

<style scoped>
.choices { list-style: none; margin: 0 0 12px; padding: 0; }
.choices li { margin: 4px 0; }
</style>
