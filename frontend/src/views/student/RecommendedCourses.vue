<template>
  <section class="enrollment-panel course-section">
    <div class="section-heading">
      <h2>搜索已发布课程</h2>
      <div class="course-actions">
        <el-autocomplete v-model="searchKeyword" clearable maxlength="100" :fetch-suggestions="loadSearchSuggestions"
          :debounce="300" :trigger-on-focus="false" placeholder="输入课程号、课程名、教师或简介关键词"
          aria-label="课程搜索关键词" @keyup.enter="searchCourses()" @select="selectSearchSuggestion" />
        <el-select v-model="searchSubjectType" clearable placeholder="全部学科" aria-label="搜索学科筛选">
          <el-option v-for="(subject, index) in courseSubjects" :key="subject" :label="subject" :value="index + 1" />
        </el-select>
        <el-button type="primary" :loading="searchLoading" :disabled="!searchKeyword.trim()" @click="searchCourses()">
          搜索
        </el-button>
      </div>
    </div>
    <p v-if="searchError" role="status">{{ searchError }}</p>
    <p v-else-if="searched && !searchResults.length && !searchLoading">没有找到匹配课程</p>
    <div v-loading="searchLoading" class="course-grid" :aria-busy="searchLoading">
      <button v-for="result in searchResults" :key="result.course.id" type="button" class="course-card"
        @click="openCourse(result.course.id)">
        <strong>
          <template v-if="fieldHighlights(result, 'courseName').length">
            <template v-for="(segment, index) in fieldHighlights(result, 'courseName')" :key="index">
              <mark v-if="segment.matched">{{ segment.text }}</mark><template v-else>{{ segment.text }}</template>
            </template>
          </template>
          <template v-else>{{ result.course.courseName }}</template>
        </strong>
        <span v-if="result.course.courseCode" class="course-code">课程号
          <mark v-if="fieldHighlights(result, 'courseCode').length">{{ result.course.courseCode }}</mark>
          <template v-else>{{ result.course.courseCode }}</template>
        </span>
        <span v-if="result.course.college">{{ result.course.college }}</span>
        <span>{{ result.course.teacherName }} · {{ courseSubjects[result.course.subjectType - 1] }} ·
          {{ result.course.selectedCount }} 人已选</span>
        <span v-if="fieldHighlights(result, 'intro').length" class="course-match">
          <template v-for="(segment, index) in fieldHighlights(result, 'intro')" :key="index">
            <mark v-if="segment.matched">{{ segment.text }}</mark><template v-else>{{ segment.text }}</template>
          </template>
        </span>
      </button>
    </div>
    <div v-if="searched && searchTotal > 0" class="search-pagination">
      <span>共找到 {{ searchTotal }} 门课程，共 {{ searchPageCount }} 页</span>
      <nav class="page-buttons" aria-label="课程搜索分页">
        <el-button size="small" :disabled="searchLoading || currentSearchPage === 0"
          @click="searchCourses(currentSearchPage - 1)">上一页</el-button>
        <el-button v-for="page in visibleSearchPages" :key="page" size="small"
          :type="page === currentSearchPage + 1 ? 'primary' : 'default'"
          :aria-current="page === currentSearchPage + 1 ? 'page' : undefined"
          :disabled="searchLoading" @click="searchCourses(page - 1)">
          {{ page }}
        </el-button>
        <el-button size="small" :disabled="searchLoading || currentSearchPage + 1 >= searchPageCount"
          @click="searchCourses(currentSearchPage + 1)">下一页</el-button>
      </nav>
    </div>
  </section>

  <section class="enrollment-panel course-section">
    <div class="section-heading">
      <h2>热门课程推荐</h2>
      <el-select v-model="recommendCollege" clearable filterable placeholder="全部学院" aria-label="推荐课程学院" style="width:170px">
        <el-option v-for="item in collegesOf(courses)" :key="item" :value="item" />
      </el-select>
      <div class="course-actions">
        <el-select v-model="subjectType" clearable placeholder="全部学科" aria-label="按学科筛选">
          <el-option v-for="(subject, index) in courseSubjects" :key="subject" :label="subject" :value="index + 1" />
        </el-select>
        <el-button :loading="loading" @click="refreshRecommendations">刷新推荐</el-button>
      </div>
    </div>
    <p v-if="recommendationError" role="status">{{ recommendationError }}</p>
    <p v-else-if="!visibleCourses.length && !loading">暂无符合条件的推荐课程</p>
    <div ref="courseList" v-loading="loading" class="course-grid" :aria-busy="loading">
      <button v-for="course in visibleCourses" :key="course.id" type="button" class="course-card"
        :data-course-id="course.id" @click="openCourse(course.id)">
        <strong>{{ course.courseName }}</strong>
        <span v-if="course.courseCode" class="course-code">课程号 {{ course.courseCode }}</span>
        <span v-if="course.college || course.credit != null">{{ [course.college, course.credit != null ? course.credit + ' 学分' : ''].filter(Boolean).join(' · ') }}</span>
        <span>{{ course.teacherName }} · {{ courseSubjects[course.subjectType - 1] }}</span>
        <span>{{ course.selectedCount }} 人已选<span v-if="course.selected"> · 已选择</span></span>
      </button>
    </div>
  </section>

  <section class="enrollment-panel course-section">
    <div class="section-heading">
      <h2>我选择的课程</h2>
      <el-select v-model="selectedCollege" clearable filterable placeholder="全部学院" aria-label="已选课程学院" style="width:170px">
        <el-option v-for="item in collegesOf(selectedCourses)" :key="item" :value="item" />
      </el-select>
    </div>
    <div v-if="selectedError" class="course-actions" role="status">
      <span>{{ selectedError }}</span>
      <el-button size="small" @click="loadSelected">重试</el-button>
    </div>
    <p v-else-if="!visibleSelected.length && !loadingSelected">暂无符合条件的已选课程</p>
    <div v-loading="loadingSelected" class="course-grid" :aria-busy="loadingSelected">
      <button v-for="course in visibleSelected" :key="course.id" type="button" class="course-card"
        @click="openCourse(course.id)">
        <strong>{{ course.courseName }}</strong>
        <span v-if="course.courseCode" class="course-code">课程号 {{ course.courseCode }}</span>
        <span v-if="course.college || course.credit != null">{{ [course.college, course.credit != null ? course.credit + ' 学分' : ''].filter(Boolean).join(' · ') }}</span>
        <span>{{ course.teacherName }} · {{ courseSubjects[course.subjectType - 1] }}</span>
      </button>
    </div>
  </section>

  <el-dialog v-model="open" :title="preview?.courseName || '课程详情'" width="min(570px, 94vw)" destroy-on-close
    @opened="startStay" @close="finishStay">
    <div v-if="preview">
      <p class="course-meta">
        <template v-if="preview.courseCode">课程号 {{ preview.courseCode }} · </template>
        {{ preview.teacherName }} · {{ courseSubjects[preview.subjectType - 1] }}
        <template v-if="preview.college"> · {{ preview.college }}</template>
        <template v-if="preview.credit != null"> · {{ preview.credit }} 学分</template>
      </p>
      <p v-if="preview.intro" class="course-intro">{{ preview.intro }}</p>
      <p>{{ preview.selectedCount }} 人已选</p>
      <div class="course-actions">
        <el-button :type="preview.selected ? 'default' : 'primary'" :aria-pressed="preview.selected"
          :disabled="pending.has(preview.id)" :loading="pending.get(preview.id) === 'SELECT'"
          @click="react('SELECT', !preview.selected)">
          {{ preview.selected ? '取消选择' : '选择课程' }}
        </el-button>
        <el-button :aria-pressed="preview.liked" :disabled="pending.has(preview.id)" :loading="pending.get(preview.id) === 'LIKE'"
          @click="react('LIKE', !preview.liked)">{{ preview.liked ? '已点赞' : '点赞' }}</el-button>
        <el-button :aria-pressed="preview.favorite" :disabled="pending.has(preview.id)" :loading="pending.get(preview.id) === 'FAVORITE'"
          @click="react('FAVORITE', !preview.favorite)">{{ preview.favorite ? '已收藏' : '收藏' }}</el-button>
        <el-button @click="shareCourse">分享</el-button>
      </div>
      <el-input v-if="shareUrl" :model-value="shareUrl" readonly aria-label="课程分享链接"
        @focus="selectShareUrl" @copy="recordCopiedLink" />
    </div>
  </el-dialog>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { courseSubjects, getCourseRecommendations, getPublishedCourse, listSelectedCourses, searchPublishedCourses, setCourseReaction, suggestPublishedCourses } from '@/api/v1/courses'
