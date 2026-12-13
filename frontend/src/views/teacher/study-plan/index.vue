<template>
  <div class="plan-page">
    <header class="page-header">
      <div>
        <h2>发布学习任务</h2>
        <p class="hint">
          发布后由后端按艾宾浩斯记忆曲线自动生成 6 次复习提醒，再由定时任务扫描到期并生成通知。
        </p>
      </div>
      <el-button @click="router.push('/admin')">返回控制台</el-button>
    </header>

    <el-row :gutter="16">
      <el-col :span="14">
        <el-card shadow="never">
          <template #header><b>任务信息</b></template>
          <el-form :model="form" label-width="110px">
            <el-form-item label="发布对象">
              <el-radio-group v-model="form.target">
                <el-radio value="student">单个学生</el-radio>
                <el-radio v-if="isTeacher" value="class">整个班级</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item v-if="form.target === 'student'" label="学生">
              <el-select
                v-model="form.userId"
                filterable
                placeholder="请选择接收任务的学生"
                style="width: 100%"
                :loading="studentsLoading"
              >
                <el-option
                  v-for="student in students"
                  :key="student.id"
                  :value="student.id"
                  :label="`${student.realName}（${student.userNo}，ID ${student.id}）`"
                />
              </el-select>
            </el-form-item>
            <el-form-item v-if="form.target === 'class'" label="班级">
              <el-select
                v-model="form.classId"
                filterable
                placeholder="请选择班级（仅显示你负责的班级）"
                style="width: 100%"
                :loading="classesLoading"
                @change="loadClassStudents"
              >
                <el-option
                  v-for="c in teacherClasses"
                  :key="c.id"
                  :value="c.id"
                  :label="`${c.className}（${c.classCode}，${c.studentCount} 人）`"
                />
              </el-select>
            </el-form-item>
            <el-form-item v-if="form.target === 'class' && form.classId" label="班内学生">
              <div class="student-preview">
                <el-tag v-for="s in classStudents" :key="s.id" size="small" effect="plain" style="margin: 2px">
                  {{ s.realName }}（{{ s.userNo }}）
                </el-tag>
                <span v-if="!classStudents.length" class="muted">该班级暂无在籍学生，无法发布</span>
              </div>
            </el-form-item>
            <el-form-item label="计划标题">
              <el-input v-model="form.title" maxlength="100" placeholder="如 高数第三章复习" />
            </el-form-item>
            <el-form-item label="计划类型">
              <el-select v-model="form.planType" style="width: 100%">
                <el-option :value="1" label="预习" />
                <el-option :value="2" label="复习" />
                <el-option :value="3" label="备考" />
              </el-select>
            </el-form-item>
            <el-form-item label="开始日期">
              <el-date-picker
                v-model="form.startDate"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="选择开始日期"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="结束日期">
              <el-date-picker
                v-model="form.endDate"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="可不填"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="知识点ID">
              <el-input v-model="form.kpIds" placeholder="多个用逗号分隔，如 1,2,3" />
            </el-form-item>
            <el-form-item label="首次提醒">
              <el-date-picker
                v-model="form.firstRemindAt"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss"
                placeholder="默认开始日期 20:00"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="提醒内容">
              <el-input v-model="form.remindContent" maxlength="200" placeholder="可空，默认「考点抽背」" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="submitting" @click="handleSubmit">发布任务</el-button>
              <el-button @click="resetForm">重置</el-button>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>

      <el-col :span="10">
        <el-card shadow="never" class="side-card">
          <template #header><b>记忆曲线阶段</b></template>
          <el-table :data="stages" size="small">
            <el-table-column prop="stage" label="阶段" width="70" />
            <el-table-column prop="label" label="提醒时间" />
          </el-table>
          <p class="hint">每个知识点生成 6 条提醒，计划的任务项数 = 知识点数 × 6。</p>
        </el-card>

        <el-card v-if="result" shadow="never" class="side-card">
          <template #header><b>发布结果</b></template>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item v-for="item in resultDisplay" :key="item.label" :label="item.label">
              {{ item.value }}
            </el-descriptions-item>
          </el-descriptions>
          <el-alert type="success" :closable="false" class="result-tip" :title="result.tip" />
          <div class="result-actions">
            <el-button type="success" size="small" :loading="scanning" @click="handleScan">
              立即执行扫描（演示）
            </el-button>
            <el-button v-if="isAdmin" type="primary" link size="small" @click="router.push('/admin/reminder')">
              去提醒演示控制台 →
            </el-button>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listPublishableStudents, publishStudyPlan, publishToClass } from '@/api/v1/studyPlan'
import { listTeacherClasses, listTeacherClassStudents } from '@/api/v1/enrollment'
import { scanRemindersNow } from '@/api/v1/reminder'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const isAdmin = computed(() => userStore.roleName === 'admin')
const isTeacher = computed(() => userStore.roleName === 'teacher')

const submitting = ref(false)
const scanning = ref(false)
const result = ref(null)
const students = ref([])
const studentsLoading = ref(false)
const teacherClasses = ref([])
const classesLoading = ref(false)
const classStudents = ref([])

const resultDisplay = computed(() => {
  if (!result.value) return []
  const r = result.value
  const items = []
  if (r.classId != null) items.push({ label: '班级ID', value: r.classId })
  if (r.studentCount != null) items.push({ label: '发布学生数', value: r.studentCount })
  if (r.planId != null) items.push({ label: '计划ID', value: r.planId })
  items.push({ label: '知识点数', value: r.kpCount })
  if (r.reminderCountPerStudent != null) items.push({ label: '每生提醒数', value: r.reminderCountPerStudent })
  if (r.reminderCount != null) items.push({ label: '提醒条数', value: r.reminderCount })
  if (r.reminderTotal != null) items.push({ label: '提醒总条数', value: r.reminderTotal })
  return items
})

