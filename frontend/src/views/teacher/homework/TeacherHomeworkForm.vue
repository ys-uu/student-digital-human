<template>
  <el-form label-position="top" @submit.prevent="save">
    <el-alert v-if="error" class="hw-error" type="error" :title="error" show-icon :closable="false" />
    <div class="hw-form-grid">
      <el-form-item label="作业标题" class="hw-form-full" required>
        <el-input v-model="form.title" :maxlength="100" placeholder="例如 第三章课后作业" />
      </el-form-item>
      <el-form-item label="课程与班级" required>
        <el-select v-model="form.course_id" :disabled="Boolean(detail)" placeholder="选择任教课程" @change="changeCourse">
          <el-option v-for="course in courses" :key="course.id" :label="courseLabel(course)"
                     :value="course.id" :disabled="!course.class_name" />
          <el-option v-if="detail && !courses.some(course => course.id === detail.course.id)"
                     :label="detail.course.course_name" :value="detail.course.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="类型">
        <el-select v-model="form.homework_type" :disabled="locked">
          <el-option label="普通作业" :value="1" />
          <el-option label="模拟卷" :value="2" />
        </el-select>
      </el-form-item>
      <el-form-item label="截止时间（北京时间）" required>
        <el-date-picker v-model="form.deadline" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选择截止时间" />
      </el-form-item>
      <el-form-item label="预计用时（分钟）">
        <el-input-number v-model="form.estimated_minutes" :min="1" :max="1440" :precision="0" />
      </el-form-item>
      <el-form-item label="截止规则">
        <el-switch v-model="form.allow_late" :active-value="1" :inactive-value="0" active-text="允许迟交" inactive-text="禁止迟交" />
      </el-form-item>
      <el-form-item v-if="detail" label="发布状态">
        <el-select v-model="form.status">
          <el-option label="开放（截止后按迟交规则）" :value="1" />
          <el-option label="手动截止（停止作答和提交）" :value="2" />
        </el-select>
      </el-form-item>
      <el-form-item label="作业说明" class="hw-form-full">
        <el-input v-model="form.description" type="textarea" :rows="3" :maxlength="10000" />
      </el-form-item>
    </div>

    <div class="hw-toolbar hw-between">
      <h3>已选题目</h3>
      <span class="hw-muted">{{ chosen.length }} 题 · 共 {{ maxScore }} 分</span>
    </div>
    <p v-if="locked" class="hw-muted">已有学生开始作答，题目、顺序和分值已锁定。</p>
    <div v-if="chosen.length" class="hw-scroll">
      <el-table :data="chosen" size="small" row-key="question_id">
        <el-table-column type="index" label="顺序" width="58" />
        <el-table-column prop="content" label="题干" min-width="170" show-overflow-tooltip />
        <el-table-column label="分值" width="130">
          <template #default="{ row }">
            <span v-if="locked">{{ row.score }}</span>
            <el-input-number v-else :model-value="row.score" :min="Math.min(minQuestionScore, row.score ?? minQuestionScore)"
                             :max="Math.max(maxQuestionScore, row.score ?? maxQuestionScore)" :precision="1" :step="questionScoreStep"
                             :step-strictly="(row.score ?? minQuestionScore) % questionScoreStep === 0"
                             controls-position="right" size="small" @change="setQuestionScore(row, $event)" />
          </template>
        </el-table-column>
        <el-table-column v-if="!locked" label="操作" width="142">
          <template #default="{ $index }">
            <el-button link :disabled="$index === 0" aria-label="上移题目" @click="move($index, -1)">上移</el-button>
            <el-button link :disabled="$index === chosen.length - 1" aria-label="下移题目" @click="move($index, 1)">下移</el-button>
            <el-button link type="danger" @click="chosen.splice($index, 1)">移除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <p v-else class="hw-muted">请从本课程题库选题。</p>

    <template v-if="form.course_id && !locked && canReadBank">
      <div class="hw-toolbar hw-between">
        <h3>本课程题库</h3>
        <RouterLink class="hw-link" to="/teacher/questions" target="_blank">打开题库维护</RouterLink>
      </div>
      <el-alert v-if="bankError" type="warning" :title="bankError" :closable="false" />
      <el-table v-loading="bankLoading" :data="bankRows" size="small" row-key="question_id" empty-text="该课程暂无可选题目">
        <el-table-column prop="content" label="题干" min-width="170" show-overflow-tooltip />
        <el-table-column label="题型" width="70"><template #default="{ row }">{{ questionTypes[row.question_type - 1] }}</template></el-table-column>
        <el-table-column label="操作" width="94">
          <template #default="{ row }">
            <span v-if="missingOptions(row)" class="hw-muted">缺少选项</span>
            <el-button v-else size="small" :disabled="selectedIds.has(row.question_id) || chosen.length >= 100" @click="select(row)">
              {{ selectedIds.has(row.question_id) ? '已选择' : '选题' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="bankTotal > bankSize" class="hw-pagination" v-model:current-page="bankPage"
                     :page-size="bankSize" :total="bankTotal" layout="prev, pager, next" @current-change="loadBank" />
    </template>

    <div class="hw-toolbar form-footer">
      <el-button type="primary" native-type="submit" :loading="busy">{{ detail ? '保存修改' : '发布作业' }}</el-button>
      <el-button :disabled="busy" @click="emit('cancel')">取消</el-button>
    </div>
  </el-form>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listBankQuestions, publishHomework, updateHomework } from '@/api/v1/homework'
import { useUserStore } from '@/stores/user'
import { homeworkData, questionChoices, questionTypes } from '@/views/homework/shared'

const props = defineProps({
  detail: { type: Object, default: null },
  courses: { type: Array, required: true }
})
const emit = defineEmits(['saved', 'cancel'])
const user = useUserStore()
const canReadBank = computed(() => user.hasPermission('question:list'))
const locked = computed(() => Boolean(props.detail?.questions_locked))
const detail = props.detail
const minQuestionScore = 0.5
const maxQuestionScore = 9999.5
const questionScoreStep = 0.5
const form = reactive({
  course_id: detail?.course.id ?? props.courses.find(course => course.class_name)?.id ?? '',
  title: detail?.title ?? '',
  description: detail?.description ?? '',
  deadline: detail?.deadline?.slice(0, 19) ?? new Date(Date.now() + 32 * 3600000).toISOString().slice(0, 19),
  homework_type: detail?.homework_type ?? 1,
  estimated_minutes: detail?.estimated_minutes ?? undefined,
  allow_late: detail?.allow_late ?? 0,
  status: detail?.status ?? 1
})
const chosen = ref((detail?.questions ?? []).map(row => ({
  question_id: row.question_id,
  content: row.content,
  score: row.score,
  require_guide: row.require_guide
})))
const maxScore = computed(() => Math.round(chosen.value.reduce((sum, row) => sum + (row.score || 0), 0) * 10) / 10)
const selectedIds = computed(() => new Set(chosen.value.map(row => row.question_id)))
const bankRows = ref([])
const bankSize = 8
const bankPage = ref(1)
const bankTotal = ref(0)
const bankError = ref('')
const bankLoading = ref(false)
const busy = ref(false)
const error = ref('')
let bankRequest = 0

function courseLabel(course) {
  return course.course_name + ' · ' + (course.class_name || '未配置班级')
}

async function loadBank() {
  const request = ++bankRequest
  bankError.value = ''
  bankRows.value = []
  bankLoading.value = false
  if (!form.course_id || locked.value || !canReadBank.value) return
  bankLoading.value = true
  try {
    const data = await homeworkData(listBankQuestions({ course_id: form.course_id, page: bankPage.value, page_size: bankSize }))
    if (request !== bankRequest) return
    bankRows.value = data.list
    bankTotal.value = data.total
  } catch (cause) {
    if (request === bankRequest) bankError.value = cause.message
  } finally {
    if (request === bankRequest) bankLoading.value = false
  }
}

function changeCourse() {
  chosen.value = []
  bankPage.value = 1
  bankTotal.value = 0
  loadBank()
}

function select(row) {
  if (selectedIds.value.has(row.question_id)) return
  chosen.value.push({ question_id: row.question_id, content: row.content, score: minQuestionScore, require_guide: 0 })
}

function missingOptions(question) {
  return [1, 2].includes(question.question_type) && questionChoices(question.options).length === 0
}

function setQuestionScore(row, value) {
  if (value == null) {
    row.score = null
    return
  }
  const rounded = Math.round(value / questionScoreStep) * questionScoreStep
  row.score = Math.max(minQuestionScore, Math.min(maxQuestionScore, rounded))
}

function move(index, delta) {
  const [row] = chosen.value.splice(index, 1)
  chosen.value.splice(index + delta, 0, row)
}

async function save() {
  if (busy.value) return
  error.value = ''
  if (!form.title.trim() || !form.course_id || !form.deadline || !detail && !chosen.value.length) {
    error.value = '请填写标题、课程和截止时间，并为新作业至少选择一道题。'
    return
  }
  if (!locked.value && (chosen.value.some(row => row.score == null || row.score < 0) || maxScore.value > 9999.9)) {
    error.value = '请检查题目分值，作业总分最多 9999.9 分。'
    return
  }
  busy.value = true
  try {
    const body = {
      ...form,
      title: form.title.trim(),
      class_id: detail?.course.class_id ?? props.courses.find(course => course.id === form.course_id)?.class_id,
      deadline: form.deadline + '+08:00',
      questions: locked.value ? undefined : chosen.value.map(({ question_id, score, require_guide }, index) => ({
        question_id, score, require_guide, sort_order: index + 1
      }))
    }
    await homeworkData(detail ? updateHomework(detail.id, body) : publishHomework(body))
    ElMessage.success(detail ? '已保存作业修改' : '已发布作业')
    emit('saved')
  } catch (cause) {
    error.value = cause.message
  } finally {
    busy.value = false
  }
}

onMounted(loadBank)
</script>

<style scoped>
.form-footer { justify-content: flex-end; margin-top: 18px; }
</style>
