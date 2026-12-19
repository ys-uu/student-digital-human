<template>
  <!-- back：从工作台某个分组点进来时回到该分组，直接访问 /courses 则回工作台默认页 -->
  <EnrollmentWorkspace title="课程与班级" :back="backTarget">
    <el-tabs v-model="section">
      <el-tab-pane label="课程中心" name="courses" />
      <el-tab-pane label="班级与入班申请" name="classes" />
    </el-tabs>
    <div v-if="section === 'courses'">
      <section class="enrollment-panel discover-panel">
        <div class="discover-head">
          <div>
            <h3>查找教师课程</h3>
            <p class="discover-sub">输入教师提供的课程号，或输入课程名称查找对应课程与教学班</p>
          </div>
          <form class="enrollment-toolbar" @submit.prevent="searchCustomCourses">
            <el-input v-model="courseKeyword" aria-label="课程名称或课程号" placeholder="输入课程名称或课程号"
              maxlength="100" clearable style="max-width:260px" @clear="clearCourseSearch" />
            <el-button type="primary" native-type="submit" :loading="courseSearching">查找课程</el-button>
          </form>
        </div>
        <el-alert v-if="courseError" class="enrollment-alert" :title="courseError" type="error"
          :closable="false" show-icon />
        <div v-if="searchedCourses" v-loading="courseSearching" class="discover-list">
          <el-empty v-if="!discoveredCourses.length && !courseSearching" description="没有找到匹配的教师课程" />
          <article v-for="course in discoveredCourses" :key="course.courseId" class="discover-card">
            <header>
              <strong>{{ course.courseName }}</strong>
              <el-tag type="info">课程号 {{ course.courseCode }}</el-tag>
            </header>
            <small>{{ [course.teacherName, course.college,
              course.credit != null ? course.credit + ' 学分' : ''].filter(Boolean).join(' · ') }}</small>
            <p v-if="course.intro" class="discover-intro">{{ course.intro }}</p>
            <div v-if="course.classes && course.classes.length" class="discover-classes">
              <div v-for="cls in course.classes" :key="cls.id" class="discover-class">
                <span>
                  <b>{{ cls.className }}</b>
                  <em v-if="cls.college"> · {{ cls.college }}</em>
                </span>
                <el-tag v-if="cls.joined" type="success">已加入</el-tag>
                <el-tag v-else-if="cls.requestStatus === 'PENDING'" type="warning">待审批</el-tag>
                <template v-else>
                  <el-tag v-if="cls.requestStatus === 'REJECTED'" type="danger">已拒绝</el-tag>
                  <el-button v-if="cls.openForApplications" link type="primary" :loading="submitting.has(cls.id)"
                    @click="apply(cls)">{{ cls.requestStatus === 'REJECTED' ? '重新申请' : '申请加入' }}</el-button>
                  <span v-else class="discover-closed">暂不开放</span>
                </template>
              </div>
            </div>
            <p v-else class="discover-empty">该课程暂无可加入的教学班，请联系任课教师创建班级</p>
          </article>
        </div>
      </section>
      <RecommendedCourses />
    </div>
    <section v-else class="enrollment-panel">
      <form class="enrollment-toolbar join-code-bar" @submit.prevent="joinByCode">
        <el-input v-model="codeInput" aria-label="班级号" placeholder="输入老师提供的班级号申请加入"
          maxlength="32" clearable style="max-width:260px" />
        <el-button type="primary" native-type="submit" :loading="joining">凭班级号加入</el-button>
      </form>
      <el-radio-group v-model="scope" class="scope" aria-label="入班状态" @change="search">
        <el-radio-button value="ALL">全部</el-radio-button>
        <el-radio-button value="JOINED">已加入</el-radio-button>
        <el-radio-button value="AVAILABLE">可申请</el-radio-button>
        <el-radio-button value="PENDING">待审批</el-radio-button>
      </el-radio-group>
      <form class="enrollment-toolbar" @submit.prevent="search">
        <el-select v-model="college" clearable filterable aria-label="按学院筛选" placeholder="全部学院"
          style="max-width:190px" @change="search">
          <el-option v-for="item in colleges" :key="item" :value="item" />
        </el-select>
        <el-input v-model="query" aria-label="搜索课程或班级" placeholder="输入班级名称、编号或课程名"
          maxlength="100" clearable @clear="search" />
        <el-button type="primary" native-type="submit">搜索</el-button>
        <el-button :loading="loading" @click="load">刷新状态</el-button>
      </form>
      <el-alert v-if="error" class="enrollment-alert" :title="error" type="error" :closable="false" show-icon />
      <div v-loading="loading" class="class-grid">
        <el-empty v-if="!classes.length && !loading" description="没有符合条件的班级" />
        <article v-for="row in classes" :key="row.id">
          <header>
            <strong>{{ row.className }}</strong>
            <el-tag v-if="row.joined" type="success">已加入</el-tag>
            <el-tag v-else-if="row.requestStatus === 'PENDING'" type="warning">待审批</el-tag>
            <el-tag v-else-if="row.requestStatus === 'REJECTED'" type="danger">已拒绝</el-tag>
            <span v-else>未加入</span>
          </header>
          <small>{{ [row.college, row.classCode].filter(Boolean).join(' · ') }}</small>
          <div v-for="(course, index) in row.courses" :key="index" class="lesson">
            <el-link v-if="course.courseId" type="primary" :underline="false" @click="openCourse(course.courseId)">{{ course.courseName }}</el-link>
            <b v-else>{{ course.courseName }}</b>
            <small>{{ [course.teacherName || '教师待定', course.college, course.academicTerm,
              course.credit != null ? course.credit + ' 学分' : ''].filter(Boolean).join(' · ') }}</small>
          </div>
          <p v-if="!row.courses.length">暂无开课</p>
          <footer>
            <el-button v-if="!row.joined && row.requestStatus !== 'PENDING' && row.openForApplications"
              link type="primary" :loading="submitting.has(row.id)" @click="apply(row)">
              {{ row.requestStatus === 'REJECTED' ? '重新申请' : '申请加入' }}
            </el-button>
            <span v-else-if="!row.joined && row.requestStatus !== 'PENDING'">暂不开放</span>
          </footer>
        </article>
      </div>
      <el-pagination v-if="total > pageSize" v-model:current-page="page" class="enrollment-pagination"
        :total="total" :page-size="pageSize" layout="prev, pager, next" @current-change="load" />
    </section>
  </EnrollmentWorkspace>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import EnrollmentWorkspace from '@/components/EnrollmentWorkspace.vue'
