<template>
  <div class="course-detail">
    <header class="page-head">
      <div>
        <el-button link type="primary" @click="router.push('/teacher/custom-courses')">← 返回教学课程</el-button>
        <h2>{{ course?.courseName || '课程管理' }}</h2>
        <p class="hint">
          <template v-if="course?.courseCode">
            课程号：<b class="course-code">{{ course.courseCode }}</b>
            <el-button link type="primary" @click="copyCode(course.courseCode)">复制课程号</el-button>
            ·
          </template>
          课程归属教师，教师通过班级组织学生：学生可输入课程号或课程名称查找本课程并申请加入教学班，也可凭班级号申请加入，审批通过后即成为班级成员。
        </p>
      </div>
      <div class="head-actions">
        <el-tag v-if="course" :type="course.publishedAt ? 'success' : 'info'">
          {{ course.publishedAt ? '已发布' : '未发布' }}
        </el-tag>
        <el-button v-if="course" :type="course.publishedAt ? 'warning' : 'success'" plain
          :loading="pubSaving" @click="togglePublication">
          {{ course.publishedAt ? '下架课程' : '发布课程' }}
        </el-button>
        <el-button @click="goKnowledge">前往知识点维护</el-button>
        <el-button type="primary" plain :loading="loading" @click="loadAll">刷新</el-button>
      </div>
    </header>

    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />

    <div class="stat-row">
      <div class="stat-card">
        <span>章节数</span>
        <strong>{{ course?.chapterCount ?? chapters.length }}</strong>
      </div>
      <div class="stat-card">
        <span>知识点数</span>
        <strong>{{ course?.knowledgePointCount ?? knowledgePoints.length }}</strong>
      </div>
      <div class="stat-card">
        <span>教学班数</span>
        <strong>{{ course?.classCount ?? classes.length }}</strong>
      </div>
      <div class="stat-card">
        <span>在读学生数</span>
        <strong>{{ course?.studentCount ?? totalStudents }}</strong>
      </div>
    </div>

    <el-card shadow="never" class="card">
      <template #header>
        <div class="card-head">
          <div>
            <b>教学班级</b>
            <span class="result-summary">学生凭班级号申请加入，审批通过后进入班级</span>
          </div>
          <el-button type="primary" @click="openClassDialog">创建班级</el-button>
        </div>
      </template>
      <el-table v-loading="classLoading" :data="classes" size="small" border empty-text="暂无教学班">
        <el-table-column prop="className" label="班级名称" min-width="160" />
        <el-table-column label="班级号" width="150">
          <template #default="{ row }">
            <span class="class-code">{{ row.classCode }}</span>
            <el-button link type="primary" @click="copyCode(row.classCode)">复制</el-button>
          </template>
        </el-table-column>
        <el-table-column prop="studentCount" label="学生人数" width="100" align="center" />
        <el-table-column label="待审批" width="90" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.pendingCount > 0" type="warning">{{ row.pendingCount }}</el-tag>
            <span v-else class="muted">0</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <el-button link type="primary" @click="openStudents(row)">查看学生</el-button>
            <el-button link type="primary" @click="router.push('/teacher/join-requests')">入班审批</el-button>
          </template>
        </el-table-column>
      </el-table>
      <p v-if="!classes.length" class="empty">暂无班级，请先点击“创建班级”生成班级号，再将班级号发给学生。</p>
    </el-card>

    <el-card shadow="never" class="card">
      <template #header>
        <div class="card-head">
          <div>
            <b>课程知识点</b>
            <span class="result-summary">与知识点维护使用同一份章节与知识点数据</span>
          </div>
          <el-button type="primary" link @click="goKnowledge">去维护 / 导入知识点</el-button>
        </div>
      </template>
      <div class="kp-filter">
        <el-select v-model="kpFilter.chapterId" placeholder="全部章节" clearable style="width: 220px" @change="loadKnowledgePoints">
          <el-option
            v-for="ch in chapters"
            :key="ch.chapterId"
            :value="ch.chapterId"
            :label="`${ch.chapterNo} ${ch.chapterName}`"
          />
        </el-select>
        <el-input
          v-model="kpFilter.keyword"
          placeholder="按知识点名称或编码搜索"
          clearable
          style="width: 240px"
          @keyup.enter="loadKnowledgePoints"
          @clear="loadKnowledgePoints"
        />
        <el-button :loading="kpLoading" @click="loadKnowledgePoints">查询</el-button>
      </div>
      <el-table v-loading="kpLoading" :data="knowledgePoints" size="small" border max-height="360">
        <el-table-column prop="chapterNo" label="章节号" width="90" />
        <el-table-column prop="kpName" label="知识点名称" min-width="180" show-overflow-tooltip />
        <el-table-column prop="kpCode" label="编码" width="130" show-overflow-tooltip />
        <el-table-column label="标签" min-width="200">
          <template #default="{ row }">
            <span v-if="rowTags(row).length" class="tag-group">
              <el-tag v-for="t in rowTags(row)" :key="t.label" :type="t.type" size="small" effect="plain">
                {{ t.label }}
              </el-tag>
            </span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="importance" label="重要度" width="80" align="center" />
        <el-table-column label="掌握阈值" width="95" align="center">
          <template #default="{ row }">{{ row.masteryThreshold }}%</template>
        </el-table-column>
      </el-table>
      <p v-if="!kpLoading && !knowledgePoints.length" class="empty">
        该课程暂无知识点，请先前往“知识点维护”新增章节并导入知识点。
      </p>
    </el-card>

    <el-card shadow="never" class="card">
      <template #header>
        <div class="card-head">
          <div>
            <b>发布学习任务</b>
            <span class="result-summary">选择本课程知识点向教学班发布，自动按记忆曲线生成 6 次复习提醒</span>
          </div>
        </div>
      </template>
      <el-form label-width="90px" class="task-form">
        <el-form-item label="教学班" required>
          <el-select v-model="task.classId" placeholder="请选择教学班" style="width: 280px" :disabled="!classes.length">
            <el-option
              v-for="item in classes"
              :key="item.id"
              :label="`${item.className}（${item.studentCount} 人）`"
              :value="item.id"
            />
          </el-select>
          <span v-if="!classes.length" class="tip">请先创建班级并让学生加入</span>
        </el-form-item>
        <el-form-item label="计划类型" required>
          <el-radio-group v-model="task.planType">
            <el-radio :value="1">预习</el-radio>
            <el-radio :value="2">复习</el-radio>
            <el-radio :value="3">备考</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="任务标题" required>
          <el-input v-model="task.title" maxlength="100" placeholder="例如：软件体系结构 - 第3章复习" style="width: 420px" />
        </el-form-item>
        <el-form-item label="开始日期" required>
          <el-date-picker v-model="task.startDate" type="date" value-format="YYYY-MM-DD" placeholder="选择开始日期" />
        </el-form-item>
        <el-form-item label="结束日期">
          <el-date-picker v-model="task.endDate" type="date" value-format="YYYY-MM-DD" placeholder="可空" />
        </el-form-item>
        <el-form-item label="知识点" required>
          <el-select
            v-model="task.kpIds"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            placeholder="选择本课程知识点"
            style="width: 520px"
            :disabled="!knowledgePoints.length"
          >
            <el-option
              v-for="kp in knowledgePoints"
              :key="kp.id"
              :label="`${kp.chapterNo || ''} ${kp.kpName}`"
              :value="kp.id"
            />
          </el-select>
          <span v-if="!knowledgePoints.length" class="tip">暂无可选知识点</span>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="publishing" @click="submitTask">发布到班级</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-dialog v-model="classDialog" title="创建班级" width="460px" destroy-on-close>
      <el-alert v-if="classError" :title="classError" type="error" :closable="false" show-icon style="margin-bottom: 12px" />
      <el-form label-width="90px">
        <el-form-item label="班级名称" required>
          <el-input v-model="classForm.className" maxlength="50" placeholder="例如：软件体系结构 2024-1 班" />
        </el-form-item>
        <el-form-item label="所属学院">
          <el-select v-model="classForm.college" clearable filterable placeholder="默认沿用课程学院" style="width: 100%">
            <el-option v-for="item in colleges" :key="item" :value="item" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="classDialog = false">取消</el-button>
        <el-button type="primary" :loading="classSaving" @click="submitClass">创建并生成班级号</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="studentDialog" :title="`班级学生 · ${studentClass?.className || ''}`" width="560px" destroy-on-close>
      <el-table v-loading="studentLoading" :data="students" size="small" border empty-text="该班级暂无学生">
        <el-table-column prop="userNo" label="学号" width="140" />
        <el-table-column prop="realName" label="姓名" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  createCustomCourseClass,
  listCustomCourseClasses,
  listCustomCourses,
  setCoursePublication
} from '@/api/v1/courses'
import { enrollmentError, listColleges, listTeacherClassStudents } from '@/api/v1/enrollment'
import { listCourseChapters, listKnowledgePoints } from '@/api/v1/knowledgePoint'
import { publishToClass } from '@/api/v1/studyPlan'

