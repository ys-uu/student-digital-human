<template>
  <main class="hw-workspace">
    <div class="hw-container narrow">
      <div class="hw-toolbar hw-between">
        <BackLink class="hw-back" :to="'/homework'" />
        <RouterLink class="hw-back" to="/wrongbook">错题本</RouterLink>
      </div>
      <el-alert v-if="error" class="hw-error" :title="error" type="error" show-icon :closable="false" />
      <p v-if="loading" role="status">正在加载作业…</p>

      <template v-else-if="detail">
        <header class="hw-header">
          <div class="hw-toolbar hw-between">
            <h1>{{ detail.title }}</h1>
            <el-tag :type="detail.status === 1 ? 'success' : 'info'">{{ detail.status === 1 ? '进行中' : '已截止' }}</el-tag>
          </div>
          <div class="hw-muted">
            {{ detail.course.course_name }} · {{ detail.questions.length }} 题 · 满分 {{ detail.max_score }}
            <template v-if="detail.estimated_minutes"> · 预计 {{ detail.estimated_minutes }} 分钟</template>
          </div>
          <p class="hw-muted">截止 {{ formatTime(detail.deadline) }}（北京时间） · {{ detail.allow_late ? '允许迟交' : '禁止迟交' }}</p>
          <p v-if="detail.description" class="hw-copy">{{ detail.description }}</p>
          <div v-if="detail.questions.length" class="hw-toolbar">
            <span class="hw-muted">难度分布</span>
            <el-tag v-for="(count, difficulty) in detail.analysis.difficulty_distribution" :key="difficulty" effect="plain">
              {{ difficulty }} 级 · {{ count }} 题
            </el-tag>
          </div>
        </header>

        <section v-if="completed" class="hw-panel">
          <div class="hw-toolbar hw-between">
            <h2>{{ submissionLabels[detail.submission.submit_status] }}</h2>
            <el-tag :type="detail.submission.grade_status ? 'success' : 'warning'">{{ gradeLabels[detail.submission.grade_status] }}</el-tag>
          </div>
          <p v-if="detail.submission.total_score != null" class="hw-score">{{ detail.submission.total_score }} / {{ detail.max_score }} 分</p>
          <p>客观题 {{ detail.submission.objective_score ?? '—' }} 分<template v-if="detail.submission.subjective_score != null"> · 主观题 {{ detail.submission.subjective_score }} 分</template></p>
          <p v-if="detail.submission.teacher_comment" class="hw-copy">教师评语 · {{ detail.submission.teacher_comment }}</p>
          <el-button @click="load">刷新成绩</el-button>
        </section>
        <section v-else-if="!started" class="hw-panel">
          <el-button v-if="detail.can_answer" type="primary" :loading="busy" :disabled="!canSubmit" @click="start">
            {{ detail.status === 2 ? '开始迟交作答' : '开始作答' }}
          </el-button>
          <p v-else class="hw-muted">{{ detail.questions.length ? '作答已关闭' : '本作业尚未配置题目' }}</p>
        </section>
        <el-alert v-else-if="!detail.can_answer" type="warning" title="作答已关闭，已保存的答案仍可查看" show-icon :closable="false" />

        <section v-if="detail.questions.length" class="hw-panel">
          <div class="hw-toolbar hw-between">
            <h2>{{ completed ? '答题与解析' : '作业题目' }}</h2>
            <span v-if="started && !completed" class="hw-muted">已填写 {{ answeredCount }} / {{ detail.questions.length }} 题</span>
          </div>
          <article v-for="(question, index) in detail.questions" :key="question.question_id" class="hw-question">
            <div class="hw-toolbar">
              <strong>第 {{ index + 1 }} 题</strong>
              <el-tag size="small" effect="plain">{{ questionTypes[question.question_type - 1] }}</el-tag>
              <span class="hw-muted">{{ question.score }} 分</span>
            </div>
            <p class="hw-copy">{{ question.content }}</p>
            <AnswerField v-if="!completed" v-model="drafts[question.question_id]" :question="question"
                         :disabled="!working || busy || question.is_correct != null" />
            <template v-else>
              <ul v-if="questionChoices(question.options).length">
                <li v-for="choice in questionChoices(question.options)" :key="choice.key">{{ choice.key }}. {{ choice.text }}</li>
              </ul>
              <p v-else-if="[1, 2].includes(question.question_type)" class="hw-muted">这道选择题没有配置选项。</p>
              <p class="hw-copy">你的答案 · {{ question.user_answer || '未作答' }}</p>
              <p v-if="question.answer" class="hw-copy">参考答案 · {{ question.answer }}</p>
              <p v-if="question.analysis" class="hw-copy">解析 · {{ question.analysis }}</p>
            </template>
            <p v-if="question.is_correct != null" class="hw-muted">
              {{ question.is_correct === 3 && detail.submission?.grade_status === 2 ? '已批改，计入主观题总分' : correctness[question.is_correct] }}
              <template v-if="question.awarded_score != null"> · {{ question.awarded_score }} 分</template>
            </p>
            <div v-if="working && question.is_correct == null" class="hw-toolbar question-actions">
              <el-button size="small" :disabled="busy" @click="saveDraft(question)">暂存</el-button>
            </div>
          </article>
          <el-button v-if="working" type="primary" :loading="busy" @click="confirmSubmit">提交整份作业</el-button>
        </section>
      </template>
    </div>
  </main>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { applyTheme, currentTheme } from '@/config/themes'
