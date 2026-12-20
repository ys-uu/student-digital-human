<template>
  <div class="plan-page">
    <!-- 返回上级 -->
    <BackLink to="/student/plans" />

    <header class="page-header">
      <div>
        <h2>创建学习计划</h2>
        <p class="hint">选择课程与知识点，提交后按艾宾浩斯记忆曲线自动生成 6 次复习提醒。</p>
      </div>
      <el-button @click="router.back()">返回</el-button>
    </header>

    <el-row :gutter="16">
      <el-col :span="14">
        <el-card shadow="never">
          <template #header><b>计划信息</b></template>
          <el-form :model="form" label-width="110px">
            <el-form-item label="选择课程" required>
              <el-select
                v-model="form.courseId"
                filterable
                placeholder="请选择课程"
                style="width: 100%"
                :loading="coursesLoading"
                @change="onCourseChange"
              >
                <el-option-group v-if="myCourses.length" label="本班课程">
                  <el-option
                    v-for="c in myCourses"
                    :key="c.courseId"
                    :value="c.courseId"
                    :label="courseLabel(c)"
                  />
                </el-option-group>
                <el-option-group :label="myCourses.length ? '其他课程' : '全部课程'">
                  <el-option
                    v-for="c in otherCourses"
                    :key="c.courseId"
                    :value="c.courseId"
                    :label="courseLabel(c)"
                  />
                </el-option-group>
              </el-select>
            </el-form-item>
            <el-form-item label="计划标题" required>
              <el-input v-model="form.title" maxlength="100" :placeholder="titlePlaceholder" />
            </el-form-item>
            <el-form-item label="计划类型">
              <el-radio-group v-model="form.planType">
                <el-radio :value="1">预习</el-radio>
                <el-radio :value="2">复习</el-radio>
                <el-radio :value="3">备考</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item label="开始日期" required>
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
            <el-form-item label="选择知识点" required>
              <el-select
                v-model="form.kpIds"
                multiple
                filterable
                collapse-tags
                collapse-tags-tooltip
                placeholder="请选择知识点（可多选）"
                style="width: 100%"
                :loading="kpLoading"
                :disabled="!form.courseId"
              >
                <el-option
                  v-for="kp in knowledgePoints"
                  :key="kp.id"
                  :value="kp.id"
                  :label="kp.kpName"
                >
                  <span>{{ kp.kpName }}</span>
                  <el-tag v-if="kp.isKey" size="small" type="danger" style="margin-left: 6px">重点</el-tag>
                  <el-tag v-if="kp.isExamPoint" size="small" type="success" style="margin-left: 4px">考点</el-tag>
                </el-option>
              </el-select>
              <div class="kp-count">已选 {{ form.kpIds.length }} 个，将生成 {{ form.kpIds.length * 6 }} 条复习提醒</div>
            </el-form-item>
            <el-form-item label="提醒内容">
              <el-input v-model="form.remindContent" maxlength="200" placeholder="可空，默认「考点抽背」" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="submitting" @click="handleSubmit">创建计划</el-button>
              <el-button @click="resetForm">重置</el-button>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>

      <el-col :span="10">
        <el-card shadow="never">
          <template #header><b>记忆曲线阶段</b></template>
          <el-table :data="stages" size="small">
            <el-table-column prop="stage" label="阶段" width="70" />
            <el-table-column prop="label" label="提醒时间" />
          </el-table>
          <p class="hint">每个知识点生成 6 条提醒，任务项数 = 知识点数 × 6。</p>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listCourses, listKnowledgePoints } from '@/api/v1/courseGuide'
import { createMyPlan } from '@/api/v1/studyPlan'
import { listStudentClasses } from '@/api/v1/enrollment'
import BackLink from '@/components/BackLink.vue'

const route = useRoute()
const router = useRouter()

const stages = [
  { stage: 1, label: '当天' },
  { stage: 2, label: '第 1 天' },
  { stage: 3, label: '第 2 天' },
  { stage: 4, label: '第 4 天' },
  { stage: 5, label: '第 7 天' },
  { stage: 6, label: '第 15 天' }
]

/** 入口带 ?planType= 时预设计划类型：预习清单 / 复习计划 / 备考 */
const initialPlanType = [1, 2, 3].includes(Number(route.query.planType))
  ? Number(route.query.planType)
  : 2

const courses = ref([])
const coursesLoading = ref(false)
const knowledgePoints = ref([])
const kpLoading = ref(false)
const submitting = ref(false)
const classCourseIds = ref(new Set())

