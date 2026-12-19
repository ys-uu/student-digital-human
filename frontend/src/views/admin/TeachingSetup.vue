<template>
  <EnrollmentWorkspace :embedded="embedded" title="课程与班级管理" back="/admin?group=course">
    <section class="enrollment-panel">
      <el-alert v-if="error" class="enrollment-alert" :title="error" type="error" :closable="false" show-icon />
      <el-select v-model="college" clearable filterable placeholder="全部学院" aria-label="按学院筛选" style="max-width:260px">
        <el-option v-for="item in colleges" :key="item" :value="item" />
      </el-select>
      <el-tabs v-model="tab">
        <el-tab-pane label="班级管理" name="classes">
          <div class="enrollment-toolbar">
            <el-button type="primary" @click="openForm('class')">创建班级</el-button>
            <el-button :loading="busy" @click="load">刷新</el-button>
          </div>
          <el-table v-loading="busy" :data="byCollege(classes)" row-key="id" empty-text="暂无班级">
            <el-table-column prop="classCode" label="班级编号" min-width="110" />
            <el-table-column prop="className" label="班级名称" min-width="150" />
            <el-table-column prop="college" label="学院" min-width="110" />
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
          <el-table v-loading="busy" :data="byCollege(catalog)" row-key="id" empty-text="暂无课程">
            <el-table-column prop="courseCode" label="课程编号" min-width="100" />
            <el-table-column prop="courseName" label="课程名称" min-width="130" />
            <el-table-column prop="college" label="学院" min-width="110" />
            <el-table-column prop="credit" label="学分" width="85" />
            <el-table-column label="状态" width="85">
              <template #default="{ row }">{{ row.status === 1 ? '正常' : '停用' }}</template>
            </el-table-column>
            <el-table-column label="授课教师" min-width="130">
              <template #default="{ row }">
                <el-button link type="primary" :disabled="!staffReady" @click="openForm('staff', row)">
                  {{ teachersFor(row.id).map(item => item.realName).join('、') || '指定教师' }}
                </el-button>
              </template>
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
          <el-table v-loading="busy" :data="byCollege(courses)" row-key="id" empty-text="暂无开课记录">
            <el-table-column prop="courseCode" label="课程编号" min-width="100" />
            <el-table-column prop="courseName" label="课程名称" min-width="130" />
            <el-table-column prop="college" label="开课学院" min-width="110" />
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
        <template v-if="mode === 'class'">
          <el-form-item label="班级编号" required><el-input v-model="form.code" maxlength="32" /></el-form-item>
          <el-form-item label="班级名称" required><el-input v-model="form.name" maxlength="50" /></el-form-item>
          <el-form-item label="所属学院" required>
            <el-select v-model="form.college" filterable placeholder="选择已有学院">
              <el-option v-for="item in colleges" :key="item" :value="item" />
            </el-select>
          </el-form-item>
        </template>
        <template v-if="mode === 'catalog'">
          <CourseFields v-model:name="form.name" v-model:college="form.college" v-model:credit="form.credit"
            :templates="courseTemplates" :colleges="colleges" @template="fillTemplate" />
          <el-form-item label="课程编号"><el-input disabled placeholder="保存时自动生成" /></el-form-item>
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
        <el-form-item v-if="mode === 'catalog' || mode === 'staff'" label="可授课教师（可多选）">
          <EnrollmentAccountSelect v-model="form.teacherIds" teachers multiple :initial-accounts="teachersFor(form.id)" />
        </el-form-item>
        <template v-if="mode === 'offering'">
          <el-form-item label="课程" required>
            <el-select v-model="form.catalogId" @change="form.teacherId = null" filterable placeholder="选择课程主档">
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
        <el-form-item v-if="mode === 'class' || hasCourseAssignment" :label="mode === 'class' ? '班主任' : '任课老师'"
          :required="hasCourseAssignment">
          <EnrollmentAccountSelect v-if="mode === 'class'" v-model="form.teacherId" teachers />
          <el-select v-else v-model="form.teacherId" filterable :disabled="!form.catalogId"
            placeholder="选择该课程的授课教师" no-data-text="请先在课程目录指定教师">
            <el-option v-for="t in teachersFor(form.catalogId)" :key="t.id" :value="t.id"
              :label="t.realName + ' · ' + t.userNo" />
          </el-select>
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
import CourseFields from '@/components/CourseFields.vue'
import EnrollmentAccountSelect from '@/components/EnrollmentAccountSelect.vue'
import EnrollmentWorkspace from '@/components/EnrollmentWorkspace.vue'
import {
  listColleges, listCatalogTeachers, setCatalogTeachers,
  assignCourse, assignStudents, createClass, createCourseCatalog, createCourseOffering, enrollmentError,
  deleteClass, deleteCourse, listAdminClasses, listAdminCourses, listClassStudents, listCourseCatalog
} from '@/api/v1/enrollment'
import { withAction } from '@/utils/trace'

