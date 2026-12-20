<template>
  <div class="plan-page">
    <!-- 返回上级 -->
    <BackLink to="/teacher?group=plan" />

    <header class="page-header">
      <div>
        <h2>发布学习任务</h2>
        <p class="hint">
          发布后由后端按艾宾浩斯记忆曲线自动生成 6 次复习提醒，再由定时任务扫描到期并生成通知。
        </p>
      </div>
      <el-button @click="router.push('/admin')">返回控制台</el-button>
    </header>

    <el-row :gutter="24">
      <el-col :span="13">
        <el-card shadow="never">
          <template #header><b>任务信息</b></template>
          <el-form :model="form" label-width="118px">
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
                :placeholder="isTeacher ? '仅显示你负责班级的学生' : '请选择接收任务的学生'"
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
              <p v-if="isTeacher" class="field-hint">教师仅可选择自己负责班级（班主任或任课）内的学生</p>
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
            <el-form-item v-if="form.target === 'class' && form.classId" label="发布名单">
              <el-select
                v-model="selectedStudentIds"
                multiple
                filterable
                collapse-tags
                collapse-tags-tooltip
                placeholder="该班级暂无在籍学生，无法发布"
                style="width: 100%"
                :loading="classStudentsLoading"
              >
                <el-option
                  v-for="s in classStudents"
                  :key="s.id"
                  :value="s.id"
                  :label="`${s.realName}（${s.userNo}）`"
                />
              </el-select>
              <p v-if="classStudents.length" class="field-hint">
                已选 {{ selectedStudentIds.length }} / {{ classStudents.length }} 名学生，点击学生可取消对其发布
              </p>
              <p v-else-if="!classStudentsLoading" class="field-hint">该班级暂无在籍学生，无法发布</p>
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
            <el-form-item label="关联课程">
              <el-select
                v-model="form.courseKey"
                clearable
                filterable
                :loading="kpLoading"
                placeholder="可选，选择后任务将关联到该课程"
                style="width: 100%"
              >
                <el-option
                  v-for="item in courseOptions"
                  :key="item.key"
                  :value="item.key"
                  :label="item.label"
                />
              </el-select>
              <p class="field-hint">可选择正式任课课程或自建课，选择后下方知识点只展示该课程的内容</p>
            </el-form-item>
            <el-form-item label="知识点">
              <el-select
                v-model="form.kpIds"
                multiple
                filterable
                clearable
                collapse-tags
                collapse-tags-tooltip
                :placeholder="kpLoading ? '知识点加载中…' : '可选，不选则不生成复习提醒'"
                style="width: 100%"
                :loading="kpLoading"
              >
                <el-option-group
                  v-for="group in kpGroups"
                  :key="group.label"
                  :label="group.label"
                >
                  <el-option
                    v-for="kp in group.options"
                    :key="kp.id"
                    :value="kp.id"
                    :label="`${kp.chapterNo || ''} ${kp.kpName}`.trim()"
                  />
                </el-option-group>
              </el-select>
              <p class="field-hint">下拉选择课程下的知识点，可多选，也可不选（不选则仅创建计划、不生成记忆曲线提醒）</p>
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

      <el-col :span="11">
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
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listPublishableStudents, publishStudyPlan, publishToClass } from '@/api/v1/studyPlan'
import { listTeacherClasses, listTeacherClassStudents, enrollmentError } from '@/api/v1/enrollment'
import { listKnowledgePoints, listMaintainableCourses } from '@/api/v1/knowledgePoint'
import { useUserStore } from '@/stores/user'
import BackLink from '@/components/BackLink.vue'

const router = useRouter()
const userStore = useUserStore()
const isTeacher = computed(() => userStore.roleName === 'teacher')