import { enrollmentError } from '@/api/v1/enrollment'
import { flushTracking, track, trackingSessionId } from '@/utils/track'

const route = useRoute()
const router = useRouter()
const subjectType = ref(null)
const courses = ref([])
const selectedCourses = ref([])
const recommendCollege = ref('')
const selectedCollege = ref('')
const collegesOf = rows => [...new Set(rows.map(row => row.college?.trim()).filter(Boolean))]
const byCollege = (rows, college) => college ? rows.filter(row => row.college?.trim() === college) : rows
const visibleCourses = computed(() => byCollege(courses.value, recommendCollege.value))
const visibleSelected = computed(() => byCollege(selectedCourses.value, selectedCollege.value))
const searchKeyword = ref('')
const searchSubjectType = ref(null)
const searchResults = ref([])
const searchTotal = ref(0)
const currentSearchPage = ref(0)
const searchPageSize = 8
const searchPageCount = computed(() => Math.ceil(searchTotal.value / searchPageSize))
const visibleSearchPages = computed(() => {
  const count = searchPageCount.value
  const current = currentSearchPage.value + 1
  const start = Math.max(1, Math.min(current - 2, count - 4))
  return Array.from({ length: Math.min(5, count) }, (_, index) => start + index)
})
const searchLoading = ref(false)
const searchError = ref('')
const searched = ref(false)
const courseList = ref(null)
const preview = ref(null)
const open = ref(false)
const loading = ref(false)
const loadingSelected = ref(false)
const recommendationError = ref('')
const selectedError = ref('')
const shareUrl = ref('')
const pending = reactive(new Map())
const exposed = new Set()
let observer
let listVersion = 0
let selectedVersion = 0
let previewVersion = 0
let searchVersion = 0
let suggestionVersion = 0
let stayCourseId = null
let stayStartedAt = null
let stayMs = 0

