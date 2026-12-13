<template>
  <EnrollmentWorkspace title="课程与班级" back="/student">
    <RecommendedCourses />
    <section class="enrollment-panel">
      <form class="enrollment-toolbar" @submit.prevent="search">
        <el-input v-model="query" aria-label="搜索课程或班级" placeholder="输入班级名称、编号或课程名"
          maxlength="100" clearable @clear="search" />
        <el-button type="primary" native-type="submit">搜索</el-button>
        <el-button :loading="loading" @click="load">刷新状态</el-button>
      </form>
      <el-alert v-if="error" class="enrollment-alert" :title="error" type="error" :closable="false" show-icon />
      <el-table v-loading="loading" :data="classes" row-key="id" empty-text="未找到班级">
        <el-table-column label="班级" min-width="145">
          <template #default="{ row }">
            <strong>{{ row.className }}</strong>
            <div>{{ row.classCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="开设课程" min-width="180">
          <template #default="{ row }">
            <div v-for="(course, index) in row.courses" :key="index">
              <el-link
                v-if="course.courseId"
                type="primary"
                :underline="false"
                @click="openCourse(course.courseId)"
              >{{ course.courseName }}</el-link>
              <template v-else>{{ course.courseName }}</template>
              {{ course.teacherName ? ` · ${course.teacherName}` : '' }}
            </div>
            <span v-if="!row.courses.length">暂无开课</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag v-if="row.joined" type="success">已加入</el-tag>
            <el-tag v-else-if="row.requestStatus === 'PENDING'" type="warning">待审批</el-tag>
            <el-tag v-else-if="row.requestStatus === 'REJECTED'" type="danger">已拒绝</el-tag>
            <span v-else>未加入</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="110">
          <template #default="{ row }">
            <el-button v-if="!row.joined && row.requestStatus !== 'PENDING' && row.openForApplications"
              link type="primary" :loading="submitting.has(row.id)" @click="apply(row)">
              {{ row.requestStatus === 'REJECTED' ? '重新申请' : '申请加入' }}
            </el-button>
            <span v-else-if="!row.joined && row.requestStatus !== 'PENDING'">暂不开放</span>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > pageSize" v-model:current-page="page" class="enrollment-pagination"
        :total="total" :page-size="pageSize" layout="prev, pager, next" @current-change="load" />
    </section>
  </EnrollmentWorkspace>
</template>

<script setup>
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import EnrollmentWorkspace from '@/components/EnrollmentWorkspace.vue'
import RecommendedCourses from './RecommendedCourses.vue'
import { enrollmentError, listStudentClasses, requestJoin } from '@/api/v1/enrollment'

const classes = ref([])
const query = ref('')
const keyword = ref('')
const error = ref('')
const loading = ref(false)
const submitting = reactive(new Set())
const total = ref(0)
const page = ref(1)
const pageSize = 20
const router = useRouter()

function openCourse(courseId) {
  router.push(`/student/course/${courseId}`)
}
let loadVersion = 0
let timer

async function load() {
  const version = ++loadVersion
  loading.value = true
  error.value = ''
  try {
    const result = await listStudentClasses({ keyword: keyword.value, page: page.value, page_size: pageSize })
    if (version !== loadVersion) return
    total.value = result.total
    const lastPage = Math.max(1, Math.ceil(result.total / pageSize))
    if (page.value > lastPage) {
      page.value = lastPage
      return load()
    }
    classes.value = result.list
  } catch (failure) {
    if (version === loadVersion) error.value = enrollmentError(failure)
  } finally {
    if (version === loadVersion) loading.value = false
  }
}

function search() {
  keyword.value = query.value.trim()
  page.value = 1
  load()
}

async function apply(row) {
  if (submitting.has(row.id)) return
  submitting.add(row.id)
  try {
    const status = await requestJoin(row.id)
    ElMessage.success(status === 'APPROVED' ? '你已加入该班级' : '申请已提交，等待老师审批')
    await load()
  } catch (failure) {
    ElMessage.error(enrollmentError(failure))
  } finally {
    submitting.delete(row.id)
  }
}

function refreshPending() {
  if (!document.hidden && !loading.value && classes.value.some((row) => row.requestStatus === 'PENDING')) load()
}

onMounted(() => {
  load()
  timer = window.setInterval(refreshPending, 30000)
  document.addEventListener('visibilitychange', refreshPending)
})
onUnmounted(() => {
  window.clearInterval(timer)
  document.removeEventListener('visibilitychange', refreshPending)
})
</script>