// 与后端 STAGE_OFFSET_DAYS / STAGE_LABELS 保持一致
const stages = [
  { stage: 1, label: '当天' },
  { stage: 2, label: '第 1 天' },
  { stage: 3, label: '第 2 天' },
  { stage: 4, label: '第 4 天' },
  { stage: 5, label: '第 7 天' },
  { stage: 6, label: '第 15 天' }
]

const form = reactive({
  target: 'student',
  userId: null,
  classId: null,
  title: '',
  planType: 2,
  startDate: '',
  endDate: '',
  kpIds: '1',
  firstRemindAt: '',
  remindContent: ''
})

function pad(n) {
  return String(n).padStart(2, '0')
}
function fmtDate(d) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
function fmtDateTime(d) {
  return `${fmtDate(d)}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

function resetForm() {
  const now = new Date()
  const remind = new Date(now.getTime() + 60 * 1000)
  form.target = 'student'
  form.userId = students.value[0]?.id ?? null
  form.classId = null
  classStudents.value = []
  form.title = ''
  form.planType = 2
  form.startDate = fmtDate(now)
  form.endDate = ''
  form.kpIds = '1'
  form.firstRemindAt = fmtDateTime(remind)
  form.remindContent = ''
  result.value = null
}

async function loadStudents() {
  studentsLoading.value = true
  try {
    const res = await listPublishableStudents()
    if (res.code === 200) {
      students.value = res.data || []
      if (!form.userId && students.value.length) {
        form.userId = students.value[0].id
      }
      if (!students.value.length) {
        ElMessage.warning('暂无可发布的学生账号，请先在系统中创建学生')
      }
    } else {
      ElMessage.error(res.msg || '加载学生列表失败')
    }
  } catch (e) {
    ElMessage.error('加载学生列表失败：' + (e.response?.data?.msg || e.message))
  } finally {
    studentsLoading.value = false
  }
}

async function loadTeacherClasses() {
  if (!isTeacher.value) return
  classesLoading.value = true
  try {
    const res = await listTeacherClasses()
    if (res.code === 200) {
      teacherClasses.value = res.data || []
    } else {
      ElMessage.error(res.msg || '加载班级列表失败')
    }
  } catch (e) {
    // 非教师角色不展示班级选项，静默忽略
  } finally {
    classesLoading.value = false
  }
}

async function loadClassStudents(classId) {
  classStudents.value = []
  if (!classId) return
  try {
    const res = await listTeacherClassStudents(classId)
    if (res.code === 200) {
      classStudents.value = res.data || []
    } else {
      ElMessage.error(res.msg || '加载班级学生失败')
    }
  } catch (e) {
    ElMessage.error('加载班级学生失败：' + (e.response?.data?.msg || e.message))
  }
}

function parseKpIds(text) {
  const ids = String(text || '')
    .split(/[,，\s]+/)
    .map((s) => Number(s))
    .filter((n) => Number.isInteger(n) && n > 0)
  return [...new Set(ids)]
}

async function handleSubmit() {
  if (!form.title.trim()) {
    ElMessage.warning('请填写计划标题')
    return
  }
  if (!form.startDate) {
    ElMessage.warning('请选择开始日期')
    return
  }
  const kpIds = parseKpIds(form.kpIds)
  if (!kpIds.length) {
    ElMessage.warning('请至少填写一个有效的知识点ID')
    return
  }
  if (form.target === 'class') {
    if (!form.classId) {
      ElMessage.warning('请选择班级')
      return
    }
  } else if (!form.userId) {
    ElMessage.warning('请选择学生')
    return
  }

  const body = {
    planType: form.planType,
    title: form.title.trim(),
    startDate: form.startDate,
    endDate: form.endDate || null,
    kpTasks: kpIds.map((kpId) => ({
      kpId,
      remindAt: form.firstRemindAt || null,
      remindContent: form.remindContent || null
    }))
  }

  submitting.value = true
  try {
    const res = form.target === 'class'
      ? await publishToClass(form.classId, body)
      : await publishStudyPlan(form.userId, body)
    if (res.code === 200) {
      result.value = res.data
      ElMessage.success(res.data.tip || '发布成功')
    } else {
      ElMessage.error(res.msg || '发布失败')
    }
  } catch (e) {
    ElMessage.error('发布失败：' + (e.response?.data?.msg || e.message))
  } finally {
    submitting.value = false
  }
}

async function handleScan() {
  scanning.value = true
  try {
    const res = await scanRemindersNow()
    if (res.code === 200) {
      ElMessage.success(res.data.tip || '扫描完成')
    } else {
      ElMessage.error(res.msg || '扫描失败')
    }
  } catch (e) {
    ElMessage.error('扫描失败：' + (e.response?.data?.msg || e.message))
  } finally {
    scanning.value = false
  }
}

resetForm()
onMounted(() => {
  loadStudents()
  loadTeacherClasses()
})
</script>

<style scoped>
.plan-page {
  padding: 20px 24px 32px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}
.page-header h2 {
  margin: 0 0 6px;
  font-size: 20px;
}
.hint {
  margin: 4px 0 12px;
  color: #909399;
  font-size: 13px;
}
.side-card {
  margin-bottom: 16px;
}
.result-tip {
  margin: 12px 0 4px;
}
.result-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}
.student-preview {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.muted {
  color: #909399;
  font-size: 13px;
}
</style>