// 课程埋点统一使用 custom_course，targetId 对应教师自建课 ID。
function trackCourse(eventType, id, duration) {
  track(eventType, { targetType: 'custom_course', targetId: id, stayMs: duration })
}

// ===== 【1.1 曝光｜开始】 ===== 记录学生实际看到的推荐卡片，避免滚动时重复计数。
// 曝光埋点 course_rec_view：卡片至少露出一半，同一次进入页面每门推荐课只记一次。
function observeCourses() {
  observer?.disconnect()
  if (document.hidden || !courseList.value || !('IntersectionObserver' in window)) return
  observer = new IntersectionObserver((entries) => {
    if (document.hidden) return
    for (const entry of entries) {
      const id = entry.target.dataset.courseId
      if (!entry.isIntersecting || entry.intersectionRatio < 0.5 || exposed.has(id)) continue
      exposed.add(id)
      trackCourse('course_rec_view', id)
    }
  }, { threshold: 0.5 })
  courseList.value.querySelectorAll('[data-course-id]').forEach((card) => observer.observe(card))
}
// ===== 【1.1 曝光｜结束】 =====

// ===== 【1.2 停留时长｜开始】 ===== 把学生在前台预览这门课的几段时间加起来，结束时再上报。
// 切到后台时暂停累计，回到前台后继续计算同一段课程预览。
function pauseStay() {
  if (stayStartedAt === null) return
  stayMs += performance.now() - stayStartedAt
  stayStartedAt = null
}

function startStay() {
  if (!open.value || !preview.value) return
  stayCourseId = preview.value.id
  if (!document.hidden && stayStartedAt === null) stayStartedAt = performance.now()
}

