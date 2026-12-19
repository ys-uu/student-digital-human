<template>
  <main class="hw-workspace">
    <div class="hw-container">
      <RouterLink class="es-back hw-back" to="/teacher?group=hw">← 返回作业管理</RouterLink>
      <header class="hw-header">
        <h1>{{ detail?.title || '提交与批改' }}</h1>
        <p v-if="detail" class="hw-muted">{{ detail.course.course_name }} · 满分 {{ detail.max_score }} · 截止 {{ formatTime(detail.deadline) }}</p>
      </header>
      <el-alert v-if="error" class="hw-error" :title="error" type="error" show-icon :closable="false" />
      <section v-if="stats" class="hw-panel">
        <h2>作业统计</h2>
        <dl class="metrics">
          <div><dt>班级提交</dt><dd>{{ stats.submitted }} / {{ stats.total }}</dd></div>
          <div><dt>均分</dt><dd>{{ stats.avg_score ?? '—' }}</dd></div>
          <div><dt>最高分</dt><dd>{{ stats.max_score ?? '—' }}</dd></div>
          <div><dt>最低分</dt><dd>{{ stats.min_score ?? '—' }}</dd></div>
        </dl>
        <div v-if="stats.top_errors.length" class="hw-toolbar">
          <span class="hw-muted">易错题</span>
          <el-tag v-for="item in stats.top_errors" :key="item.question_id" type="warning" effect="plain">
            {{ questionLabel(item.question_id) }} · 错误率 {{ item.wrong_rate }}%
          </el-tag>
        </div>
      </section>

      <section v-if="canGrade" class="hw-panel">
        <h2>学生提交</h2>
        <div class="hw-scroll">
          <el-table v-loading="loading" :data="rows" row-key="submission_id" empty-text="暂无学生提交">
            <el-table-column label="学生" min-width="110"><template #default="{ row }">{{ row.student_name || row.user_id }}</template></el-table-column>
            <el-table-column label="提交时间" min-width="160"><template #default="{ row }">{{ formatTime(row.submit_at) }}</template></el-table-column>
            <el-table-column label="提交情况" width="98"><template #default="{ row }">{{ submissionLabels[row.submit_status] }}</template></el-table-column>
            <el-table-column label="成绩" width="90"><template #default="{ row }">{{ row.total_score ?? '—' }}</template></el-table-column>
            <el-table-column label="批改状态" min-width="130">
              <template #default="{ row }"><el-tag :type="row.grade_status ? 'success' : 'warning'">{{ gradeLabels[row.grade_status] }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作" width="116">
              <template #default="{ row }"><el-button size="small" @click="openReview(row)">{{ row.grade_status ? '查看 / 批改' : '批改' }}</el-button></template>
            </el-table-column>
          </el-table>
        </div>
        <el-pagination v-if="total > pageSize" class="hw-pagination" v-model:current-page="page"
                       :page-size="pageSize" :total="total" layout="prev, pager, next" @current-change="loadRows" />
      </section>
    </div>

    <el-dialog v-model="showReview" title="批改作业" width="min(750px, 94vw)" destroy-on-close>
      <p v-if="reviewLoading" role="status">正在读取答卷…</p>
      <el-alert v-if="reviewError" class="hw-error" type="error" :title="reviewError" show-icon :closable="false" />
      <template v-if="review && !reviewLoading">
        <div class="hw-toolbar">
          <strong>{{ review.submission.student_name || review.submission.user_id }}</strong>
          <span>客观题 {{ review.submission.objective_score ?? 0 }} 分</span>
          <span>作业满分 {{ review.max_score }}</span>
        </div>
        <article v-for="(question, index) in review.questions" :key="question.question_id" class="hw-question">
          <strong>第 {{ index + 1 }} 题 · {{ questionTypes[question.question_type - 1] }} · {{ question.score }} 分</strong>
          <p class="hw-copy">{{ question.content }}</p>
          <p class="hw-copy">学生答案 · {{ question.user_answer || '未作答' }}</p>
          <p v-if="question.answer" class="hw-copy">参考答案 · {{ question.answer }}</p>
          <p v-if="question.is_correct === 3" class="hw-muted">主观题，计入下方主观题评分</p>
          <p v-else-if="question.awarded_score != null" class="hw-muted">客观题得分 {{ question.awarded_score }}</p>
        </article>
        <el-form label-position="top" @submit.prevent="saveGrade">
          <el-form-item :label="'主观题得分（最多 ' + review.subjective_max + ' 分）'">
            <el-input-number v-model="subjective" :min="0" :max="review.subjective_max" :precision="1" :step="0.5" :disabled="!review.subjective_max" />
          </el-form-item>
          <el-form-item label="教师评语">
            <el-input v-model="comment" type="textarea" :rows="3" :maxlength="10000" />
          </el-form-item>
          <el-button type="primary" native-type="submit" :loading="saving">保存批改</el-button>
        </el-form>
      </template>
    </el-dialog>
  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { applyTheme, currentTheme } from '@/config/themes'
