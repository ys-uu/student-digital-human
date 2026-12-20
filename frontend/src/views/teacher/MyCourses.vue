<template>
  <section class="tmc" aria-label="我的课程">
    <!-- 课程列表 -->
    <template v-if="!selected">
      <div class="tmc-toolbar">
        <div class="tmc-filters" role="tablist" aria-label="课程筛选">
          <button
            v-for="item in filterOptions"
            :key="item.key"
            type="button"
            class="tmc-filter"
            :class="{ active: filter === item.key }"
            role="tab"
            :aria-selected="filter === item.key"
            @click="filter = item.key"
          >
            {{ item.label }}
            <em>{{ item.count }}</em>
          </button>
        </div>
        <div class="tmc-actions">
          <el-input
            v-model="keyword"
            placeholder="搜索课程名称或课程号"
            clearable
            aria-label="搜索课程"
            style="width: 230px"
          />
          <el-button :loading="loading" @click="loadCourses">刷新</el-button>
        </div>
      </div>

      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />

      <p v-if="loading" class="tmc-state" role="status">正在加载课程…</p>
      <p v-else-if="!filteredCourses.length" class="tmc-empty">
        {{ courses.length ? '没有匹配的课程，换个关键词试试。' : '暂无任教课程或自建课程。' }}
      </p>
      <div v-else class="course-grid">
        <article
          v-for="course in filteredCourses"
          :key="course.key"
          class="course-card"
          tabindex="0"
          role="button"
          :aria-label="`查看课程详情：${course.courseName}`"
          @click="openCourse(course)"
          @keydown.enter="openCourse(course)"
          @keydown.space.prevent="openCourse(course)"
        >
          <header class="cc-head">
            <span class="cc-icon" aria-hidden="true">
              <Icon :name="course.kind === 'custom' ? 'doc' : 'book'" aria-hidden="true" />
            </span>
            <span class="cc-kind" :class="course.kind">{{ course.kindLabel }}</span>
            <el-tag v-if="course.kind === 'custom'" :type="course.publishedAt ? 'success' : 'info'" size="small">
              {{ course.publishedAt ? '已发布' : '未发布' }}
            </el-tag>
            <el-tag v-else type="success" size="small">任教中</el-tag>
          </header>

          <h3>{{ course.courseName }}</h3>
          <p class="cc-code">课程号：{{ course.courseCode || '—' }}</p>
          <p class="cc-meta">{{ courseMeta(course) }}</p>
          <p class="cc-intro">{{ course.intro || '暂无课程简介，点击查看课程详情。' }}</p>

          <div class="cc-stats">
            <template v-if="course.kind === 'custom'">
              <div><strong>{{ course.classCount }}</strong><span>教学班</span></div>
              <div><strong>{{ course.studentCount }}</strong><span>学生</span></div>
              <div><strong>{{ course.chapterCount }}</strong><span>章节</span></div>
              <div><strong>{{ course.knowledgePointCount }}</strong><span>知识点</span></div>
            </template>
            <template v-else>
              <div><strong>{{ course.className || '—' }}</strong><span>教学班</span></div>
              <div><strong>{{ course.studentCount }}</strong><span>学生</span></div>
            </template>
          </div>

          <footer class="cc-foot">
            <span>查看课程详情</span>
            <span class="arrow" aria-hidden="true">→</span>
          </footer>
        </article>
      </div>
    </template>

    <!-- 课程详情 -->
    <template v-else>
      <div class="detail-top">
        <el-button link type="primary" @click="closeCourse">← 返回我的课程</el-button>
        <el-button :loading="detailLoading" @click="loadDetail(selected)">刷新</el-button>
      </div>

      <article class="detail-hero">
        <div class="dh-main">
          <div class="dh-tags">
            <span class="cc-kind" :class="selected.kind">{{ selected.kindLabel }}</span>
            <el-tag v-if="selected.kind === 'custom'" :type="selected.publishedAt ? 'success' : 'info'" size="small">
              {{ selected.publishedAt ? '已发布' : '未发布' }}
            </el-tag>
            <el-tag v-else type="success" size="small">任教中</el-tag>
          </div>
          <h2>{{ selected.courseName }}</h2>
          <p class="dh-code">课程号：{{ selected.courseCode || '—' }}</p>
          <p v-if="selected.intro" class="dh-intro">{{ selected.intro }}</p>
        </div>
        <div class="dh-actions">
          <el-button v-if="selected.kind === 'custom'" @click="goCustomManage">管理班级与任务</el-button>
          <el-button type="primary" plain @click="goKnowledge">维护知识点</el-button>
        </div>
      </article>

      <el-alert v-if="detailError" :title="detailError" type="warning" show-icon :closable="false" />

      <div class="stat-row">
        <div class="stat-card">
          <span>教学班数</span>
          <strong>{{ detailClasses.length }}</strong>
        </div>
        <div class="stat-card">
          <span>在读学生数</span>
          <strong>{{ studentTotal }}</strong>
        </div>
        <div class="stat-card">
          <span>章节数</span>
          <strong>{{ chapters.length }}</strong>
        </div>
        <div class="stat-card">
          <span>知识点数</span>
          <strong>{{ knowledgePoints.length }}</strong>
        </div>
      </div>

      <el-card shadow="never" class="detail-block">
        <template #header><b>基本信息</b></template>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="课程类型">{{ selected.kindLabel }}</el-descriptions-item>
          <el-descriptions-item label="课程号">{{ selected.courseCode || '—' }}</el-descriptions-item>
          <el-descriptions-item label="学院">{{ selected.college || '—' }}</el-descriptions-item>
          <el-descriptions-item label="学分">{{ selected.credit ?? '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="selected.kind === 'custom'" label="学科">
            {{ subjectLabel(selected) }}
          </el-descriptions-item>
          <el-descriptions-item v-else label="学期">{{ selected.academicTerm || '未设置' }}</el-descriptions-item>
          <el-descriptions-item v-if="selected.kind === 'custom'" label="创建时间">
            {{ formatTime(selected.createTime) }}
          </el-descriptions-item>
          <el-descriptions-item v-else label="教学班">{{ selected.className || '—' }}</el-descriptions-item>
          <el-descriptions-item label="课程简介" :span="3">{{ selected.intro || '暂无课程简介' }}</el-descriptions-item>
        </el-descriptions>
      </el-card>

      <el-card shadow="never" class="detail-block">
        <template #header>
          <div class="block-head">
            <b>教学班级</b>
            <span class="muted">
              {{ selected.kind === 'custom' ? '学生可凭班级号申请加入，审批通过后进入班级' : '当前教师任教班级' }}
            </span>
          </div>
        </template>
        <el-table v-loading="detailLoading" :data="detailClasses" size="small" border empty-text="暂无教学班">
          <el-table-column prop="className" label="班级名称" min-width="160" />
          <el-table-column v-if="selected.kind === 'custom'" label="班级号" width="150">
            <template #default="{ row }">{{ row.classCode || '—' }}</template>
          </el-table-column>
          <el-table-column v-if="selected.kind === 'official'" label="学期" width="130">
            <template #default="{ row }">{{ row.academicTerm || '未设置' }}</template>
          </el-table-column>
          <el-table-column prop="studentCount" label="学生人数" width="100" align="center" />
          <el-table-column v-if="selected.kind === 'custom'" label="待审批" width="90" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.pendingCount > 0" type="warning" size="small">{{ row.pendingCount }}</el-tag>
              <span v-else class="muted">0</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110">
            <template #default="{ row }">
              <el-button v-if="row.id" link type="primary" @click="openStudents(row)">查看学生</el-button>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card shadow="never" class="detail-block">
        <template #header>
          <div class="block-head">
            <b>章节与知识点</b>
            <span class="muted">与「知识点维护」使用同一份课程知识数据</span>
          </div>
        </template>

        <h4 class="sub-title">章节（{{ chapters.length }}）</h4>
        <el-table v-loading="detailLoading" :data="chapters" size="small" border max-height="240" empty-text="暂无章节">
          <el-table-column prop="chapterNo" label="章节号" width="110" />
          <el-table-column prop="chapterName" label="章节名称" min-width="200" />
        </el-table>

        <h4 class="sub-title">知识点（{{ knowledgePoints.length }}）</h4>
        <el-table v-loading="detailLoading" :data="knowledgePoints" size="small" border max-height="360" empty-text="暂无知识点">
          <el-table-column prop="chapterNo" label="章节号" width="90" />
          <el-table-column prop="kpName" label="知识点名称" min-width="180" show-overflow-tooltip />
          <el-table-column prop="kpCode" label="编码" width="130" show-overflow-tooltip />
          <el-table-column label="标签" min-width="190">
            <template #default="{ row }">
              <span v-if="kpTags(row).length" class="tag-group">
                <el-tag v-for="tag in kpTags(row)" :key="tag.label" :type="tag.type" size="small" effect="plain">
                  {{ tag.label }}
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
        <p v-if="!detailLoading && !knowledgePoints.length" class="empty-tip">
          该课程暂无知识点，可前往「维护知识点」新增章节并导入知识点。
        </p>
      </el-card>

      <el-dialog v-model="studentDialog" :title="`班级学生 · ${studentClass?.className || ''}`" width="560px" destroy-on-close>
        <el-table v-loading="studentLoading" :data="students" size="small" border empty-text="该班级暂无学生">
          <el-table-column prop="userNo" label="学号" width="150" />
          <el-table-column prop="realName" label="姓名" />
        </el-table>
      </el-dialog>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import Icon from '@/components/Icon.vue'
import { courseSubjects, listCustomCourseClasses, listCustomCourses } from '@/api/v1/courses'
import { listTeacherClasses, listTeacherClassStudents, listTeachingCourses } from '@/api/v1/enrollment'
import { listCourseChapters, listKnowledgePoints } from '@/api/v1/knowledgePoint'

const router = useRouter()

const courses = ref([])
const loading = ref(false)
const error = ref('')
const filter = ref('all')
const keyword = ref('')

const selected = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const detailClasses = ref([])
const chapters = ref([])
const knowledgePoints = ref([])

const studentDialog = ref(false)
const studentLoading = ref(false)
const studentClass = ref(null)
const students = ref([])

const filterOptions = computed(() => [
  { key: 'all', label: '全部', count: courses.value.length },
  { key: 'official', label: '任教课程', count: courses.value.filter((item) => item.kind === 'official').length },
  { key: 'custom', label: '自建课程', count: courses.value.filter((item) => item.kind === 'custom').length }
])

const filteredCourses = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return courses.value.filter((course) => {
    if (filter.value !== 'all' && course.kind !== filter.value) return false
    if (!kw) return true
    return `${course.courseName || ''} ${course.courseCode || ''}`.toLowerCase().includes(kw)
  })
})