// 停留埋点 stay：结束预览时统一上报，少于 1 秒忽略，单次最多记录 5 分钟。
function finishStay() {
  pauseStay()
  if (stayCourseId && stayMs >= 1000) {
    trackCourse('stay', stayCourseId, Math.min(300000, Math.round(stayMs)))
  }
  stayCourseId = null
  stayMs = 0
}

function onVisibilityChange() {
  if (document.hidden) {
    pauseStay()
    return
  }
  if (stayCourseId) startStay()
  observeCourses()
}
// ===== 【1.2 停留时长｜结束】 =====

async function loadRecommendations() {
  const version = ++listVersion
  loading.value = true
  recommendationError.value = ''
  try {
    const results = await getCourseRecommendations(subjectType.value || undefined)
    if (version === listVersion) courses.value = results
  } catch (error) {
    if (version !== listVersion) return
    courses.value = []
    recommendationError.value = enrollmentError(error)
  } finally {
    if (version === listVersion) loading.value = false
  }
}

async function refreshRecommendations() {
  await flushTracking()
  await loadRecommendations()
}

function fieldHighlights(result, field) {
  return result.highlights.find((highlight) => highlight.field === field)?.segments || []
}

async function searchCourses(page = 0) {
  const keyword = searchKeyword.value.trim()
  if (!keyword) return
  const version = ++searchVersion
  searchLoading.value = true
  searchError.value = ''
  searched.value = true
  if (page === 0) {
    searchResults.value = []
    searchTotal.value = 0
  }
  try {
    const result = await searchPublishedCourses(
      keyword, searchSubjectType.value || undefined, page, searchPageSize
    )
    if (version !== searchVersion) return
    searchResults.value = result.results
    searchTotal.value = result.total
    currentSearchPage.value = page
  } catch (error) {
    if (version !== searchVersion) return
    searchError.value = enrollmentError(error)
    if (page === 0) {
      searchResults.value = []
      searchTotal.value = 0
    }
  } finally {
    if (version === searchVersion) searchLoading.value = false
  }
}

async function loadSearchSuggestions(keyword, callback) {
  const query = keyword.trim()
  const version = ++suggestionVersion
  if (!query || /^\d{6}$/.test(query)) {
    callback([])
    return
  }
  try {
    const suggestions = await suggestPublishedCourses(query, searchSubjectType.value || undefined)
    if (version !== suggestionVersion) return
    searchError.value = ''
    callback(suggestions.map((value) => ({ value })))
  } catch (error) {
    if (version === suggestionVersion) {
      searchError.value = enrollmentError(error)
      callback([])
    }
  }
}

function selectSearchSuggestion(suggestion) {
  searchKeyword.value = suggestion.value
  searchCourses()
}

async function loadSelected() {
  const version = ++selectedVersion
  loadingSelected.value = true
  selectedError.value = ''
  try {
    const results = await listSelectedCourses()
    if (version === selectedVersion) selectedCourses.value = results
  } catch (error) {
    if (version === selectedVersion) selectedError.value = enrollmentError(error)
  } finally {
    if (version === selectedVersion) loadingSelected.value = false
  }
}

// ===== 【1.3 点击｜开始】 ===== 打开新预览时记一次，加载失败或重复打开当前详情不计。
async function openCourse(id) {
  const version = ++previewVersion
  try {
    const course = await getPublishedCourse(id)
    if (version !== previewVersion) return
    const alreadyOpen = open.value
    if (preview.value?.id !== id || !alreadyOpen) {
      finishStay()
      shareUrl.value = ''
      // 点击埋点 click：课程详情请求成功后才记录。
      trackCourse('click', id)
    }
    preview.value = course
    open.value = true
    if (alreadyOpen) startStay()
  } catch (error) {
    if (version !== previewVersion) return
    ElMessage.error(enrollmentError(error))
    loadRecommendations()
    loadSelected()
  }
}
// ===== 【1.3 点击｜结束】 =====

