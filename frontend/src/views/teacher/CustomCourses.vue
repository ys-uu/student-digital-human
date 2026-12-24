<template>
  <EnrollmentWorkspace title="教学课程" back="/teacher?group=kb">
    <section class="enrollment-panel course-panel">
      <div class="course-heading">
        <div class="course-tabs" role="group" aria-label="课程类型">
          <button type="button" :aria-pressed="custom" @click="custom = true">我的自建课 <span>{{ courses.length }}</span></button>
          <button type="button" :aria-pressed="!custom" @click="custom = false">我教的课 <span>{{ teaching.length }}</span></button>
        </div>
        <el-button type="primary" @click="openCreate">创建自建课</el-button>
      </div>
      <div class="filters">
        <el-input v-model="keyword" clearable :placeholder="custom ? '搜索课程名称或课程号' : '搜索课程名称或教学班'" aria-label="搜索课程" />
        <el-select v-if="custom" v-model="status" clearable placeholder="全部状态" aria-label="发布状态">
          <el-option label="已发布" value="published" />
          <el-option label="未发布" value="draft" />
        </el-select>
        <el-select v-else v-model="college" filterable clearable placeholder="全部学院" aria-label="开课学院">
          <el-option v-for="item in colleges" :key="item" :value="item" />
        </el-select>
      </div>
      <el-alert v-if="setupError" type="error" :title="setupError" :closable="false" />
      <el-alert v-if="custom && listError" :title="listError" type="error" :closable="false" show-icon />
      <div v-loading="custom ? loading : teachingLoading" class="course-list">
        <article v-for="row in visibleRows" :key="row.id" class="course-row">
          <div class="identity">
            <div class="title-line">
              <h3>{{ row.courseName }}</h3>
              <el-tag v-if="custom" :type="row.publishedAt ? 'success' : 'info'" size="small">
                {{ row.publishedAt ? '已发布' : '未发布' }}
              </el-tag>
            </div>
            <div v-if="custom && row.courseCode" class="course-code">
              课程号 <strong>{{ row.courseCode }}</strong>
              <el-button link type="primary" @click="copyCourseCode(row.courseCode)">复制</el-button>
            </div>
            <div class="details">
              <span v-if="row.college">{{ row.college }}</span>
              <span v-if="custom && row.subjectType">{{ courseSubjects[row.subjectType - 1] }}</span>
              <span v-if="row.credit != null">{{ row.credit }} 学分</span>
            </div>
          </div>
          <template v-if="custom">
            <dl class="metrics">
              <div><dt>章节</dt><dd>{{ row.chapterCount ?? 0 }}</dd></div>
              <div><dt>知识点</dt><dd>{{ row.knowledgePointCount ?? 0 }}</dd></div>
              <div><dt>班级</dt><dd>{{ row.classCount ?? 0 }}</dd></div>
              <div><dt>学生</dt><dd>{{ row.studentCount ?? 0 }}</dd></div>
            </dl>
            <div class="row-actions">
              <el-button type="primary" link @click="goDetail(row)">班级与任务</el-button>
              <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
              <el-button type="primary" link @click="goKnowledge(row)">知识点维护</el-button>
              <el-button :type="row.publishedAt ? 'warning' : 'success'" link :loading="publishing.has(row.id)"
                @click="togglePublication(row)">{{ row.publishedAt ? '下架' : '发布' }}</el-button>
            </div>
          </template>
          <template v-else>
            <div>{{ row.className || '未分班' }}<div class="details">{{ row.academicTerm || '学期待定' }}</div></div>
            <div>学生 {{ row.studentCount ?? 0 }} 人</div>
          </template>
        </article>
        <el-empty v-if="!visibleRows.length && !(custom ? loading || listError : teachingLoading || setupError)"
          :image-size="72" :description="hasFilter ? '没有匹配的课程' : custom ? '暂无自建课' : '暂无任教班级'" />
      </div>
      <footer class="pager">
        <span>共 {{ filtered.length }} 门</span>
        <el-pagination v-model:current-page="page" v-model:page-size="pageSize" :page-sizes="[5, 10, 20]"
          :total="filtered.length" :pager-count="5" layout="sizes, prev, pager, next" background />
      </footer>
    </section>

    <el-dialog v-model="open" :title="editId ? '编辑自建课' : '创建自建课'" width="min(500px, 94vw)" destroy-on-close
      :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving">
      <el-form :model="form" label-position="top" :disabled="saving" @submit.prevent="save">
        <CourseFields v-model:name="form.courseName" v-model:college="form.college" v-model:credit="form.credit"
          v-model:source="form.sourceCatalogId" :templates="templates" :colleges="colleges" @template="fillTemplate" />
        <el-form-item label="学科" required>
          <el-select v-model="form.subjectType" placeholder="选择学科">
            <el-option v-for="(subject, index) in courseSubjects" :key="subject" :label="subject" :value="index + 1" />
          </el-select>
        </el-form-item>
        <el-form-item label="课程简介">
          <el-input v-model="form.intro" type="textarea" :rows="4" maxlength="2000" />
        </el-form-item>
        <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>
        <el-button type="primary" native-type="submit" :loading="saving">
          {{ editId ? '保存修改' : '保存草稿' }}
        </el-button>
      </el-form>
    </el-dialog>
  </EnrollmentWorkspace>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import EnrollmentWorkspace from '@/components/EnrollmentWorkspace.vue'
