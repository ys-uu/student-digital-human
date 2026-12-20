<template>
  <main class="hw-workspace">
    <div class="hw-container">
      <BackLink page-title="试卷与题解" class="hw-back" :to="'/student?group=homework'" />
      <header class="card-hero">
        <div>
          <h1>试卷与题解</h1>
          <p>按课程查找试卷，查看题目和配套解析</p>
        </div>
        <Icon name="doc" class="header-icon" aria-hidden="true" />
      </header>

      <section class="hw-panel" aria-label="试卷列表">
        <el-form inline @submit.prevent="applyFilters">
          <el-form-item label="课程" for="exam-course">
            <el-select id="exam-course" v-model="filters.course_id" clearable filterable placeholder="全部课程"
                       :loading="coursesLoading" loading-text="正在加载课程…" no-data-text="暂无已加入的课程"
                       no-match-text="没有匹配的课程">
              <el-option v-for="course in courses" :key="course.course_id" :value="course.course_id"
                         :label="[course.course_name, course.class_name, course.academic_term].filter(Boolean).join(' · ')" />
            </el-select>
          </el-form-item>
          <el-form-item label="试卷类型" for="exam-type">
            <el-select id="exam-type" v-model="filters.paper_type" clearable placeholder="全部类型">
              <el-option v-for="(label, type) in examPaperTypes" :key="type" :label="label" :value="type" />
            </el-select>
          </el-form-item>
          <el-form-item label="考试年份" for="exam-year">
            <el-input id="exam-year" v-model="filters.year" type="number" min="1" max="9999" placeholder="全部年份" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" native-type="submit">筛选</el-button>
            <el-button @click="clearFilters">清除</el-button>
          </el-form-item>
        </el-form>

        <el-alert v-if="courseError" class="hw-error" :title="courseError" type="warning" :closable="false">
          <el-button text @click="loadCourses">重试加载课程</el-button>
        </el-alert>
        <p v-if="loading" role="status">正在加载试卷…</p>
        <el-alert v-else-if="error" :title="error" type="error" :closable="false" show-icon>
          <el-button text @click="loadPapers">重试</el-button>
        </el-alert>
        <el-empty v-else-if="!papers.length" :description="hasFilters ? '没有符合筛选条件的试卷' : '已加入的课程暂无发布的试卷'" />
        <template v-else>
          <el-table :data="papers" row-key="id">
            <el-table-column label="试卷" min-width="260">
              <template #default="{ row }">
                <RouterLink v-if="canView" class="hw-link"
                            :to="{ name: 'student-exam-paper', params: { paperId: row.id }, query: route.query }">
                  {{ row.paper_name }}
                </RouterLink>
                <span v-else>{{ row.paper_name }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="course_name" label="课程" min-width="160" />
            <el-table-column label="类型" width="108">
              <template #default="{ row }">{{ examPaperTypes[row.paper_type] }}</template>
            </el-table-column>
            <el-table-column label="年份" width="86">
              <template #default="{ row }">{{ row.year ?? '—' }}</template>
            </el-table-column>
            <el-table-column label="满分 / 时长" width="155">
              <template #default="{ row }">{{ row.total_score }} 分 / {{ row.duration_minutes }} 分钟</template>
            </el-table-column>
          </el-table>
          <el-pagination class="hw-pager" layout="total, prev, pager, next" :total="total" :page-size="pageSize"
                         :current-page="page" @current-change="goToPage" />
        </template>
      </section>
    </div>
  </main>
</template>

<script setup>
import Icon from '@/components/Icon.vue'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listExamCourses, listExamPapers } from '@/api/v1/examPapers'
import { applyTheme, currentTheme } from '@/config/themes'
import { useUserStore } from '@/stores/user'
import { examPaperTypes, homeworkData } from './shared'
import './workspace.css'
import BackLink from '@/components/BackLink.vue'

const route = useRoute()
const router = useRouter()
const user = useUserStore()
const canView = computed(() => user.hasPermission('exam:view'))
const page = computed(() => Number(route.query.page) || 1)
const hasFilters = computed(() => Boolean(route.query.course_id || route.query.paper_type || route.query.year))
const pageSize = 10
const filters = reactive({ course_id: '', paper_type: '', year: '' })
const courses = ref([])
const papers = ref([])
const total = ref(0)
const loading = ref(true)
const coursesLoading = ref(true)
const error = ref('')
const courseError = ref('')
let latestRequest = 0

async function loadPapers() {
  const requestId = ++latestRequest
  loading.value = true
  error.value = ''
  try {
    const data = await homeworkData(listExamPapers({
      course_id: route.query.course_id,
      paper_type: route.query.paper_type,
      year: route.query.year,
      page: page.value,
      page_size: pageSize
    }))
    if (requestId === latestRequest) {
      papers.value = data.list
      total.value = data.total
    }
  } catch (exception) {
    if (requestId === latestRequest) error.value = exception.message
  } finally {
    if (requestId === latestRequest) loading.value = false
  }
}

async function loadCourses() {
  coursesLoading.value = true
  courseError.value = ''
  try {
    courses.value = await homeworkData(listExamCourses())
  } catch (exception) {
    courseError.value = exception.message
  } finally {
    coursesLoading.value = false
  }
}

function applyFilters() {
  router.replace({ query: {
    group: route.query.group,
    course_id: filters.course_id || undefined,
    paper_type: filters.paper_type || undefined,
    year: filters.year || undefined
  } })
}

function clearFilters() {
  Object.assign(filters, { course_id: '', paper_type: '', year: '' })
  applyFilters()
}

function goToPage(nextPage) {
  router.replace({ query: { ...route.query, page: nextPage } })
}

watch(() => route.query, (query) => {
  Object.assign(filters, { course_id: query.course_id ?? '', paper_type: query.paper_type ?? '', year: query.year ?? '' })
  loadPapers()
}, { immediate: true })

onMounted(() => {
  applyTheme(currentTheme())
  loadCourses()
})
</script>

<style scoped>
.el-select { width: 210px; }
.el-input { width: 120px; }
</style>
