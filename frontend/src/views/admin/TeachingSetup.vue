<template>
  <EnrollmentWorkspace title="课程与班级管理" back="/admin">
    <section class="enrollment-panel">
      <el-alert v-if="error" class="enrollment-alert" :title="error" type="error" :closable="false" show-icon />
      <el-tabs v-model="tab">
        <el-tab-pane label="班级管理" name="classes">
          <div class="enrollment-toolbar">
            <el-button type="primary" @click="openForm('class')">创建班级</el-button>
            <el-button :loading="busy" @click="load">刷新</el-button>
          </div>
          <el-table v-loading="busy" :data="classes" row-key="id" empty-text="暂无班级">
            <el-table-column prop="classCode" label="班级编号" min-width="110" />
            <el-table-column prop="className" label="班级名称" min-width="150" />
            <el-table-column label="班主任" min-width="110">
              <template #default="{ row }">{{ row.ownerTeacherName || '未设置' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="85">
              <template #default="{ row }">{{ row.status === 1 ? '正常' : '停用' }}</template>
            </el-table-column>
            <el-table-column label="成员" width="125">
              <template #default="{ row }">
                <el-button link type="primary" @click="openRoster(row)">查看与分配</el-button>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="danger" :disabled="removing || busy" @click="remove(row, 'class')">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="课程目录" name="courses">
          <div class="enrollment-toolbar">
            <el-button type="primary" @click="openForm('catalog')">新建课程</el-button>
            <el-button :loading="busy" @click="load">刷新</el-button>
          </div>
          <el-table v-loading="busy" :data="catalog" row-key="id" empty-text="暂无课程">
            <el-table-column prop="courseCode" label="课程编号" min-width="100" />
            <el-table-column prop="courseName" label="课程名称" min-width="130" />
            <el-table-column prop="college" label="学院" min-width="110" />
            <el-table-column prop="credit" label="学分" width="85" />
            <el-table-column label="状态" width="85">
              <template #default="{ row }">{{ row.status === 1 ? '正常' : '停用' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="110">
              <template #default="{ row }">
                <el-button link type="primary" :disabled="row.status !== 1" @click="openForm('offering', row)">安排开课</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="开课管理" name="offerings">
          <div class="enrollment-toolbar">
            <el-button type="primary" :disabled="!activeCatalog.length" @click="openForm('offering')">安排开课</el-button>
            <el-button :loading="busy" @click="load">刷新</el-button>
          </div>
          <el-table v-loading="busy" :data="courses" row-key="id" empty-text="暂无开课记录">
            <el-table-column prop="courseCode" label="课程编号" min-width="100" />
            <el-table-column prop="courseName" label="课程名称" min-width="130" />
            <el-table-column label="学期" min-width="125">
              <template #default="{ row }">{{ row.academicTerm || '未填写' }}</template>
            </el-table-column>
            <el-table-column label="开课班级" min-width="120">
              <template #default="{ row }">{{ row.className || '未分配' }}</template>
            </el-table-column>
            <el-table-column label="任课老师" min-width="110">
              <template #default="{ row }">{{ row.teacherName || '未分配' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="85">
              <template #default="{ row }">{{ row.status === 1 ? '正常' : '停开' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="115">
              <template #default="{ row }">
                <el-button link type="primary" @click="openForm('assignment', row)">调整分配</el-button>
                <el-button link type="danger" :disabled="removing || busy" @click="remove(row, 'course')">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="formOpen" :title="formTitle" width="min(94vw, 490px)" :before-close="closeWhenIdle"
      destroy-on-close>
      <el-alert v-if="formError" class="enrollment-alert" :title="formError" type="error" :closable="false" show-icon />
      <el-form label-position="top" @submit.prevent="saveForm">
        <template v-if="mode === 'class' || mode === 'catalog'">
          <el-form-item :label="mode === 'class' ? '班级编号' : '课程编号'" required>
            <el-input v-model="form.code" maxlength="32" />
          </el-form-item>
          <el-form-item :label="mode === 'class' ? '班级名称' : '课程名称'" required>
            <el-input v-model="form.name" :maxlength="mode === 'class' ? 50 : 100" />
          </el-form-item>
        </template>
        <template v-if="mode === 'catalog'">
          <el-form-item label="学院">
            <el-input v-model="form.college" maxlength="100" />
          </el-form-item>
          <el-form-item label="学分">
            <el-input-number v-model="form.credit" :min="0" :max="99.9" :precision="1" :step="0.5" />
          </el-form-item>
          <el-form-item label="课程类别">
            <el-select v-model="form.courseCategory">
              <el-option v-for="(label, index) in courseCategories" :key="label" :label="label" :value="index + 1" />
            </el-select>
          </el-form-item>
          <el-form-item label="学科门类">
            <el-select v-model="form.subjectType">
              <el-option v-for="(label, index) in subjectTypes" :key="label" :label="label" :value="index + 1" />
            </el-select>
          </el-form-item>
          <el-form-item label="封面链接">
            <el-input v-model="form.coverUrl" maxlength="255" />
          </el-form-item>
          <el-form-item label="简介">
            <el-input v-model="form.intro" type="textarea" maxlength="16000" />
          </el-form-item>
        </template>
        <template v-if="mode === 'offering'">
          <el-form-item label="课程" required>
            <el-select v-model="form.catalogId" filterable placeholder="选择课程主档">
              <el-option v-for="item in activeCatalog" :key="item.id" :value="item.id"
                :label="`${item.courseName}（${item.courseCode}）`" />
            </el-select>
          </el-form-item>
          <el-form-item label="学期">
            <el-input v-model="form.academicTerm" maxlength="32" placeholder="例如 2026 年秋季" />
          </el-form-item>
        </template>
        <el-form-item v-if="hasCourseAssignment" label="开课班级" required>
          <el-select v-model="form.classId" filterable placeholder="选择开课班级" style="width: 100%">
            <el-option v-for="item in activeClasses" :key="item.id" :value="item.id"
              :label="`${item.className}（${item.classCode}）`" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="mode !== 'catalog'" :label="mode === 'class' ? '班主任' : '任课老师'"
          :required="hasCourseAssignment">
          <EnrollmentAccountSelect :key="mode" v-model="form.teacherId" teachers :initial-account="initialTeacher" />
        </el-form-item>
        <el-button @click="formOpen = false" :disabled="saving">取消</el-button>
        <el-button type="primary" native-type="submit" :loading="saving">保存</el-button>
      </el-form>
    </el-dialog>

    <el-dialog v-model="rosterOpen" :title="`${rosterClass?.className || ''} · 学生名单`"
      width="min(94vw, 610px)" :before-close="closeWhenIdle" destroy-on-close>
      <el-alert v-if="rosterError" class="enrollment-alert" :title="rosterError" type="error" :closable="false" show-icon />
      <el-form v-if="rosterClass?.status === 1" label-position="top" @submit.prevent="saveStudents">
        <el-form-item label="选择要直接加入班级的学生">
          <EnrollmentAccountSelect :key="rosterClass.id" v-model="selectedStudents" multiple />
        </el-form-item>
        <el-button type="primary" native-type="submit" :disabled="!selectedStudents.length" :loading="saving">
          分配学生
        </el-button>
      </el-form>
      <el-table v-loading="rosterLoading" :data="roster" row-key="id" empty-text="暂无学生" max-height="330"
        style="margin-top: 15px">
        <el-table-column prop="userNo" label="学号" />
        <el-table-column prop="realName" label="姓名" />
      </el-table>
    </el-dialog>
  </EnrollmentWorkspace>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import EnrollmentAccountSelect from '@/components/EnrollmentAccountSelect.vue'
