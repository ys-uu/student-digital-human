<template>
  <EnrollmentWorkspace title="自建课程" back="/admin">
    <section class="enrollment-panel">
      <div class="course-heading">
        <h2>我的自建课</h2>
        <el-button type="primary" @click="openCreate">创建自建课</el-button>
      </div>
      <el-alert v-if="listError" :title="listError" type="error" :closable="false" show-icon />
      <el-table
        v-loading="loading"
        :data="courses"
        row-key="id"
        empty-text="暂无自建课"
        row-class-name="clickable-row"
        @row-click="handleRowClick"
      >
        <el-table-column label="课程名称" min-width="150">
          <template #default="{ row }">
            <span class="course-link">{{ row.courseName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="学科" min-width="80">
          <template #default="{ row }">{{ courseSubjects[row.subjectType - 1] }}</template>
        </el-table-column>
        <el-table-column label="状态" min-width="100">
          <template #default="{ row }">
            <el-tag :type="row.publishedAt ? 'success' : 'info'">{{ row.publishedAt ? '已发布' : '草稿' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="230">
          <template #default="{ row }">
            <div class="row-actions" @click.stop>
              <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
              <el-button type="primary" link @click="goKnowledge(row)">知识点维护</el-button>
              <el-button v-if="!row.publishedAt" type="primary" link :loading="updating.has(row.id)" @click="updatePublication(row, true)">
                发布给学生
              </el-button>
              <el-popconfirm v-else title="下架后，学生将无法查看该课程。确定下架？" @confirm="updatePublication(row, false)">
                <template #reference>
                  <el-button type="danger" link :loading="updating.has(row.id)">下架</el-button>
                </template>
              </el-popconfirm>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <p class="table-tip">点击课程行可进入编辑界面；课程发布后学生才能看到。</p>
    </section>

    <el-dialog v-model="open" :title="editId ? '编辑自建课' : '创建自建课'" width="min(500px, 94vw)" destroy-on-close
      :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving">
      <el-form :model="form" label-position="top" :disabled="saving" @submit.prevent="save">
        <el-form-item label="课程名称" required>
          <el-input v-model="form.courseName" maxlength="100" />
        </el-form-item>
        <el-form-item label="学科" required>
          <el-select v-model="form.subjectType" placeholder="选择学科">
            <el-option v-for="(subject, index) in courseSubjects" :key="subject" :label="subject" :value="index + 1" />
          </el-select>
        </el-form-item>
        <el-form-item label="学院">
          <el-input v-model="form.college" maxlength="100" />
        </el-form-item>
        <el-form-item label="学分">
          <el-input-number v-model="form.credit" :min="0" :max="99.9" :step="0.5" :precision="1" />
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
import {
  courseSubjects,
  createCustomCourse,
  listCustomCourses,
  setCoursePublication,
  updateCustomCourse
} from '@/api/v1/courses'
import { enrollmentError } from '@/api/v1/enrollment'

const router = useRouter()
const blankForm = () => ({ courseName: '', subjectType: null, college: '', credit: null, intro: '' })
const form = reactive(blankForm())
const courses = ref([])
const open = ref(false)
const editId = ref(null)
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
    query: { courseId: row.id, customCourse: 1 }
  })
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
  if (!courseName || !form.subjectType) {
    formError.value = '请填写课程名称并选择学科。'
    return
  }
  saving.value = true
  const payload = { ...form, courseName }
  try {
    if (editId.value) {
      const updated = await updateCustomCourse(editId.value, payload)
      open.value = false
      ElMessage.success('课程修改已保存')
      courses.value = courses.value.map((item) => (item.id === updated.id ? updated : item))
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

onMounted(loadCourses)
</script>

<style scoped>
.course-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.course-heading h2 { margin: 0; }
.form-error { color: var(--el-color-danger); }
.course-link { color: var(--el-color-primary); cursor: pointer; }
.row-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.row-actions :deep(.el-button + .el-button) { margin-left: 0; }
.table-tip { margin: 10px 0 0; font-size: 12px; color: var(--el-text-color-secondary); }
:deep(.clickable-row) { cursor: pointer; }
</style>