import { courseSubjects, createCustomCourse, listCustomCourses, setCoursePublication, updateCustomCourse } from '@/api/v1/courses'
import CourseFields from '@/components/CourseFields.vue'
import { enrollmentError, listColleges, listTeachingCourses, listCourseTemplates } from '@/api/v1/enrollment'

const router = useRouter()
const teaching = ref([])
const templates = ref([])
const colleges = ref([])
const college = ref('')
const setupError = ref('')

function fillTemplate(item) {
  form.subjectType = item.subjectType || 6
  form.intro = (item.intro || '').slice(0, 2000)
}

const blankForm = () => ({ sourceCatalogId: null, credit: null, courseName: '', subjectType: null, college: '', intro: '' })
const form = reactive(blankForm())
const courses = ref([])
const open = ref(false)
const editId = ref(null)
const saving = ref(false)
const publishing = reactive(new Set())
const loading = ref(false)
const listError = ref('')
const formError = ref('')
let lastSubmission

const custom = ref(true)
const teachingLoading = ref(true)
const keyword = ref('')
const status = ref('')
const page = ref(1)
const pageSize = ref(5)
const hasFilter = computed(() => keyword.value.trim() || (custom.value ? status.value : college.value))
const filtered = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return (custom.value ? courses.value : teaching.value).filter(row => {
    if (custom.value) {
      if (status.value && Boolean(row.publishedAt) !== (status.value === 'published')) return false
    } else if (college.value && row.college?.trim() !== college.value) return false
    return [row.courseName, custom.value ? row.courseCode : row.className]
      .some(value => String(value ?? '').toLowerCase().includes(query))
  })
})
const visibleRows = computed(() => filtered.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
watch(custom, () => { keyword.value = '' })
watch([custom, keyword, status, college, pageSize], () => { page.value = 1 })
watch(() => filtered.value.length, total => {
  page.value = Math.min(page.value, Math.max(1, Math.ceil(total / pageSize.value)))
})

async function loadCourses() {
  loading.value = true
  listError.value = ''
  try {
    courses.value = await listCustomCourses()
  } catch (error) {
    listError.value = enrollmentError(error)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editId.value = null
  Object.assign(form, blankForm())
  formError.value = ''
  lastSubmission = null
  open.value = true
}

function openEdit(row) {
  editId.value = row.id
  Object.assign(form, {
    courseName: row.courseName || '',
    subjectType: row.subjectType,
    college: row.college || '',
    credit: row.credit == null ? null : Number(row.credit),
    intro: row.intro || ''
  })
  formError.value = ''
  open.value = true
}

function goKnowledge(row) {
  router.push({
    path: '/teacher/knowledge-points',
    query: { courseId: row.id, customCourse: 1, group: 'kb' }
  })
}

function goDetail(row) {
  router.push(`/teacher/custom-courses/${row.id}`)
}

async function togglePublication(row) {
  if (publishing.has(row.id)) return
  publishing.add(row.id)
  try {
    const published = !row.publishedAt
    const updated = await setCoursePublication(row.id, published)
    ElMessage.success(published ? '课程已发布，学生可在课程中心查看' : '课程已下架')
    if (updated) Object.assign(row, updated)
    await loadCourses()
  } catch (error) {
    ElMessage.error(enrollmentError(error))
  } finally {
    publishing.delete(row.id)
  }
}

async function copyCourseCode(code) {
  if (!code) return
  try {
    await navigator.clipboard.writeText(code)
    ElMessage.success('课程号已复制：' + code)
  } catch (e) {
    ElMessage.warning('请手动复制课程号：' + code)
  }
}

function newRequestId() {
  if (crypto.randomUUID) return crypto.randomUUID()
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-')
}

async function save() {
  if (saving.value) return
  formError.value = ''
  const courseName = form.courseName.trim()
  if (!courseName || !form.subjectType || !form.college || form.credit == null) {
    formError.value = '请填写课程名称并选择学院、学分和学科。'
    return
  }
  saving.value = true
  const payload = { ...form, courseName }
  try {
    if (editId.value) {
      await updateCustomCourse(editId.value, payload)
      open.value = false
      ElMessage.success('课程修改已保存')
      await loadCourses()
    } else {
      const signature = JSON.stringify(payload)
      if (lastSubmission?.signature !== signature) lastSubmission = { signature, requestId: newRequestId() }
      const course = await createCustomCourse({ ...payload, requestId: lastSubmission.requestId })
      open.value = false
      ElMessage.success('草稿已保存')
      custom.value = true
      keyword.value = ''
      status.value = ''
      page.value = 1
      courses.value = [course, ...courses.value.filter(item => item.id !== course.id)]
      await loadCourses()
    }
  } catch (error) {
    formError.value = enrollmentError(error)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  listTeachingCourses().then(rows => { teaching.value = rows })
    .catch(error => { setupError.value = enrollmentError(error) })
    .finally(() => { teachingLoading.value = false })
  loadCourses()
  for (const [target, fetchRows] of [[templates, listCourseTemplates], [colleges, listColleges]]) {
    fetchRows().then(rows => { target.value = rows }).catch(error => { setupError.value = enrollmentError(error) })
  }
})
</script>

<style scoped>
.course-panel { container-type: inline-size; }
.course-heading, .course-tabs, .filters, .title-line, .course-code, .details, .pager {
  display: flex; align-items: center; flex-wrap: wrap; gap: 10px;
}
.course-heading, .pager { justify-content: space-between; }
.course-tabs button {
  background: transparent; border: 0; border-bottom: 2px solid transparent; padding: 10px 4px;
  color: var(--el-text-color-regular); font: inherit; font-weight: 600; cursor: pointer;
}
.course-tabs button[aria-pressed=true] { color: var(--el-color-primary); border-color: currentColor; }
.course-tabs span { font-size: 13px; padding: 2px 7px; background: var(--el-fill-color-light); border-radius: 12px; }
.filters { margin: 16px 0; }
.filters .el-input { flex: 1 1 200px; }
.filters .el-select { width: 150px; }
.course-list { min-height: 96px; }
.course-row {
  display: grid; grid-template-columns: minmax(0, 1fr) minmax(225px, 33%) 155px;
  gap: 20px; align-items: center; padding: 15px 4px; border-top: 1px solid var(--el-border-color-lighter);
  overflow-wrap: anywhere;
}
.title-line h3 { margin: 0; font-size: 16px; line-height: 1.4; }
.details, .course-code, .pager, .metrics dt { color: var(--el-text-color-secondary); font-size: 13px; }
.details:not(:empty), .course-code { margin-top: 5px; }
.course-code strong { color: var(--el-text-color-primary); font-variant-numeric: tabular-nums; letter-spacing: 1px; }
.metrics { margin: 0; display: grid; grid-template-columns: repeat(4, 1fr); text-align: center; }
.metrics dd { margin: 6px 0 0; font-weight: 600; }
.row-actions { display: grid; grid-template-columns: auto auto; gap: 10px; }
.row-actions :deep(.el-button + .el-button) { margin-left: 0; }
.pager { padding-top: 16px; border-top: 1px solid var(--el-border-color-lighter); }
.pager :deep(.el-pagination) { max-width: 100%; flex-wrap: wrap; row-gap: 10px; }
.form-error { color: var(--el-color-danger); }
@container (max-width: 680px) {
  .course-row { grid-template-columns: 1fr; gap: 14px; }
  .metrics { text-align: left; }
  .row-actions { display: flex; flex-wrap: wrap; justify-content: space-between; }
  .pager :deep(.el-pagination__sizes) { width: 100%; margin: 0; }
}
</style>