const route = useRoute()
const router = useRouter()
const courseId = computed(() => Number(route.params.courseId))

const course = ref(null)
const loading = ref(false)
const pubSaving = ref(false)
const error = ref('')
const classes = ref([])
const classLoading = ref(false)
const colleges = ref([])
const chapters = ref([])
const knowledgePoints = ref([])
const kpLoading = ref(false)
const kpFilter = reactive({ chapterId: null, keyword: '' })

const classDialog = ref(false)
const classSaving = ref(false)
const classError = ref('')
const classForm = reactive({ className: '', college: '' })

const studentDialog = ref(false)
const studentLoading = ref(false)
const studentClass = ref(null)
const students = ref([])

const task = reactive({
  classId: '',
  planType: 2,
  title: '',
  startDate: '',
  endDate: '',
  kpIds: []
})
const publishing = ref(false)

const TAG_DEFS = [
  { field: 'isKey', label: '重点', type: 'danger' },
  { field: 'isHard', label: '难点', type: 'warning' },
  { field: 'isExamPoint', label: '考点', type: 'success' },
  { field: 'isErrorProne', label: '易错点', type: 'info' }
]

const totalStudents = computed(() => classes.value.reduce((sum, item) => sum + Number(item.studentCount || 0), 0))

function rowTags(row) {
  return TAG_DEFS.filter((t) => row[t.field]).map((t) => ({ label: t.label, type: t.type }))
}