import { getStudentHomework, startHomework, saveHomeworkAnswer, submitHomework } from '@/api/v1/homework'
import AnswerField from './AnswerField.vue'
import { formatTime, gradeLabels, homeworkData, questionChoices, questionTypes, submissionLabels } from './shared'
import './workspace.css'
import BackLink from '@/components/BackLink.vue'

const route = useRoute()
const router = useRouter()
const user = useUserStore()
const detail = ref(null)
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const drafts = reactive({})
const correctness = ['回答错误', '回答正确', '部分正确', '待教师批改']
const canSubmit = computed(() => user.hasPermission('homework:submit'))
const started = computed(() => (detail.value?.submission?.submit_status ?? 0) >= 1)
const completed = computed(() => (detail.value?.submission?.submit_status ?? 0) >= 2)
const working = computed(() => started.value && !completed.value && detail.value?.can_answer && canSubmit.value)
const answeredCount = computed(() => detail.value?.questions.filter(question => drafts[question.question_id]?.trim()).length ?? 0)

function goBack() {
  if (window.history.state?.back) {
    router.back()
  } else {
    router.push('/homework')
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    detail.value = await homeworkData(getStudentHomework(route.params.homeworkId))
    for (const question of detail.value.questions) drafts[question.question_id] = question.user_answer ?? ''
  } catch (cause) {
    error.value = cause.message
  } finally {
    loading.value = false
  }
}

async function act(action) {
  busy.value = true
  error.value = ''
  try {
    await action()
  } catch (cause) {
    error.value = cause.message
  } finally {
    busy.value = false
  }
}

function start() {
  return act(async () => {
    detail.value.submission = await homeworkData(startHomework(detail.value.id))
  })
}

function saveDraft(question) {
  return act(async () => {
    const answer = drafts[question.question_id] ?? ''
    await homeworkData(saveHomeworkAnswer(detail.value.submission.submission_id, {
      question_id: question.question_id,
      user_answer: answer,
      is_final: 0
    }))
    question.user_answer = answer
    ElMessage.success('已暂存')
  })
}

async function confirmSubmit() {
  const unfinished = detail.value.questions.length - answeredCount.value
  const message = unfinished ? '还有 ' + unfinished + ' 道题未填，是否仍要交卷？' : '交卷后将不能修改答案。'
  try {
    await ElMessageBox.confirm(message, '提交整份作业', { type: 'warning' })
  } catch {
    return
  }
  await act(async () => {
    const answers = detail.value.questions.filter(q => q.is_correct == null && (drafts[q.question_id] ?? '') !== (q.user_answer ?? ''))
      .map(q => ({ question_id: q.question_id, user_answer: drafts[q.question_id] ?? '' }))
    await homeworkData(submitHomework(detail.value.submission.submission_id, { answers }))
    ElMessage.success('作业已提交')
    await load()
  })
}

onMounted(() => {
  applyTheme(currentTheme())
  load()
})
</script>

<style scoped>
.question-actions { margin-top: 12px; }
</style>
