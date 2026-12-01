<template>
  <main class="hw-workspace">
    <div class="hw-container">
      <RouterLink class="hw-back" to="/teacher/homework">← 返回作业管理</RouterLink>
      <header class="hw-header">
        <div class="hw-toolbar hw-between">
          <div>
            <h1>课程题库</h1>
            <p class="hw-muted">录入或导入题目，用于发布课程作业。</p>
          </div>
          <div v-if="canEdit" class="hw-toolbar">
            <el-button :disabled="!courseId" @click="openImport">批量导入</el-button>
            <el-button type="primary" :disabled="!courseId" @click="openEditor()">新增题目</el-button>
          </div>
        </div>
      </header>
      <section class="hw-panel">
        <div class="hw-toolbar">
          <label id="bank-course">课程</label>
          <el-select v-model="courseId" aria-labelledby="bank-course" placeholder="选择任教课程" style="width: 220px" @change="changeCourse">
            <el-option v-for="course in courses" :key="course.id" :label="course.course_name" :value="course.id" />
          </el-select>
        </div>
        <el-alert v-if="error" class="hw-error" :title="error" type="error" show-icon :closable="false" />
        <div class="hw-scroll">
          <el-table v-loading="loading" :data="rows" row-key="question_id" empty-text="暂无题目">
            <el-table-column prop="content" label="题干" min-width="235" show-overflow-tooltip />
            <el-table-column label="类型" width="90"><template #default="{ row }">{{ questionTypes[row.question_type - 1] }}</template></el-table-column>
            <el-table-column prop="difficulty" label="难度" width="75" />
            <el-table-column label="参考答案" prop="answer" min-width="125" show-overflow-tooltip />
            <el-table-column v-if="canEdit" label="操作" min-width="148">
              <template #default="{ row }">
                <el-tag v-if="row.locked" effect="plain" type="info">已用于作业</el-tag>
                <div v-else class="hw-toolbar">
                  <el-button size="small" @click="openEditor(row)">编辑</el-button>
                  <el-button size="small" type="danger" link @click="remove(row)">移除</el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <el-pagination v-if="total > pageSize" class="hw-pagination" v-model:current-page="page"
                       :page-size="pageSize" :total="total" layout="prev, pager, next" @current-change="load" />
      </section>
    </div>

    <el-dialog v-model="showEditor" :title="editing ? '编辑题目' : '新增题目'" width="min(650px, 94vw)" destroy-on-close>
      <el-alert v-if="dialogError" class="hw-error" :title="dialogError" type="error" show-icon :closable="false" />
      <el-form label-position="top" @submit.prevent="save">
        <div class="hw-form-grid">
          <el-form-item label="题型">
            <el-select v-model="form.question_type">
              <el-option v-for="(label, index) in questionTypes" :key="index" :label="label" :value="index + 1" />
            </el-select>
          </el-form-item>
          <el-form-item label="难度">
            <el-input-number v-model="form.difficulty" :min="1" :max="5" :precision="0" />
          </el-form-item>
          <el-form-item label="题干" class="hw-form-full" required>
            <el-input v-model="form.content" type="textarea" :rows="3" :maxlength="10000" />
          </el-form-item>
          <el-form-item v-if="form.question_type <= 2" label="选项（每行一个，格式 A. 选项内容）" class="hw-form-full" required>
            <el-input v-model="optionsText" type="textarea" :rows="4" />
          </el-form-item>
          <el-form-item label="参考答案" class="hw-form-full" :required="form.question_type <= 4">
            <el-input v-model="form.answer" :placeholder="answerHint" :maxlength="10000" />
          </el-form-item>
          <el-form-item label="答案解析" class="hw-form-full">
            <el-input v-model="form.analysis" type="textarea" :rows="3" :maxlength="10000" />
          </el-form-item>
        </div>
        <el-button native-type="submit" type="primary" :loading="busy">保存题目</el-button>
      </el-form>
    </el-dialog>

    <el-dialog v-model="showImport" title="批量导入题目" width="min(690px, 94vw)" destroy-on-close>
      <p class="hw-muted">为所选课程粘贴题目 JSON 数组，每次最多 100 道。失败的题目会显示行号和原因。</p>
      <el-alert v-if="dialogError" class="hw-error" :title="dialogError" type="error" show-icon :closable="false" />
      <el-input v-model="importText" aria-label="题目 JSON" type="textarea" :rows="10" :placeholder="importExample" />
      <div class="hw-toolbar import-actions">
        <el-button type="primary" :loading="busy" @click="importQuestions">导入当前课程</el-button>
        <el-button :disabled="busy" @click="importText = importExample">填入格式示例</el-button>
      </div>
      <template v-if="importResult">
        <p role="status">成功 {{ importResult.success_count }} 条，失败 {{ importResult.fail_count }} 条</p>
        <ul><li v-for="item in importResult.errors" :key="item.row">第 {{ item.row }} 条 · {{ item.reason }}</li></ul>
      </template>
    </el-dialog>
  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { applyTheme, currentTheme } from '@/config/themes'
import { createBankQuestion, editBankQuestion, getTeacherCourses, importBankQuestions, listBankQuestions, removeBankQuestion } from '@/api/v1/homework'
import { homeworkData, questionTypes } from '@/views/homework/shared'
import '@/views/homework/workspace.css'