import EnrollmentWorkspace from '@/components/EnrollmentWorkspace.vue'
import {
  assignCourse, assignStudents, createClass, createCourseCatalog, createCourseOffering, enrollmentError,
  deleteClass, deleteCourse, listAdminClasses, listAdminCourses, listClassStudents, listCourseCatalog
} from '@/api/v1/enrollment'
import { withAction } from '@/utils/trace'

const route = useRoute()
const tab = ref('classes')
const busy = ref(false)
const error = ref('')
const classes = ref([])
const courses = ref([])
const catalog = ref([])
const removing = ref(false)
const activeClasses = computed(() => classes.value.filter((item) => item.status === 1))
const activeCatalog = computed(() => catalog.value.filter((item) => item.status === 1))
const courseCategories = ['公共课', '专业课', '选修课']
const subjectTypes = ['理工', '文史', '经管', '艺术', '教育', '其他']

const formOpen = ref(false)
const mode = ref('class')
const form = reactive({
  id: null, code: '', name: '', college: '', credit: null, courseCategory: 1, subjectType: 6,
  coverUrl: '', intro: '', catalogId: null, academicTerm: '', classId: null, teacherId: null
})
const formError = ref('')
const initialTeacher = ref(null)
const hasCourseAssignment = computed(() => mode.value === 'offering' || mode.value === 'assignment')
const formTitle = computed(() => ({
  class: '创建班级', catalog: '新建课程', offering: '安排开课', assignment: '调整开课分配'
})[mode.value])

const rosterOpen = ref(false)
const rosterClass = ref(null)
const roster = ref([])
const selectedStudents = ref([])
const rosterError = ref('')
const rosterLoading = ref(false)
const saving = ref(false)
let rosterVersion = 0

async function load() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  const [classResult, courseResult, catalogResult] = await Promise.allSettled([
    listAdminClasses(), listAdminCourses(), listCourseCatalog()
  ])
  if (classResult.status === 'fulfilled') classes.value = classResult.value
  if (courseResult.status === 'fulfilled') courses.value = courseResult.value
  if (catalogResult.status === 'fulfilled') catalog.value = catalogResult.value
  const failed = [classResult, courseResult, catalogResult].find((result) => result.status === 'rejected')
  if (failed) error.value = enrollmentError(failed.reason)
  busy.value = false
}

