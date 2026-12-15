<template>
  <EnrollmentWorkspace title="教学课程" back="/admin">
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
        <el-table-column prop="college" label="学院" min-width="110" />
        <el-table-column prop="credit" label="学分" width="65" />
        <el-table-column label="学科" min-width="80">
          <template #default="{ row }">{{ courseSubjects[row.subjectType - 1] }}</template>
        </el-table-column>
        <el-table-column label="状态" min-width="100">
          <template #default="{ row }">
            <el-tag :type="row.publishedAt ? 'success' : 'info'">{{ row.publishedAt ? '已发布' : '草稿' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="115">
          <template #default="{ row }">
            <el-button v-if="!row.publishedAt" type="primary" link :loading="updating.has(row.id)" @click="updatePublication(row, true)">
              发布给学生
            </el-button>
            <el-popconfirm v-else title="下架后，学生将无法查看该课程。确定下架？" @confirm="updatePublication(row, false)">
              <template #reference>
                <el-button type="danger" link :loading="updating.has(row.id)">下架</el-button>
              </template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="open" title="创建自建课" width="min(500px, 94vw)" destroy-on-close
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
        <el-button type="primary" native-type="submit" :loading="saving">保存草稿</el-button>
      </el-form>
    </el-dialog>
  </EnrollmentWorkspace>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import EnrollmentWorkspace from '@/components/EnrollmentWorkspace.vue'
import { courseSubjects, createCustomCourse, listCustomCourses, setCoursePublication } from '@/api/v1/courses'
import CourseFields from '@/components/CourseFields.vue'
import { enrollmentError, listColleges, listTeachingCourses, listCourseTemplates } from '@/api/v1/enrollment'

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
const saving = ref(false)
const loading = ref(false)
const listError = ref('')
const formError = ref('')
const updating = reactive(new Set())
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
  Object.assign(form, blankForm())
  formError.value = ''
  lastSubmission = null
  open.value = true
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
  const signature = JSON.stringify(payload)
  if (lastSubmission?.signature !== signature) lastSubmission = { signature, requestId: newRequestId() }
  try {
    const course = await createCustomCourse({ ...payload, requestId: lastSubmission.requestId })
    open.value = false
    ElMessage.success('草稿已保存')
    courses.value = [course, ...courses.value.filter((item) => item.id !== course.id)].slice(0, 20)
    await loadCourses()
  } catch (error) {
    formError.value = enrollmentError(error)
  } finally {
    saving.value = false
  }
}

async function updatePublication(course, published) {
  if (updating.has(course.id)) return
  updating.add(course.id)
  try {
    const updated = await setCoursePublication(course.id, published)
    courses.value = courses.value.map((item) => item.id === updated.id ? updated : item)
    ElMessage.success(published ? '已发布给学生' : '课程已下架')
  } catch (error) {
    ElMessage.error(enrollmentError(error))
  } finally {
    updating.delete(course.id)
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
</style>
