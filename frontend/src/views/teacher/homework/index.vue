<template>
  <main class="hw-workspace">
    <div class="hw-container">
      <BackLink page-title="作业管理" class="hw-back" :to="'/teacher?group=hw'" />
      <header class="hw-header">
        <div class="hw-toolbar hw-between">
          <div>
            <h1>作业管理</h1>
            <p class="hw-muted">管理你发布的作业、学生提交和成绩。</p>
          </div>
          <div class="hw-toolbar">
            <RouterLink v-if="can('question:list')" class="hw-link" to="/teacher/questions">课程题库</RouterLink>
            <el-button v-if="can('homework:create')" type="primary" @click="openEditor()">发布作业</el-button>
          </div>
        </div>
      </header>

      <section class="hw-panel">
        <h2>已发布作业</h2>
        <div class="hw-toolbar" style="margin-bottom: 12px">
          <span>选择课程</span>
          <el-select v-model="course" aria-label="选择课程" style="width: min(280px, 100%)" @change="resetPage">
            <el-option label="全部课程" value="" />
            <el-option v-for="item in courses" :key="item.id" :value="item.id"
                       :label="[item.course_name, item.class_name].filter(Boolean).join(' · ')" />
          </el-select>
          <el-radio-group v-model="status" aria-label="作业完成状态" @change="resetPage">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button value="done">已完成</el-radio-button>
            <el-radio-button value="pending">未完成</el-radio-button>
          </el-radio-group>
          <span class="hw-muted">全班交齐即为已完成</span>
        </div>
        <el-alert v-if="error" class="hw-error" type="error" :title="error" :closable="false" show-icon />
        <div class="hw-scroll">
          <el-table v-loading="loading" :data="rows" row-key="homework_id" empty-text="暂无符合条件的作业">
            <el-table-column label="作业" min-width="218">
              <template #default="{ row }">
                <strong>{{ row.title }}</strong>
                <div class="hw-muted">{{ row.course.course_name }} · {{ row.homework_type === 2 ? '模拟卷' : '普通作业' }} · {{ row.question_count }} 题</div>
              </template>
            </el-table-column>
            <el-table-column label="截止时间（北京时间）" min-width="175">
              <template #default="{ row }">{{ formatTime(row.deadline) }}</template>
            </el-table-column>
            <el-table-column label="截止状态" width="98">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '进行中' : '已截止' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="submission_count" label="已提交" width="90" />
            <el-table-column label="操作" min-width="208">
              <template #default="{ row }">
                <div class="hw-toolbar">
                  <el-button v-if="can('homework:update') && can('homework:view')" size="small" @click="openEditor(row)">编辑作业</el-button>
                  <RouterLink v-if="can('homework:view')" class="hw-link" :to="{ name: 'teacher-homework-submissions', params: { homeworkId: row.homework_id } }">提交与批改</RouterLink>
                  <el-button v-if="can('homework:delete') && !row.submission_count" link type="danger" @click="archive(row)">归档</el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <el-pagination v-if="total > pageSize" class="hw-pagination" v-model:current-page="page"
                       :page-size="pageSize" :total="total" layout="prev, pager, next" @current-change="load" />
      </section>
    </div>

    <el-dialog v-model="editor" :title="editing ? '编辑作业' : '发布作业'" width="min(790px, 94vw)" destroy-on-close>
      <p v-if="editorLoading" role="status">正在加载作业与课程…</p>
      <el-alert v-else-if="editorError" :title="editorError" type="error" show-icon :closable="false" />
      <TeacherHomeworkForm v-else :detail="editing" :courses="courses" @saved="saved" @cancel="editor = false" />
    </el-dialog>
  </main>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { applyTheme, currentTheme } from '@/config/themes'
import { archiveHomework, getTeacherCourses, getTeacherHomework, listTeacherHomework } from '@/api/v1/homework'
import { formatTime, homeworkData } from '@/views/homework/shared'
import '@/views/homework/workspace.css'
import TeacherHomeworkForm from './TeacherHomeworkForm.vue'
import BackLink from '@/components/BackLink.vue'

const user = useUserStore()
const can = permission => user.hasPermission(permission)
const pageSize = 12
const route = useRoute()
const router = useRouter()
const course = ref(route.query.course || '')
const status = ref(['done', 'pending'].includes(route.query.status) ? route.query.status : 'all')
const page = ref(Math.max(1, parseInt(route.query.page, 10) || 1))

function resetPage() {
  page.value = 1
  load()
}
const rows = ref([])
const total = ref(0)
const error = ref('')
const loading = ref(true)
const editor = ref(false)
const editing = ref(null)
const courses = ref([])
const editorLoading = ref(false)
const editorError = ref('')
let editorRequest = 0
let listRequest = 0

async function load() {
  const request = ++listRequest
  router.replace({ query: {
    ...route.query, course: course.value || undefined,
    status: status.value === 'all' ? undefined : status.value,
    page: page.value > 1 ? page.value : undefined
  } })
  error.value = ''
  loading.value = true
  try {
    const data = await homeworkData(listTeacherHomework({
      page: page.value, page_size: pageSize, course_id: course.value || undefined,
      completed: status.value === 'all' ? undefined : status.value === 'done'
    }))
    if (request !== listRequest) return
    if (page.value > 1 && !data.list.length) {
      page.value = Math.max(1, Math.ceil(data.total / pageSize))
      return await load()
    }
    rows.value = data.list
    total.value = data.total
  } catch (cause) {
    if (request === listRequest) error.value = cause.message
  } finally {
    if (request === listRequest) loading.value = false
  }
}

async function openEditor(row) {
  const request = ++editorRequest
  editing.value = row ?? null
  editorError.value = ''
  editorLoading.value = true
  editor.value = true
  try {
    const [available, detail] = await Promise.all([
      homeworkData(getTeacherCourses()),
      row ? homeworkData(getTeacherHomework(row.homework_id)) : null
    ])
    if (request !== editorRequest) return
    courses.value = available
    editing.value = detail
    if (!detail && !available.some(course => course.class_name)) editorError.value = '你当前没有已配置班级的任教课程。'
  } catch (cause) {
    if (request === editorRequest) editorError.value = cause.message
  } finally {
    if (request === editorRequest) editorLoading.value = false
  }
}

async function archive(row) {
  try {
    await ElMessageBox.confirm('仅无人开始作答的作业可以归档，归档后将从作业列表隐藏。', '归档作业', { type: 'warning' })
  } catch {
    return
  }
  try {
    await homeworkData(archiveHomework(row.homework_id))
    ElMessage.success('作业已归档')
    await load()
  } catch (cause) {
    error.value = cause.message
  }
}

function saved() {
  editor.value = false
  load()
}

onMounted(() => {
  applyTheme(currentTheme())
  homeworkData(getTeacherCourses()).then(data => { courses.value = data })
    .catch(cause => { error.value = cause.message })
  load()
})
</script>