async function remove(row, kind) {
  if (removing.value || busy.value) return
  const isClass = kind === 'class'
  const label = isClass ? '班级' : '开课记录'
  const name = isClass ? row.className : [row.courseName, row.className, row.academicTerm].filter(Boolean).join(' · ')
  const detail = isClass ? '班级将从列表移除，待审批的入班申请将关闭。' : '这次开课将从列表移除。'
  removing.value = true
  try {
    await ElMessageBox.confirm(`确定删除${label}「${name}」吗？${detail}`, `删除${label}`, {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      async beforeClose(action, dialog, done) {
        if (dialog.confirmButtonLoading) return
        if (action !== 'confirm') {
          done()
          return
        }
        dialog.confirmButtonLoading = true
        try {
          await (isClass ? deleteClass(row.id) : deleteCourse(row.id))
          const rows = isClass ? classes : courses
          rows.value = rows.value.filter((item) => item.id !== row.id)
          ElMessage.success(`已删除${label}`)
        } catch (failure) {
          ElMessage.error(enrollmentError(failure))
        } finally {
          dialog.confirmButtonLoading = false
          done()
        }
      }
    })
  } catch (failure) {
    if (failure !== 'cancel' && failure !== 'close') ElMessage.error(enrollmentError(failure))
  } finally {
    removing.value = false
  }
}

function openForm(kind, row = null) {
  mode.value = kind
  formError.value = ''
  const course = kind === 'assignment' ? row : null
  Object.assign(form, {
    id: course?.id ?? null,
    code: '',
    name: '',
    college: '',
    credit: null,
    courseCategory: 1,
    subjectType: 6,
    coverUrl: '',
    intro: '',
    catalogId: kind === 'offering' ? row?.id ?? null : null,
    academicTerm: '',
    classId: activeClasses.value.some((item) => item.id === course?.classId) ? course.classId : null,
    teacherId: course?.teacherName ? course.teacherId : null
  })
  initialTeacher.value = form.teacherId ? { id: form.teacherId, realName: course.teacherName } : null
  formOpen.value = true
}

function closeWhenIdle(done) {
  if (!saving.value) done()
}

async function saveForm() {
  if (saving.value) return
  formError.value = ''
  const code = form.code.trim()
  const name = form.name.trim()
  if (!hasCourseAssignment.value && (!code || !name)) {
    formError.value = '请填写编号和名称'
    return
  }
  if (mode.value === 'offering' && !form.catalogId) {
    formError.value = '请选择课程'
    return
  }
  if (hasCourseAssignment.value && (!form.classId || !form.teacherId)) {
    formError.value = '请选择开课班级和任课老师'
    return
  }
  saving.value = true
  try {
    // 一次「保存」= 一次动作：写入 + 随后的三路刷新共用一个 traceId（T08）
    await withAction(async () => {
      const binding = { classId: form.classId, teacherId: form.teacherId }
      if (mode.value === 'class') {
        await createClass({ classCode: code, className: name, ownerTeacherId: form.teacherId || null })
      } else if (mode.value === 'catalog') {
        await createCourseCatalog({
          courseCode: code, courseName: name, college: form.college.trim() || null, credit: form.credit,
          courseCategory: form.courseCategory, subjectType: form.subjectType,
          coverUrl: form.coverUrl.trim() || null, intro: form.intro.trim() || null
        })
      } else if (mode.value === 'offering') {
        await createCourseOffering({ catalogId: form.catalogId, academicTerm: form.academicTerm.trim() || null, ...binding })
        tab.value = 'offerings'
      } else {
        await assignCourse(form.id, binding)
      }
      formOpen.value = false
      ElMessage.success('已保存')
      await load()
    })
  } catch (failure) {
    formError.value = enrollmentError(failure)
  } finally {
    saving.value = false
  }
}

function openRoster(row) {
  rosterClass.value = row
  roster.value = []
  selectedStudents.value = []
  rosterError.value = ''
  rosterOpen.value = true
  loadRoster(row.id)
}

async function loadRoster(id) {
  const version = ++rosterVersion
  rosterLoading.value = true
  try {
    const students = await listClassStudents(id)
    if (version === rosterVersion) roster.value = students
  } catch (failure) {
    if (version === rosterVersion) rosterError.value = enrollmentError(failure)
  } finally {
    if (version === rosterVersion) rosterLoading.value = false
  }
}

async function saveStudents() {
  if (saving.value || !selectedStudents.value.length) return
  rosterError.value = ''
  saving.value = true
  const id = rosterClass.value.id
  try {
    // 一次「加入班级」= 一次动作：写入 + 刷新名单共用一个 traceId
    await withAction(async () => {
      await assignStudents(id, selectedStudents.value)
      selectedStudents.value = []
      ElMessage.success('已将选中的学生加入班级')
      await loadRoster(id)
    })
  } catch (failure) {
    rosterError.value = enrollmentError(failure)
  } finally {
    saving.value = false
  }
}

watch(() => route.query.tab, (value) => {
  tab.value = ['courses', 'offerings'].includes(value) ? value : 'classes'
}, { immediate: true })
onMounted(load)
</script>