const studentTotal = computed(() => {
  if (detailClasses.value.length) {
    return detailClasses.value.reduce((sum, item) => sum + Number(item.studentCount || 0), 0)
  }
  return Number(selected.value?.studentCount || 0)
})

function errorText(cause, fallback) {
  return cause?.response?.data?.msg || cause?.message || fallback
}

async function unwrapList(promise, label) {
  const res = await promise
  if (res && typeof res === 'object' && 'code' in res) {
    if (res.code !== 200) throw new Error(res.msg || `${label}失败`)
    return res.data || []
  }
  return res || []
}

function courseMeta(course) {
  if (course.kind === 'custom') {
    const subject = courseSubjects[Number(course.subjectType) - 1] || '其他'
    return `${course.college || '未填写学院'} · ${subject} · 学分 ${course.credit ?? '—'}`
  }
  const parts = [course.college || '未填写学院', `学分 ${course.credit ?? '—'}`, course.className || '未分班']
  if (course.academicTerm) parts.push(course.academicTerm)
  return parts.join(' · ')
}

function subjectLabel(course) {
  return courseSubjects[Number(course.subjectType) - 1] || '其他'
}

function formatTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

function kpTags(row) {
  const tags = []
  if (row.isKey) tags.push({ label: '重点', type: 'danger' })
  if (row.isHard) tags.push({ label: '难点', type: 'warning' })
  if (row.isExamPoint) tags.push({ label: '考点', type: 'primary' })
  if (row.isErrorProne) tags.push({ label: '易错点', type: 'info' })
  return tags
}

