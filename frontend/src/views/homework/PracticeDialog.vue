<template>
  <el-dialog v-model="visible" :title="similar ? '同类题练习' : '错题重做'" width="min(570px, 94vw)"
             :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving" destroy-on-close>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <p v-if="loading" role="status">正在选题…</p>
    <template v-else-if="item">
      <div class="meta">
        <el-tag>{{ questionTypes[item.question_type - 1] }}</el-tag>
        <span>{{ item.kp_name || '未标注知识点' }} · 难度 {{ item.difficulty }}/5</span>
        <strong>{{ index + 1 }} / {{ items.length }}</strong>
      </div>
      <p class="copy">{{ item.content }}</p>
      <AnswerField :key="item.question_id" v-model="answer" :question="item" :disabled="saving || !!result" />
      <div v-if="result" role="status" class="feedback">
        <el-tag :type="result.correct ? 'success' : 'warning'">{{ result.correct ? '回答正确' : '回答错误，已收录到错题本' }}</el-tag>
        <p class="copy">参考答案 · {{ result.answer }}</p>
        <p v-if="result.analysis" class="copy">解析 · {{ result.analysis }}</p>
      </div>
      <p v-else class="hint">答对会将本题标为已掌握，答错会记入错题本。练习不改变作业成绩。</p>
    </template>
    <el-empty v-else-if="!error" :description="similar ? '暂无同知识点、难度相近的可练习题' : '该题暂不可重做，请确认已交卷且题目支持自动判分'" />
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">{{ result ? '完成' : '关闭' }}</el-button>
      <el-button v-if="item && !result" type="primary" :loading="saving" :disabled="!answer.trim()" @click="submit">提交答案</el-button>
      <el-button v-if="result && index + 1 < items.length" type="primary" @click="next">下一题</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { retryQuestion, similarQuestions, submitPractice } from '@/api/v1/homework'
import AnswerField from './AnswerField.vue'
import { homeworkData, questionTypes } from './shared'

const emit = defineEmits(['saved'])
const visible = ref(false)
const similar = ref(false)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const items = ref([])
const index = ref(0)
const item = computed(() => items.value[index.value])
const answer = ref('')
const result = ref(null)
let origin
let request = 0

function next() {
  index.value++
  answer.value = ''
  result.value = null
  error.value = ''
}

async function open(row, mode) {
  const current = ++request
  origin = row.question_id
  similar.value = mode
  items.value = []
  index.value = -1
  next()
  visible.value = true
  loading.value = true
  try {
    const data = await homeworkData(mode ? similarQuestions(origin) : retryQuestion(origin))
    if (current === request) items.value = mode ? data.list : data
  } catch (cause) {
    if (current === request) error.value = cause.message
  } finally {
    if (current === request) loading.value = false
  }
}

async function submit() {
  if (saving.value || result.value || !answer.value.trim()) return
  saving.value = true
  error.value = ''
  try {
    result.value = await homeworkData(submitPractice(origin, {
      question_id: item.value.question_id, user_answer: answer.value
    }))
    emit('saved')
  } catch (cause) {
    error.value = cause.message
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
.meta { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }
.meta strong { margin-left: auto; }
.copy { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.7; }
.feedback { margin-top: 18px; padding: 14px; border-radius: 10px; background: var(--el-fill-color-light); }
.hint { color: var(--el-text-color-secondary); margin-bottom: 0; }
</style>