function formatDate(date) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

async function loadCourse() {
  if (!courseId.value) {
    error.value = '课程参数无效'
    return
  }
  try {
    const list = await listCustomCourses()
    course.value = list.find((item) => Number(item.id) === courseId.value) || null
    if (!course.value) {
      error.value = '未找到你的自建课程'
      return
    }
    if (!task.title) task.title = `${course.value.courseName}学习任务`
  } catch (e) {
    error.value = enrollmentError(e)
  }
}

async function togglePublication() {
  if (!course.value || pubSaving.value) return
  pubSaving.value = true
  try {
    const published = !course.value.publishedAt
    const updated = await setCoursePublication(courseId.value, published)
    if (updated) Object.assign(course.value, updated)
    ElMessage.success(published ? '课程已发布，学生可在课程中心查看' : '课程已下架')
  } catch (e) {
    ElMessage.error(enrollmentError(e))
  } finally {
    pubSaving.value = false
  }
}

async function loadClasses() {
  classLoading.value = true
  try {
    classes.value = await listCustomCourseClasses(courseId.value)
  } catch (e) {
    error.value = enrollmentError(e)
  } finally {
    classLoading.value = false
  }
}

async function loadChapters() {
  try {
    const res = await listCourseChapters(courseId.value, true)
    if (res.code === 200) chapters.value = res.data || []
  } catch (e) {
    ElMessage.error('加载章节失败：' + (e.response?.data?.msg || e.message))
  }
}

async function loadKnowledgePoints() {
  kpLoading.value = true
  try {
    const params = {}
    if (kpFilter.chapterId) params.chapterId = kpFilter.chapterId
    if (kpFilter.keyword && kpFilter.keyword.trim()) params.keyword = kpFilter.keyword.trim()
    const res = await listKnowledgePoints(courseId.value, params, true)
    if (res.code === 200) {
      knowledgePoints.value = res.data || []
      // 过滤条件变化后，清理已不在列表中的已选知识点
      const ids = new Set(knowledgePoints.value.map((kp) => kp.id))
      task.kpIds = task.kpIds.filter((id) => ids.has(id))
    }
  } catch (e) {
    ElMessage.error('加载知识点失败：' + (e.response?.data?.msg || e.message))
  } finally {
    kpLoading.value = false
  }
}

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    await loadCourse()
    if (error.value) return
    await Promise.all([loadClasses(), loadChapters()])
    await loadKnowledgePoints()
  } finally {
    loading.value = false
  }
}