const user = useUserStore()
const canEdit = computed(() => user.hasPermission('question:create'))
const courseId = ref('')
const courses = ref([])
const rows = ref([])
const pageSize = 12
const page = ref(1)
const total = ref(0)
const loading = ref(true)
const error = ref('')
const showEditor = ref(false)
const showImport = ref(false)
const editing = ref(null)
const form = ref({})
const optionsText = ref('')
const importText = ref('')
const importResult = ref(null)
const dialogError = ref('')
const busy = ref(false)
const importExample = JSON.stringify([
  { question_type: 1, difficulty: 2, content: '2 + 2 等于多少？', options: { A: '3', B: '4' }, answer: 'B', analysis: '2 + 2 = 4。' },
  { question_type: 5, difficulty: 3, content: '说明你的计算思路。', answer: '可以从两个 2 相加解释。' }
], null, 2)
const answerHint = computed(() => ['例如 B', '例如 A,C', '填写 对 或 错', '多个可接受答案用 | 分隔'][form.value.question_type - 1] ?? '可填写供批改参考的答案')
let entryRequest = 0

async function load() {
  if (!courseId.value) {
    loading.value = false
    return
  }
  const request = ++entryRequest
  loading.value = true
  error.value = ''
  try {
    const data = await homeworkData(listBankQuestions({ course_id: courseId.value, page: page.value, page_size: pageSize }))
    if (request !== entryRequest) return
    if (page.value > 1 && !data.list.length) {
      page.value = Math.max(1, Math.ceil(data.total / pageSize))
      return await load()
    }
    rows.value = data.list
    total.value = data.total
  } catch (cause) {
    if (request === entryRequest) error.value = cause.message
  } finally {
    if (request === entryRequest) loading.value = false
  }
}

function changeCourse() {
  rows.value = []
  total.value = 0
  page.value = 1
  load()
}

function openEditor(row) {
  editing.value = row ?? null
  form.value = {
    question_type: row?.question_type ?? 1, difficulty: row?.difficulty ?? 3,
    content: row?.content ?? '', answer: row?.answer ?? '', analysis: row?.analysis ?? '', kp_id: row?.kp_id ?? undefined
  }
  optionsText.value = Array.isArray(row?.options)
    ? row.options.map((option, index) => String.fromCharCode(65 + index) + '. ' + (typeof option === 'string' ? option : (option.text ?? option.content ?? ''))).join('\n')
    : Object.entries(row?.options ?? {}).map(([key, value]) => key + '. ' + value).join('\n')
  dialogError.value = ''
  showEditor.value = true
}

function parseOptions() {
  const entries = optionsText.value.split(/\r?\n/).filter(line => line.trim()).map(line => {
    const match = /^([A-Z])[.、]\s*(.+)$/i.exec(line.trim())
    if (!match) throw new Error('每个选项应使用 A. 选项内容 的格式。')
    return [match[1].toUpperCase(), match[2]]
  })
  const options = Object.fromEntries(entries)
  if (entries.length < 2 || Object.keys(options).length !== entries.length) throw new Error('请填写至少两个不同字母的选项。')
  return options
}

async function save() {
  if (busy.value) return
  busy.value = true
  dialogError.value = ''
  try {
    const body = { ...form.value, options: form.value.question_type <= 2 ? parseOptions() : null }
    await homeworkData(editing.value ? editBankQuestion(editing.value.question_id, body) : createBankQuestion(courseId.value, body))
    ElMessage.success('题目已保存')
    showEditor.value = false
    await load()
  } catch (cause) {
    dialogError.value = cause.message
  } finally {
    busy.value = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm('移除后，题目将从课程题库隐藏。', '移除题目', { type: 'warning' })
  } catch {
    return
  }
  try {
    await homeworkData(removeBankQuestion(row.question_id))
    ElMessage.success('题目已移除')
    await load()
  } catch (cause) {
    error.value = cause.message
  }
}

function openImport() {
  importResult.value = null
  importText.value = ''
  dialogError.value = ''
  showImport.value = true
}

async function importQuestions() {
  if (busy.value) return
  busy.value = true
  dialogError.value = ''
  importResult.value = null
  try {
    let questions
    try {
      questions = JSON.parse(importText.value)
    } catch {
      throw new Error('请输入有效的 JSON 数组。')
    }
    if (!Array.isArray(questions) || !questions.length || questions.length > 100) throw new Error('一次可导入 1 到 100 道题。')
    importResult.value = await homeworkData(importBankQuestions({ course_id: courseId.value, questions }))
    if (importResult.value.success_count) {
      importText.value = JSON.stringify(importResult.value.errors.map(item => questions[item.row - 1]), null, 2)
      page.value = 1
      await load()
    }
  } catch (cause) {
    dialogError.value = cause.message
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  applyTheme(currentTheme())
  try {
    courses.value = await homeworkData(getTeacherCourses())
    courseId.value = courses.value[0]?.id ?? ''
    await load()
  } catch (cause) {
    error.value = cause.message
    loading.value = false
  }
})
</script>

<style scoped>
.import-actions { margin-top: 14px; }
</style>
