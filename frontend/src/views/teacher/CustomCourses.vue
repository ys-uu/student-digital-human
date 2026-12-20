<template>
  <EnrollmentWorkspace title="教学课程" back="/teacher?group=kb">
    <section class="enrollment-panel" style="margin-bottom: 20px">
      <div class="course-heading">
        <h2>我教的课</h2>
        <el-select v-model="college" filterable clearable placeholder="全部学院" aria-label="开课学院" style="width:180px">
          <el-option v-for="item in colleges" :key="item" :value="item" />
        </el-select>
      </div>
      <el-alert v-if="setupError" type="error" :title="setupError" :closable="false" />
      <el-table :data="teaching.filter(row => !college || row.college?.trim() === college)" row-key="id" empty-text="暂无任教班级">
        <el-table-column prop="courseName" label="课程名称" min-width="140" />
        <el-table-column prop="college" label="开课学院" min-width="120" />
        <el-table-column prop="credit" label="学分" width="65" />
        <el-table-column prop="className" label="教学班" min-width="140" />
        <el-table-column prop="academicTerm" label="学期" min-width="110" />
        <el-table-column prop="studentCount" label="学生人数" width="90" />
      </el-table>
    </section>
    <section class="enrollment-panel">
      <div class="course-heading">
        <h2>我的自建课</h2>
        <el-button type="primary" @click="openCreate">创建自建课</el-button>
      </div>
      <el-alert v-if="listError" :title="listError" type="error" :closable="false" show-icon />
      <el-table v-loading="loading" :data="courses" row-key="id" empty-text="暂无自建课">
        <el-table-column prop="courseName" label="课程名称" min-width="150" />
        <el-table-column label="课程号" width="140">
          <template #default="{ row }">
            <span class="course-code">{{ row.courseCode }}</span>
            <el-button link type="primary" @click.stop="copyCourseCode(row.courseCode)">复制</el-button>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.publishedAt ? 'success' : 'info'" size="small">
              {{ row.publishedAt ? '已发布' : '未发布' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="college" label="学院" min-width="110" />
        <el-table-column prop="credit" label="学分" width="65" />
        <el-table-column label="学科" min-width="80">
          <template #default="{ row }">{{ courseSubjects[row.subjectType - 1] }}</template>
        </el-table-column>
        <el-table-column prop="chapterCount" label="章节" width="70" align="center" />
        <el-table-column prop="knowledgePointCount" label="知识点" width="80" align="center" />
        <el-table-column prop="classCount" label="班级" width="70" align="center" />
        <el-table-column prop="studentCount" label="学生" width="70" align="center" />
        <el-table-column label="操作" min-width="290">
          <template #default="{ row }">
            <div class="row-actions" @click.stop>
              <el-button type="primary" link @click="goDetail(row)">班级与任务</el-button>
              <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
              <el-button type="primary" link @click="goKnowledge(row)">知识点维护</el-button>
              <el-button v-if="!row.publishedAt" type="success" link :loading="publishing.has(row.id)"
                @click="togglePublication(row)">发布</el-button>
              <el-button v-else type="warning" link :loading="publishing.has(row.id)"
                @click="togglePublication(row)">下架</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <p class="table-tip">
        课程归属教师，每门课有唯一课程号：点击「发布」后课程进入学生端课程中心展示；学生可输入课程号或课程名称查找课程并申请加入其教学班，也可以在「班级与入班申请」中凭班级号申请加入。
      </p>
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
import { onMounted, reactive, ref } from 'vue'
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

function handleRowClick(row) {
  if (row) openEdit(row)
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
      courses.value = [course, ...courses.value.filter((item) => item.id !== course.id)].slice(0, 20)
      await loadCourses()
    }
  } catch (error) {
    formError.value = enrollmentError(error)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  loadCourses()
  for (const [target, fetchRows] of [[teaching, listTeachingCourses], [templates, listCourseTemplates], [colleges, listColleges]]) {
    fetchRows().then(rows => { target.value = rows }).catch(error => { setupError.value = enrollmentError(error) })
  }
})
</script>

<style scoped>
.course-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.course-heading h2 { margin: 0; }
.form-error { color: var(--el-color-danger); }
.course-code { font-weight: 600; letter-spacing: 0.5px; }
.course-link { color: var(--el-color-primary); cursor: pointer; }
.row-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.row-actions :deep(.el-button + .el-button) { margin-left: 0; }
.table-tip { margin: 10px 0 0; font-size: var(--text-xs); color: var(--el-text-color-secondary); }
:deep(.clickable-row) { cursor: pointer; }
</style>