function goKnowledge() {
  router.push({
    path: '/teacher/knowledge-points',
    query: { courseId: courseId.value, customCourse: 1, group: 'kb' }
  })
}

async function copyCode(code) {
  try {
    await navigator.clipboard.writeText(String(code))
    ElMessage.success(`班级号 ${code} 已复制`)
  } catch (e) {
    ElMessage.info(`班级号：${code}`)
  }
}

function openClassDialog() {
  classForm.className = course.value ? `${course.value.courseName}教学班` : ''
  classForm.college = course.value?.college || ''
  classError.value = ''
  classDialog.value = true
}

async function submitClass() {
  if (classSaving.value) return
  classError.value = ''
  const className = classForm.className.trim()
  if (!className) {
    classError.value = '请填写班级名称'
    return
  }
  classSaving.value = true
  try {
    const created = await createCustomCourseClass(courseId.value, {
      className,
      college: classForm.college || null
    })
    classDialog.value = false
    ElMessage.success(`班级已创建，班级号：${created.classCode}`)
    await loadAll()
  } catch (e) {
    classError.value = enrollmentError(e)
  } finally {
    classSaving.value = false
  }
}

async function openStudents(row) {
  studentClass.value = row
  students.value = []
  studentDialog.value = true
  studentLoading.value = true
  try {
    students.value = await listTeacherClassStudents(row.id)
  } catch (e) {
    ElMessage.error(enrollmentError(e))
  } finally {
    studentLoading.value = false
  }
}

async function submitTask() {
  if (publishing.value) return
  if (!task.classId) {
    ElMessage.warning('请选择教学班')
    return
  }
  if (!task.title.trim()) {
    ElMessage.warning('请填写任务标题')
    return
  }
  if (!task.startDate) {
    ElMessage.warning('请选择开始日期')
    return
  }
  if (!task.kpIds.length) {
    ElMessage.warning('请至少选择一个知识点')
    return
  }
  publishing.value = true
  try {
    const data = {
      courseId: null,
      customCourseId: courseId.value,
      planType: task.planType,
      title: task.title.trim(),
      startDate: task.startDate,
      endDate: task.endDate || null,
      kpTasks: task.kpIds.map((kpId) => ({ kpId }))
    }
    const result = await publishToClass(task.classId, data)
    ElMessage.success(result?.tip || '学习任务已发布到班级')
    await loadAll()
  } catch (e) {
    ElMessage.error(e.response?.data?.msg || e.message || '发布失败')
  } finally {
    publishing.value = false
  }
}

onMounted(async () => {
  task.startDate = formatDate(new Date())
  listColleges().then((rows) => { colleges.value = rows }).catch(() => {})
  await loadAll()
})
</script>

<style scoped>
.course-detail {
  padding: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
}

.page-head h2 {
  margin: var(--space-2) 0 4px;
  font-size: 20px;
}

.hint,
.tip {
  font-size: var(--text-sm);
  color: var(--color-muted);
  margin: 0;
}

.tip {
  margin-left: 8px;
}

.head-actions {
  display: flex;
  gap: 8px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: var(--space-3);
}

.stat-card {
  background: var(--el-bg-color, var(--color-surface));
  border: 1px solid var(--el-border-color-lighter, var(--color-surface-3));
  border-radius: 10px;
  padding: var(--space-3) 16px;
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.stat-card span {
  font-size: var(--text-sm);
  color: var(--color-muted);
}

.stat-card strong {
  font-size: var(--text-lg);
  color: var(--color-text-strong);
}

.card {
  border-radius: 10px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
}

.result-summary {
  margin-left: var(--space-3);
  font-size: var(--text-sm);
  color: var(--color-muted);
}

.kp-filter {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: var(--space-3);
}

.tag-group {
  display: inline-flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.muted {
  color: var(--color-disabled);
}

.class-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-weight: 600;
  margin-right: var(--space-2);
}

.empty {
  text-align: center;
  color: var(--color-muted);
  font-size: var(--text-sm);
  margin: var(--space-3) 0 0;
}

.task-form {
  max-width: 760px;
}
</style>