const myCourses = computed(() => courses.value.filter((c) => classCourseIds.value.has(c.courseId)))
const otherCourses = computed(() => courses.value.filter((c) => !classCourseIds.value.has(c.courseId)))
function courseLabel(c) {
  return `${c.courseName}（${c.academicTerm || '—'}${c.teacherName ? ' · ' + c.teacherName : ''}）`
}

function pad(n) {
  return String(n).padStart(2, '0')
}
function fmtDate(d) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

const form = reactive({
  courseId: null,
  title: '',
  planType: initialPlanType,
  startDate: fmtDate(new Date()),
  endDate: '',
  kpIds: [],
  remindContent: ''
})

const titlePlaceholder = computed(() =>
  form.planType === 1 ? '如 第3章 线性表预习' : form.planType === 3 ? '如 期末考试冲刺' : '如 高数第三章复习'
)

function resetForm() {
  form.courseId = null
  form.title = ''
  form.planType = initialPlanType
  form.startDate = fmtDate(new Date())
  form.endDate = ''
  form.kpIds = []
  form.remindContent = ''
  knowledgePoints.value = []
}

async function loadCourses() {
  coursesLoading.value = true
  try {
    const res = await listCourses({ page: 1, size: 100 })
    if (res.code === 200) {
      courses.value = res.data?.list || []
      const q = Number(route.query.courseId)
      if (q && courses.value.some((c) => c.courseId === q)) {
        form.courseId = q
        onCourseChange()
      }
    } else {
      ElMessage.error(res.msg || '加载课程失败')
    }
  } catch (e) {
    ElMessage.error('加载课程失败：' + (e.response?.data?.msg || e.message))
  } finally {
    coursesLoading.value = false
  }
}

async function loadMyClasses() {
  try {
    const res = await listStudentClasses({ page: 1, page_size: 100 })
    if (res.code === 200) {
      const ids = new Set()
      for (const row of res.data?.list || []) {
        if (row.joined) {
          for (const course of row.courses || []) {
            if (course.courseId) ids.add(course.courseId)
          }
        }
      }
      classCourseIds.value = ids
    }
  } catch (e) {
    // 班级课程加载失败时退化为展示全部课程
  }
}

async function onCourseChange() {
  form.kpIds = []
  if (!form.courseId) {
    knowledgePoints.value = []
    return
  }
  kpLoading.value = true
  try {
    const res = await listKnowledgePoints(form.courseId)
    if (res.code === 200) {
      knowledgePoints.value = res.data || []
    } else {
      ElMessage.error(res.msg || '加载知识点失败')
    }
  } catch (e) {
    ElMessage.error('加载知识点失败：' + (e.response?.data?.msg || e.message))
  } finally {
    kpLoading.value = false
  }
}

async function handleSubmit() {
  if (!form.courseId) {
    ElMessage.warning('请选择课程')
    return
  }
  if (!form.title.trim()) {
    ElMessage.warning('请填写计划标题')
    return
  }
  if (!form.startDate) {
    ElMessage.warning('请选择开始日期')
    return
  }
  if (!form.kpIds.length) {
    ElMessage.warning('请至少选择一个知识点')
    return
  }
  submitting.value = true
  try {
    const res = await createMyPlan({
      courseId: form.courseId,
      planType: form.planType,
      title: form.title.trim(),
      startDate: form.startDate,
      endDate: form.endDate || null,
      kpTasks: form.kpIds.map((kpId) => ({
        kpId,
        remindAt: null,
        remindContent: form.remindContent || null
      }))
    })
    if (res.code === 200) {
      ElMessage.success(res.data?.tip || '创建成功')
      const planId = res.data?.planId
      if (planId) {
        router.replace(`/student/plans/${planId}`)
      } else {
        router.replace('/student/plans')
      }
    } else {
      ElMessage.error(res.msg || '创建失败')
    }
  } catch (e) {
    ElMessage.error('创建失败：' + (e.response?.data?.msg || e.message))
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadCourses()
  loadMyClasses()
})
</script>

<style scoped>
.plan-page {
  padding: var(--space-4) 24px 32px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}
.page-header h2 {
  margin: 0 0 var(--space-2);
  font-size: 20px;
}
.hint {
  margin: 4px 0 var(--space-3);
  color: var(--color-muted);
  font-size: var(--text-sm);
}
.kp-count {
  margin-top: 4px;
  font-size: 12px;
  color: var(--color-muted);
}
</style>