import RecommendedCourses from './RecommendedCourses.vue'
import { studentCoursesBack } from '@/utils/consoleNav'
import { enrollmentError, joinClassByCode, listColleges, listStudentClasses, requestJoin } from '@/api/v1/enrollment'
import { discoverCustomCourses } from '@/api/v1/courses'
import { useUserStore } from '@/stores/user'

const section = ref('courses')
const scope = ref('ALL')
const college = ref('')
const colleges = ref([])
const classes = ref([])
const query = ref('')
const keyword = ref('')
const error = ref('')
const loading = ref(false)
const submitting = reactive(new Set())
const codeInput = ref('')
const joining = ref(false)
// 学生按课程名 / 课程号查找教师自建课程
const courseKeyword = ref('')
const discoveredCourses = ref([])
const courseSearching = ref(false)
const courseError = ref('')
const searchedCourses = ref(false)
const total = ref(0)
const page = ref(1)
const pageSize = 20
const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

/**
 * 「返回工作台」的目标。
 *
 * 工作台（/student）按 ?group= 记录当前分组：数字人陪伴 / 课程智能导学 / …
 * RoleConsole 点「进入」时会带上来源分组，这里把它原样带回，
 * 否则一律跳 /student 会落到默认的第一组（数字人陪伴），用户会以为"退多了"。
 * 分组白名单与兜底逻辑统一收在 utils/consoleNav.js。
 */
const backTarget = computed(() => studentCoursesBack(userStore.roleName, route.query))

function openCourse(courseId) {
  // 带上 group，课程详情页的「返回」才能回到「课程智能导学」
  router.push({
    path: `/student/course/${courseId}`,
    query: route.query.group ? { group: String(route.query.group) } : {}
  })
}
let loadVersion = 0
let timer