async function loadCourses() {
  loading.value = true
  error.value = ''
  try {
    const [teaching, custom, teacherClasses] = await Promise.all([
      listTeachingCourses(),
      listCustomCourses(),
      listTeacherClasses().catch(() => [])
    ])
    const classByName = new Map((teacherClasses || []).map((item) => [item.className, item]))
    const official = (teaching || []).map((row) => ({
      key: `official-${row.id}`,
      kind: 'official',
      kindLabel: '任教课程',
      id: String(row.id),
      courseCode: row.courseCode,
      courseName: row.courseName,
      college: row.college,
      credit: row.credit,
      academicTerm: row.academicTerm,
      className: row.className,
      studentCount: Number(row.studentCount || 0),
      matchedClass: classByName.get(row.className) || null
    }))
    const own = (custom || []).map((row) => ({
      key: `custom-${row.id}`,
      kind: 'custom',
      kindLabel: '自建课程',
      id: String(row.id),
      courseCode: row.courseCode,
      courseName: row.courseName,
      subjectType: row.subjectType,
      college: row.college,
      credit: row.credit,
      intro: row.intro,
      createTime: row.createTime,
      publishedAt: row.publishedAt,
      chapterCount: Number(row.chapterCount || 0),
      knowledgePointCount: Number(row.knowledgePointCount || 0),
      classCount: Number(row.classCount || 0),
      studentCount: Number(row.studentCount || 0)
    }))
    courses.value = [...official, ...own]
  } catch (cause) {
    error.value = errorText(cause, '加载课程失败')
  } finally {
    loading.value = false
  }
}