const props = defineProps({ embedded: Boolean })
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
const courseTemplates = computed(() => [
  ...activeCatalog.value,
  { id: 'data', courseName: '数据结构', credit: 3, courseCategory: 2, subjectType: 1,
    intro: '学习线性表、树和图的存储与操作，比较常用查找和排序算法的时间与空间复杂度。' },
  { id: 'math', courseName: '高等数学', credit: 4, courseCategory: 1, subjectType: 1,
    intro: '从极限与连续出发，学习导数、微分和积分，并用微积分解决实际问题。' },
  { id: 'english', courseName: '大学英语', credit: 2, courseCategory: 1, subjectType: 2,
    intro: '围绕校园生活与学术交流，练习英语听说、阅读、写作和翻译。' }
])
const courseCategories = ['公共课', '专业课', '选修课']
const subjectTypes = ['理工', '文史', '经管', '艺术', '教育', '其他']

const formOpen = ref(false)
const mode = ref('class')
const form = reactive({
  id: null, code: '', name: '', college: '', credit: null, courseCategory: 1, subjectType: 6,
  coverUrl: '', intro: '', catalogId: null, academicTerm: '', classId: null, teacherId: null
})
const formError = ref('')
const colleges = ref([])
const college = ref('')
const staff = ref([])
const staffReady = ref(false)
const teachersFor = id => staff.value.filter(t => t.catalogId === id)
const byCollege = rows => college.value ? rows.filter(row => row.college?.trim() === college.value) : rows
function fillTemplate(item) {
  form.intro = item.intro || ''
  form.coverUrl = item.coverUrl || ''
  form.courseCategory = item.courseCategory
  form.subjectType = item.subjectType || 6
}
const hasCourseAssignment = computed(() => mode.value === 'offering' || mode.value === 'assignment')
const formTitle = computed(() => ({
  staff: '授课教师 · ' + form.name, class: '创建班级', catalog: '新建课程', offering: '安排开课', assignment: '调整开课分配'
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
  const [classResult, courseResult, catalogResult, collegeResult, staffResult] = await Promise.allSettled([
    listAdminClasses(), listAdminCourses(), listCourseCatalog(), listColleges(), listCatalogTeachers()
  ])
  if (classResult.status === 'fulfilled') classes.value = classResult.value
  if (courseResult.status === 'fulfilled') courses.value = courseResult.value
  if (catalogResult.status === 'fulfilled') catalog.value = catalogResult.value
  if (collegeResult.status === 'fulfilled') colleges.value = collegeResult.value
  staffReady.value = staffResult.status === 'fulfilled'
  staff.value = staffReady.value ? staffResult.value : []
  const failed = [classResult, courseResult, catalogResult, collegeResult, staffResult].find((result) => result.status === 'rejected')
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
    id: row?.id ?? null,
    teacherIds: kind === 'staff' ? teachersFor(row.id).map(t => t.id) : [],
    code: '',
    name: row?.courseName || '',
    college: college.value || '',
    credit: null,
    courseCategory: 1,
    subjectType: 6,
    coverUrl: '',
    intro: '',
    catalogId: kind === 'offering' ? row?.id ?? null : course?.catalogId ?? null,
    academicTerm: '',
    classId: activeClasses.value.some((item) => item.id === course?.classId) ? course.classId : null,
    teacherId: course?.teacherName ? course.teacherId : null
  })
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
  if (mode.value === 'class' && (!code || !name || !form.college)) {
    formError.value = '请填写班级编号、名称并选择学院'
    return
  }
  if (mode.value === 'catalog' && (!name || !form.college || form.credit == null)) {
    formError.value = '请填写课程名称并选择学院和学分'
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
    // 一次「保存」= 一次动作：写入 + 随后的列表刷新共用一个 traceId（T08）
    await withAction(async () => {
      const binding = { classId: form.classId, teacherId: form.teacherId }
      if (mode.value === 'staff') {
        await setCatalogTeachers(form.id, form.teacherIds)
      } else if (mode.value === 'class') {
        await createClass({ college: form.college, classCode: code, className: name, ownerTeacherId: form.teacherId || null })
      } else if (mode.value === 'catalog') {
        await createCourseCatalog({
          teacherIds: form.teacherIds, courseName: name, college: form.college.trim() || null, credit: form.credit,
          courseCategory: form.courseCategory, subjectType: form.subjectType,
          coverUrl: form.coverUrl.trim() || null, intro: form.intro.trim() || null
        })
      } else if (mode.value === 'offering') {
        await createCourseOffering({ catalogId: form.catalogId, academicTerm: form.academicTerm.trim() || null, ...binding })
        tab.value = 'offerings'
      } else {
        await assignCourse(form.id, binding)
      }
      if (mode.value === 'catalog' || mode.value === 'class') college.value = form.college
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
  tab.value = ['classes', 'courses', 'offerings'].includes(value) ? value : (props.embedded ? 'courses' : 'classes')
}, { immediate: true })
onMounted(load)
</script>