async function load() {
  const version = ++loadVersion
  loading.value = true
  error.value = ''
  try {
    const result = await listStudentClasses({ college: college.value || '', scope: scope.value, keyword: keyword.value, page: page.value, page_size: pageSize })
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

async function joinByCode() {
  const code = codeInput.value.trim()
  if (!code) {
    ElMessage.warning('请输入班级号')
    return
  }
  if (joining.value) return
  joining.value = true
  try {
    const status = await joinClassByCode(code)
    ElMessage.success(status === 'APPROVED' ? '你已加入该班级' : '申请已提交，等待老师审批')
    codeInput.value = ''
    await load()
  } catch (failure) {
    ElMessage.error(enrollmentError(failure))
  } finally {
    joining.value = false
  }
}

async function apply(row) {
  if (submitting.has(row.id)) return
  submitting.add(row.id)
  try {
    const status = await requestJoin(row.id)
    ElMessage.success(status === 'APPROVED' ? '你已加入该班级' : '申请已提交，等待老师审批')
    await load()
    if (searchedCourses.value) await searchCustomCourses(true)
  } catch (failure) {
    ElMessage.error(enrollmentError(failure))
  } finally {
    submitting.delete(row.id)
  }
}

async function searchCustomCourses(silent = false) {
  const kw = courseKeyword.value.trim()
  if (!kw) {
    if (!silent) ElMessage.warning('请输入课程名称或课程号')
    return
  }
  if (courseSearching.value) return
  courseSearching.value = true
  courseError.value = ''
  try {
    discoveredCourses.value = await discoverCustomCourses(kw)
    searchedCourses.value = true
  } catch (failure) {
    if (!silent) {
      courseError.value = enrollmentError(failure)
      discoveredCourses.value = []
      searchedCourses.value = true
    }
  } finally {
    courseSearching.value = false
  }
}

function clearCourseSearch() {
  discoveredCourses.value = []
  searchedCourses.value = false
  courseError.value = ''
}

function refreshPending() {
  if (!document.hidden && !loading.value && classes.value.some((row) => row.requestStatus === 'PENDING')) load()
}

onMounted(() => {
  listColleges().then(rows => { colleges.value = rows }).catch(err => ElMessage.error(enrollmentError(err)))
  load()
  timer = window.setInterval(refreshPending, 30000)
  document.addEventListener('visibilitychange', refreshPending)
})
onUnmounted(() => {
  window.clearInterval(timer)
  document.removeEventListener('visibilitychange', refreshPending)
})
</script>

<style scoped>
.scope { margin-bottom: 18px; }
.join-code-bar { margin-bottom: 14px; }
.discover-panel { margin-bottom: 20px; }
.discover-head { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:12px; }
.discover-head h3 { margin:0 0 4px; font-size:17px; }
.discover-sub { margin:0; font-size:12px; color:var(--muted, #64748b); }
.discover-list { margin-top:16px; display:grid; gap:14px; }
.discover-card { padding:16px; border:1px solid var(--border, #dce2ec); border-radius:12px; overflow-wrap:anywhere; }
.discover-card > header { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:10px; }
.discover-intro { margin:8px 0 0; font-size:13px; color:#475569; line-height:1.6; }
.discover-classes { margin-top:12px; border-top:1px solid var(--border, #dce2ec); padding-top:10px; display:grid; gap:8px; }
.discover-class { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:8px; font-size:14px; }
.discover-class em { font-style:normal; color:var(--muted, #64748b); font-size:12px; }
.discover-empty, .discover-closed { margin:10px 0 0; font-size:12px; color:var(--muted, #64748b); }
.class-grid { display:grid; grid-template-columns:repeat(auto-fit, minmax(min(100%, 340px), 1fr)); gap:16px; }
article { padding:18px; border:1px solid var(--border, #dce2ec); border-radius:12px; overflow-wrap:anywhere; }
header { display:flex; justify-content:space-between; align-items:center; gap:10px; }
strong { font-size:18px; }
small { display:block; margin-top:5px; line-height:1.6; color:var(--muted, #64748b); }
.lesson { margin-top:14px; padding-top:12px; border-top:1px solid var(--border, #dce2ec); }
footer { text-align:right; margin-top:10px; }
</style>