function officialClassRows(course) {
  const matched = course.matchedClass
  return [{
    id: matched?.id || null,
    classCode: matched?.classCode || '',
    className: course.className || matched?.className || '未分班',
    academicTerm: course.academicTerm,
    studentCount: matched?.studentCount ?? course.studentCount,
    pendingCount: 0
  }]
}

async function loadDetail(course) {
  detailLoading.value = true
  detailError.value = ''
  const custom = course.kind === 'custom'
  const [chapterResult, kpResult, classResult] = await Promise.allSettled([
    unwrapList(listCourseChapters(course.id, custom), '加载章节'),
    unwrapList(listKnowledgePoints(course.id, {}, custom), '加载知识点'),
    custom ? listCustomCourseClasses(course.id) : Promise.resolve(null)
  ])
  const errors = []
  if (chapterResult.status === 'fulfilled') chapters.value = chapterResult.value
  else {
    chapters.value = []
    errors.push(errorText(chapterResult.reason, '加载章节失败'))
  }
  if (kpResult.status === 'fulfilled') knowledgePoints.value = kpResult.value
  else {
    knowledgePoints.value = []
    errors.push(errorText(kpResult.reason, '加载知识点失败'))
  }
  if (custom) {
    if (classResult.status === 'fulfilled') detailClasses.value = classResult.value || []
    else {
      detailClasses.value = []
      errors.push(errorText(classResult.reason, '加载教学班失败'))
    }
  } else {
    detailClasses.value = officialClassRows(course)
  }
  detailError.value = errors.join('；')
  detailLoading.value = false
}

async function openCourse(course) {
  selected.value = course
  detailClasses.value = []
  chapters.value = []
  knowledgePoints.value = []
  document.querySelector('.main')?.scrollTo({ top: 0, behavior: 'smooth' })
  await loadDetail(course)
}

function closeCourse() {
  selected.value = null
  detailError.value = ''
  detailClasses.value = []
  chapters.value = []
  knowledgePoints.value = []
}

async function openStudents(row) {
  if (!row?.id) return
  studentClass.value = row
  students.value = []
  studentDialog.value = true
  studentLoading.value = true
  try {
    students.value = await listTeacherClassStudents(row.id)
  } catch (cause) {
    ElMessage.error(errorText(cause, '加载班级学生失败'))
  } finally {
    studentLoading.value = false
  }
}

function goKnowledge() {
  if (!selected.value) return
  router.push({
    path: '/teacher/knowledge-points',
    query: {
      courseId: selected.value.id,
      ...(selected.value.kind === 'custom' ? { customCourse: '1' } : {}),
      group: 'my-courses'
    }
  })
}

function goCustomManage() {
  if (!selected.value) return
  router.push({ path: `/teacher/custom-courses/${selected.value.id}`, query: { group: 'my-courses' } })
}

onMounted(loadCourses)
</script>

<style scoped>
.tmc {
  display: grid;
  gap: var(--space-4);
}

.tmc-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  flex-wrap: wrap;
}