async function react(type, active) {
  const id = preview.value.id
  if (pending.has(id)) return
  pending.set(id, type)
  try {
    // 点赞、收藏和选课走业务接口，后端在状态变更时采集事件。
    const updated = await setCourseReaction(id, type, active, trackingSessionId)
    if (preview.value?.id === id) preview.value = updated
    const card = courses.value.find((item) => item.id === id)
    if (card) Object.assign(card, {
      selected: updated.selected, liked: updated.liked, favorite: updated.favorite, selectedCount: updated.selectedCount
    })
    if (type === 'SELECT') await loadSelected()
  } catch (error) {
    ElMessage.error(enrollmentError(error))
  } finally {
    pending.delete(id)
  }
}

function selectShareUrl(event) {
  event.target.select()
}

// ===== 【1.4 分享｜开始】 ===== 系统分享、自动复制和手动复制链接都记为分享。
// 分享埋点 share：手动复制链接，或系统分享和剪贴板操作成功时记录。
function recordCopiedLink() {
  if (preview.value) trackCourse('share', preview.value.id)
}

async function shareCourse() {
  const course = preview.value
  const url = new URL(router.resolve({ name: 'student-enrollment', query: { customCourseId: course.id } }).href, location.origin)
  try {
    if (navigator.share) {
      await navigator.share({ title: course.courseName, url: url.href })
    } else {
      await navigator.clipboard.writeText(url.href)
      ElMessage.success('课程链接已复制')
    }
    trackCourse('share', course.id)
  } catch (error) {
    if (error.name !== 'AbortError' && preview.value?.id === course.id) shareUrl.value = url.href
  }
}
// ===== 【1.4 分享｜结束】 =====

watch(subjectType, refreshRecommendations)
watch([visibleCourses, courseList], observeCourses, { flush: 'post' })
watch(open, (visible) => {
  if (visible) return
  previewVersion++
  finishStay()
  flushTracking()
  if (route.query.customCourseId) {
    const query = { ...route.query }
    delete query.customCourseId
    router.replace({ query })
  }
})
watch(() => route.query.customCourseId, (id) => {
  if (typeof id === 'string' && /^[1-9]\d{0,18}$/.test(id)) openCourse(id)
}, { immediate: true })
onMounted(() => {
  loadRecommendations()
  loadSelected()
  document.addEventListener('visibilitychange', onVisibilityChange)
  window.addEventListener('pagehide', finishStay)
})
onUnmounted(() => {
  previewVersion++
  searchVersion++
  observer?.disconnect()
  finishStay()
  flushTracking()
  document.removeEventListener('visibilitychange', onVisibilityChange)
  window.removeEventListener('pagehide', finishStay)
})
</script>

<style scoped>
.course-section { margin-bottom: 16px; }
.course-section h2 { margin: 0; }
.section-heading { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; }
.course-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.course-actions .el-select { width: 126px; }
.course-actions .el-input, .course-actions .el-autocomplete { width: min(360px, 70vw); margin-top: 0; }
.course-actions .el-button { margin-left: 0; }
.course-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 245px), 1fr)); gap: 10px; margin-top: 12px; }
.course-card { display: flex; flex-direction: column; align-items: flex-start; gap: 6px; padding: 12px; border: 1px solid var(--el-border-color); border-radius: 8px; color: inherit; background: var(--el-fill-color-light); text-align: left; cursor: pointer; overflow-wrap: anywhere; }
.course-card:hover, .course-card:focus-visible { border-color: var(--el-color-primary); }
.course-card span, .course-meta { color: var(--el-text-color-secondary); }
.course-match { font-size: var(--text-sm); }
.course-match mark, .course-card strong mark { color: var(--el-color-primary); background: transparent; font-weight: 700; }
.course-code { font-variant-numeric: tabular-nums; }
.course-code mark { padding: 1px 4px; border-radius: 4px; color: #854000; background: #ffebba; font-weight: 700; }
.search-pagination { display: flex; flex-wrap: wrap; align-items: center; justify-content: center; gap: 12px; margin-top: 16px; }
.page-buttons { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
.course-intro { white-space: pre-wrap; overflow-wrap: anywhere; }
.el-input { margin-top: 8px; }
</style>