import { getTeacherHomework, getHomeworkStats, listHomeworkSubmissions, getHomeworkReview, gradeHomework } from '@/api/v1/homework'
import { formatTime, gradeLabels, homeworkData, questionTypes, submissionLabels } from '@/views/homework/shared'
import '@/views/homework/workspace.css'

const route = useRoute()
const user = useUserStore()
const canGrade = computed(() => user.hasPermission('homework:grade'))
const homeworkId = route.params.homeworkId
const pageSize = 15
const page = ref(1)
const total = ref(0)
const rows = ref([])
const stats = ref(null)
const detail = ref(null)
const loading = ref(true)
const error = ref('')
const showReview = ref(false)
const reviewLoading = ref(false)
const reviewError = ref('')
const review = ref(null)
const subjective = ref(0)
const comment = ref('')
const saving = ref(false)
let rowsRequest = 0
let reviewRequest = 0

async function loadRows() {
  const request = ++rowsRequest
  loading.value = true
  try {
    const result = await homeworkData(listHomeworkSubmissions(homeworkId, { page: page.value, page_size: pageSize }))
    if (request !== rowsRequest) return
    rows.value = result.list
    total.value = result.total
  } catch (cause) {
    if (request === rowsRequest) error.value = cause.message
  } finally {
    if (request === rowsRequest) loading.value = false
  }
}

async function loadStats() {
  try {
    stats.value = await homeworkData(getHomeworkStats(homeworkId))
  } catch (cause) {
    error.value = cause.message
  }
}

function questionLabel(id) {
  const question = detail.value?.questions.find(row => row.question_id === id)
  return question ? '第 ' + question.sort_order + ' 题' : '题目 ' + id
}

async function openReview(row) {
  const request = ++reviewRequest
  showReview.value = true
  reviewLoading.value = true
  reviewError.value = ''
  review.value = null
  try {
    const result = await homeworkData(getHomeworkReview(row.submission_id))
    if (request !== reviewRequest) return
    review.value = result
    subjective.value = result.submission.subjective_score ?? 0
    comment.value = result.submission.teacher_comment ?? ''
  } catch (cause) {
    if (request === reviewRequest) reviewError.value = cause.message
  } finally {
    if (request === reviewRequest) reviewLoading.value = false
  }
}

async function saveGrade() {
  if (!review.value || saving.value) return
  if (subjective.value == null) {
    reviewError.value = '请填写主观题分数。'
    return
  }
  saving.value = true
  reviewError.value = ''
  try {
    await homeworkData(gradeHomework(review.value.submission.submission_id, {
      subjective_score: subjective.value,
      teacher_comment: comment.value
    }))
    ElMessage.success('批改已保存')
    showReview.value = false
    await Promise.all([loadRows(), loadStats()])
  } catch (cause) {
    reviewError.value = cause.message
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  applyTheme(currentTheme())
  const header = homeworkData(getTeacherHomework(homeworkId))
    .then(result => { detail.value = result })
    .catch(cause => { error.value = cause.message })
  await Promise.all([header, loadStats(), canGrade.value ? loadRows() : null])
})
</script>

<style scoped>
.metrics { display: grid; grid-template-columns: repeat(auto-fit, minmax(125px, 1fr)); gap: 10px; }
.metrics div { padding: 12px; border-radius: 10px; background: var(--surface-2); }
.metrics dt { color: var(--muted); font-size: 13px; }
.metrics dd { margin: 4px 0 0; font-size: 20px; font-weight: 650; }
</style>