.tmc-filters {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.tmc-filter {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  min-height: 36px;
  padding: 0 var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  font-family: inherit;
  cursor: pointer;
}

.tmc-filter em {
  font-style: normal;
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.tmc-filter.active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary-border);
  font-weight: var(--weight-semibold);
}

.tmc-filter.active em {
  color: var(--color-primary);
}

.tmc-actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.tmc-state,
.tmc-empty,
.empty-tip {
  margin: 0;
  padding: var(--space-4);
  text-align: center;
  color: var(--color-muted);
  font-size: var(--text-sm);
  background: var(--color-surface);
  border: 1px dashed var(--color-border);
  border-radius: var(--radius-lg);
}

.course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: var(--space-3);
}

.course-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  cursor: pointer;
  transition: border-color var(--duration-fast) var(--easing-standard), box-shadow var(--duration-fast) var(--easing-standard), transform var(--duration-fast) var(--easing-standard);
}

.course-card:hover,
.course-card:focus-visible {
  border-color: var(--color-primary-border);
  box-shadow: var(--shadow-md);
  transform: translateY(-1px);
  outline: none;
}

.cc-head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.cc-icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: var(--radius-md);
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary-border);
  flex: none;
}

.cc-icon :deep(.ic) {
  width: 19px;
  height: 19px;
}

.cc-kind {
  display: inline-flex;
  align-items: center;
  padding: var(--space-1) 8px;
  border-radius: var(--radius-sm);
  font-size: var(--text-xs);
  font-weight: var(--weight-semibold);
}

.cc-kind.official {
  color: #1d6f42;
  background: #e8f7ef;
}

.cc-kind.custom {
  color: #5b45b8;
  background: #efebff;
}

.cc-head .el-tag {
  margin-left: auto;
}

.course-card h3 {
  margin: 0;
  font-size: var(--text-md);
  color: var(--color-text-strong);
}

.cc-code,
.cc-meta,
.cc-intro {
  margin: 0;
  font-size: var(--text-xs);
  color: var(--color-muted);
  line-height: var(--leading-normal);
}

.cc-code {
  color: var(--color-text-secondary);
  font-weight: var(--weight-medium);
}

.cc-intro {
  min-height: 36px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.cc-stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(58px, 1fr));
  gap: var(--space-2);
  padding: var(--space-2) 0;
  border-top: 1px solid var(--color-border);
  border-bottom: 1px solid var(--color-border);
}

.cc-stats div {
  display: grid;
  gap: var(--space-1);
  text-align: center;
}

.cc-stats strong {
  font-size: var(--text-sm);
  color: var(--color-text-strong);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cc-stats span {
  font-size: var(--text-2xs);
  color: var(--color-muted);
}

.cc-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: var(--text-sm);
  font-weight: var(--weight-medium);
  color: var(--color-primary);
}

.cc-foot .arrow {
  transition: transform var(--duration-fast) var(--easing-standard);
}

.course-card:hover .cc-foot .arrow {
  transform: translateX(3px);
}

.detail-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

.detail-hero {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
  flex-wrap: wrap;
  padding: var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
}

.dh-main {
  min-width: 0;
  flex: 1;
}

.dh-tags {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-2);
}

.detail-hero h2 {
  margin: 0 0 var(--space-2);
  font-size: var(--text-xl);
  color: var(--color-text-strong);
  font-family: var(--font-head);
}

.dh-code {
  margin: 0;
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
}

.dh-intro {
  margin: var(--space-2) 0 0;
  color: var(--color-muted);
  font-size: var(--text-sm);
  line-height: var(--leading-normal);
}

.dh-actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-3);
}

.stat-card {
  display: grid;
  gap: 4px;
  padding: var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  text-align: center;
}

.stat-card span {
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.stat-card strong {
  font-size: var(--text-xl);
  color: var(--color-text-strong);
  font-family: var(--font-head);
}

.detail-block {
  border-radius: var(--radius-lg);
}

.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.muted {
  color: var(--color-muted);
  font-size: var(--text-xs);
}

.sub-title {
  margin: 0 0 var(--space-2);
  font-size: var(--text-sm);
  color: var(--color-text-strong);
}

.sub-title:not(:first-of-type) {
  margin-top: var(--space-4);
}

.tag-group {
  display: inline-flex;
  gap: 4px;
  flex-wrap: wrap;
}

@media (max-width: 720px) {
  .stat-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