const submitting = ref(false)
const result = ref(null)
const students = ref([])
const studentsLoading = ref(false)
const teacherClasses = ref([])
const classesLoading = ref(false)
const classStudents = ref([])
const classStudentsLoading = ref(false)
// 发布名单：默认全班选中，点击学生即可取消对其发布
const selectedStudentIds = ref([])
// 可按课程分组选择的知识点下拉（来自知识点维护的课程与知识点）
const allKpGroups = ref([])
const kpLoading = ref(false)
// 课程下拉：key 形如 official:课程id / custom:自建课id，用于发布时关联 course_id 或 custom_course_id
const courseOptions = computed(() => allKpGroups.value.map((group) => ({ key: group.key, label: group.label })))
// 选择了课程时只展示该课程的知识点，否则展示全部可维护课程的知识点
const kpGroups = computed(() => allKpGroups.value
  .filter((group) => group.options.length && (!form.courseKey || group.key === form.courseKey)))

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
  courseKey: '',
  kpIds: [],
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
  form.courseKey = ''
  form.kpIds = []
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
      if (!students.value.some((s) => s.id === form.userId)) {
        form.userId = students.value[0]?.id ?? null
      }
      if (!students.value.length) {
        ElMessage.warning(isTeacher.value
          ? '你负责的班级中暂无学生，请先将学生加入你的班级'
          : '暂无可发布的学生账号，请先在系统中创建学生')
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

function selectDefaultClass() {
  if (form.target !== 'class' || form.classId || !teacherClasses.value.length) return
  form.classId = teacherClasses.value[0].id
  loadClassStudents(form.classId)
}

async function loadTeacherClasses() {
  if (!isTeacher.value) return
  classesLoading.value = true
  try {
    // listTeacherClasses 已解包，直接返回班级数组
    teacherClasses.value = (await listTeacherClasses()) || []
    selectDefaultClass()
  } catch (e) {
    ElMessage.error('加载班级列表失败：' + enrollmentError(e))
  } finally {
    classesLoading.value = false
  }
}

async function loadClassStudents(classId) {
  classStudents.value = []
  selectedStudentIds.value = []
  if (!classId) return
  classStudentsLoading.value = true
  try {
    // listTeacherClassStudents 已解包，直接返回学生数组
    classStudents.value = (await listTeacherClassStudents(classId)) || []
    // 默认选中全班，教师可点击学生取消
    selectedStudentIds.value = classStudents.value.map((s) => s.id)
  } catch (e) {
    ElMessage.error('加载班级学生失败：' + enrollmentError(e))
  } finally {
    classStudentsLoading.value = false
  }
}

// 切到「整个班级」时默认选中第一个负责班级并展示发布名单
watch(() => form.target, (target) => {
  if (target === 'class') selectDefaultClass()
})

// 切换关联课程后，清理不属于当前可选范围的知识点
watch(() => form.courseKey, () => {
  const allowed = new Set(kpGroups.value.flatMap((group) => group.options.map((kp) => kp.id)))
  form.kpIds = form.kpIds.filter((id) => allowed.has(id))
})

async function loadKnowledgePointOptions() {
  kpLoading.value = true
  try {
    const res = await listMaintainableCourses()
    const courses = res.code === 200 ? (res.data || []) : []
    const groups = await Promise.all(courses.map(async (course) => {
      const key = `${course.customCourse ? 'custom' : 'official'}:${course.courseId}`
      const suffix = course.customCourse ? '自建课' : (course.className || '')
      const label = suffix ? `${course.courseName}（${suffix}）` : course.courseName
      try {
        const kpRes = await listKnowledgePoints(course.courseId, {}, !!course.customCourse)
        const options = kpRes.code === 200 ? (kpRes.data || []) : []
        return { key, label, options }
      } catch (e) {
        return { key, label, options: [] }
      }
    }))
    allKpGroups.value = groups
  } catch (e) {
    ElMessage.warning('加载知识点列表失败：' + (e.response?.data?.msg || e.message))
  } finally {
    kpLoading.value = false
  }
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
  const kpIds = [...new Set(form.kpIds || [])]
  if (form.target === 'class') {
    if (!form.classId) {
      ElMessage.warning('请选择班级')
      return
    }
    if (!classStudents.value.length) {
      ElMessage.warning('该班级暂无在籍学生，无法发布')
      return
    }
    if (!selectedStudentIds.value.length) {
      ElMessage.warning('请至少保留一名学生再发布')
      return
    }
  } else if (!form.userId) {
    ElMessage.warning('请选择学生')
    return
  }

  const [courseKind, courseRawId] = String(form.courseKey || '').split(':')
  const linkedCourseId = courseKind === 'official' && courseRawId ? Number(courseRawId) : null
  const linkedCustomCourseId = courseKind === 'custom' && courseRawId ? Number(courseRawId) : null
  const body = {
    courseId: linkedCourseId,
    customCourseId: linkedCustomCourseId,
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
      ? await publishToClass(form.classId, body, selectedStudentIds.value)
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

resetForm()
onMounted(() => {
  loadStudents()
  loadTeacherClasses()
  loadKnowledgePointOptions()
})
</script>

<style scoped>
.plan-page {
  /* 内容收窄并居中：宽屏下不贴满两侧，视线集中在表单本身 */
  max-width: 1180px;
  margin: 0 auto;
  padding: var(--space-5) 32px 48px;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 24px;
  margin-bottom: var(--space-5);
}

.page-header h2 {
  margin: 0 0 var(--space-2);
  font-size: var(--text-lg);
  line-height: 1.3;
}

.hint {
  margin: 0;
  color: var(--color-muted);
  font-size: var(--text-sm);
  line-height: 1.6;
}

/* ===== 表单宽松排布 ===== */
.plan-page :deep(.el-card) {
  border-radius: 12px;
}

.plan-page :deep(.el-card__header) {
  padding: var(--space-4) 24px;
  font-size: var(--text-md);
}

.plan-page :deep(.el-card__body) {
  padding: 24px 24px var(--space-5);
}

/* 行距：从默认 18px 拉到 26px，13 个字段不再糊成一片 */
.plan-page :deep(.el-form-item) {
  margin-bottom: var(--space-5);
}

/* 标签与控件之间留出呼吸感 */
.plan-page :deep(.el-form-item__label) {
  padding-right: 16px;
  line-height: 1.5;
  color: var(--color-text-secondary);
}

/* 单选/复选框组之间也要分开 */
.plan-page :deep(.el-radio-group) {
  gap: var(--space-4);
}

/* 表单底部按钮与最后一个字段拉开距离 */
.plan-page :deep(.el-form > .el-form-item:last-child) {
  margin-top: 8px;
  margin-bottom: 0;
}

.plan-page :deep(.el-form-item:last-child .el-button) {
  min-width: 104px;
  min-height: 36px;
}

/* ===== 右侧卡片 ===== */
.side-card {
  margin-bottom: 24px;
  border-radius: 12px;
}

.side-card :deep(.el-table) {
  font-size: var(--text-sm);
}

.side-card :deep(.el-table th),
.side-card :deep(.el-table td) {
  padding: var(--space-2) 0;
}

.result-tip {
  margin: 16px 0 4px;
}

/* 字段下方的补充说明：与控件拉开 6px，行高 1.6 避免挤成两行 */
.field-hint {
  margin: var(--space-2) 0 0;
  line-height: 1.6;
  font-size: 12px;
  color: var(--color-muted);
}

.side-card .hint {
  margin-top: var(--space-3);
}

/* 窄屏：铺成一列，不做两栏挤压 */
@media (max-width: 1280px) {
  .plan-page {
    padding: var(--space-4) var(--space-4) var(--space-6);
  }
  .plan-page :deep(.el-row > .el-col) {
    width: 100%;
    max-width: 100%;
    flex: 0 0 100%;
  }
  .plan-page :deep(.el-col:first-child) {
    margin-bottom: var(--space-4);
  }
}
</style>
