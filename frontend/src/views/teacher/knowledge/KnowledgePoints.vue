<template>
  <div class="kp-page">
    <!-- 返回上级 -->
    <BackLink to="/teacher?group=kb" />

    <header class="page-head">
      <div>
        <h2>知识点维护</h2>
        <p class="hint">支持 Excel 与 Word 表格批量导入，并可调整重点、难点、考点、易错点标签与重要度。</p>
      </div>
      <el-button @click="router.push('/admin')">返回控制台</el-button>
    </header>

    <el-card shadow="never" class="card">
      <el-form label-width="90px" class="form-line">
        <el-form-item label="目标课程">
          <el-select
            v-model="selectedCourseKey"
            placeholder="请选择课程"
            filterable
            style="width: 360px"
            @change="handleCourseChange(false)"
          >
            <el-option
              v-for="c in courses"
              :key="courseKey(c)"
              :value="courseKey(c)"
              :label="courseLabel(c)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="导入文件">
          <el-upload
            ref="uploadRef"
            :auto-upload="false"
            :limit="1"
            accept=".xlsx,.xls,.docx"
            :on-change="handleFileChange"
            :on-remove="handleFileRemove"
          >
            <el-button type="primary" plain>选择文件</el-button>
            <template #tip>
              <span class="tip">支持 .xlsx / .xls / .docx（Word 取第一个表格）</span>
            </template>
          </el-upload>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="importing" :disabled="!canImport" @click="handleImport">
            开始导入
          </el-button>
          <el-button :loading="downloading" @click="handleDownloadTemplate('xlsx')">下载 Excel 模板</el-button>
          <el-button :loading="downloading" @click="handleDownloadTemplate('docx')">下载 Word 模板</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card v-if="result" shadow="never" class="card">
      <template #header>
        <b>导入结果</b>
        <span class="result-summary">
          共 {{ result.total }} 行，成功 {{ result.success }} 行，失败 {{ result.failures.length }} 行
        </span>
      </template>
      <el-table v-if="result.failures.length" :data="result.failures" size="small" border>
        <el-table-column prop="row" label="文件行号" width="110" />
        <el-table-column prop="kpName" label="知识点" width="220" show-overflow-tooltip />
        <el-table-column prop="reason" label="失败原因" show-overflow-tooltip />
      </el-table>
      <el-alert v-else type="success" :closable="false" title="全部导入成功" />
    </el-card>

    <el-card shadow="never" class="card">
      <template #header>
        <div class="card-head">
          <div>
            <b>章节对照</b>
            <span class="result-summary">导入文件的“章节号”需与下表一致</span>
          </div>
          <el-button type="primary" link :disabled="!courseId" @click="openChapterDialog">新增章节</el-button>
        </div>
      </template>
      <el-table :data="chapters" size="small" border max-height="360">
        <el-table-column prop="chapterNo" label="章节号" width="140" />
        <el-table-column prop="chapterName" label="章节名称" />
      </el-table>
      <p v-if="!courseId" class="empty">请先选择课程</p>
      <p v-else-if="!chapters.length" class="empty">该课程暂无章节，请先点击“新增章节”再导入知识点</p>
    </el-card>

    <el-card shadow="never" class="card">
      <template #header>
        <div class="card-head">
          <div>
            <b>知识点与标签</b>
            <span class="result-summary">调整重点、难点、考点、易错点与重要度，保存后立即生效</span>
          </div>
          <el-button type="primary" :disabled="!courseId" @click="openKpDialog">新增知识点</el-button>
        </div>
      </template>
      <div class="kp-filter">
        <el-select
          v-model="kpFilter.chapterId"
          placeholder="全部章节"
          clearable
          style="width: 220px"
          @change="loadKnowledgePoints"
        >
          <el-option
            v-for="ch in chapters"
            :key="ch.chapterId"
            :value="ch.chapterId"
            :label="`${ch.chapterNo} ${ch.chapterName}`"
          />
        </el-select>
        <el-input
          v-model="kpFilter.keyword"
          placeholder="按知识点名称或编码搜索"
          clearable
          style="width: 240px"
          @keyup.enter="loadKnowledgePoints"
          @clear="loadKnowledgePoints"
        />
        <el-button :loading="kpLoading" @click="loadKnowledgePoints">查询</el-button>
      </div>
      <el-table v-loading="kpLoading" :data="knowledgePoints" size="small" border max-height="480">
        <el-table-column prop="chapterNo" label="章节号" width="90" />
        <el-table-column prop="kpName" label="知识点名称" min-width="180" show-overflow-tooltip />
        <el-table-column prop="kpCode" label="编码" width="130" show-overflow-tooltip />
        <el-table-column label="标签" min-width="220">
          <template #default="{ row }">
            <span v-if="rowTags(row).length" class="tag-group">
              <el-tag
                v-for="t in rowTags(row)"
                :key="t.label"
                :type="t.type"
                size="small"
                effect="plain"
              >
                {{ t.label }}
              </el-tag>
            </span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="importance" label="重要度" width="90" align="center" />
        <el-table-column prop="masteryThreshold" label="掌握阈值" width="100" align="center">
          <template #default="{ row }">{{ row.masteryThreshold }}%</template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="center">
          <template #default="{ row }">
            <el-button type="primary" link @click="openTagDialog(row)">调整标签</el-button>
          </template>
        </el-table-column>
      </el-table>
      <p v-if="!courseId" class="empty">请先选择课程</p>
      <p v-else-if="!kpLoading && !knowledgePoints.length" class="empty">
        该课程下暂无知识点，可先在上方导入文件，或点击右上角“新增知识点”手动补充
      </p>
    </el-card>

    <el-dialog v-model="tagDialogVisible" title="调整知识点标签" width="460px">
      <el-form label-width="100px">
        <el-form-item label="知识点">
          <span>{{ editing.kpName }}</span>
        </el-form-item>
        <el-form-item label="标签">
          <div class="flag-group">
            <el-checkbox v-model="editing.isKey">重点</el-checkbox>
            <el-checkbox v-model="editing.isHard">难点</el-checkbox>
            <el-checkbox v-model="editing.isExamPoint">考点</el-checkbox>
            <el-checkbox v-model="editing.isErrorProne">易错点</el-checkbox>
          </div>
        </el-form-item>
        <el-form-item label="重要度">
          <el-input-number v-model="editing.importance" :min="1" :max="5" :step="1" step-strictly />
          <span class="tip">1～5，数值越大越重要</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="tagDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitTags">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="kpDialogVisible" title="新增知识点" width="520px">
      <el-form label-width="100px">
        <el-form-item label="所属章节" required>
          <el-select v-model="kpForm.chapterId" placeholder="请选择章节" style="width: 100%">
            <el-option
              v-for="ch in chapters"
              :key="ch.chapterId"
              :value="ch.chapterId"
              :label="`${ch.chapterNo} ${ch.chapterName}`"
            />
          </el-select>
          <p v-if="!chapters.length" class="tip" style="margin-left: 0">
            该课程暂无章节，请先在“章节对照”中新增章节
          </p>
        </el-form-item>
        <el-form-item label="知识点名称" required>
          <el-input v-model="kpForm.kpName" maxlength="100" placeholder="例如：课程体系结构" />
        </el-form-item>
        <el-form-item label="知识点编码">
          <el-input v-model="kpForm.kpCode" maxlength="32" placeholder="可选，例如 KP-1-01" />
        </el-form-item>
        <el-form-item label="标签">
          <div class="flag-group">
            <el-checkbox v-model="kpForm.isKey">重点</el-checkbox>
            <el-checkbox v-model="kpForm.isHard">难点</el-checkbox>
            <el-checkbox v-model="kpForm.isExamPoint">考点</el-checkbox>
            <el-checkbox v-model="kpForm.isErrorProne">易错点</el-checkbox>
          </div>
        </el-form-item>
        <el-form-item label="重要度">
          <el-input-number v-model="kpForm.importance" :min="1" :max="5" :step="1" step-strictly />
          <span class="tip">1～5，默认 3</span>
        </el-form-item>
        <el-form-item label="掌握阈值">
          <el-input-number v-model="kpForm.masteryThreshold" :min="0" :max="100" :step="5" />
          <span class="tip">0～100，默认 60%</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="kpDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="kpSaving" @click="submitKp">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="chapterDialogVisible" title="新增章节" width="460px">
      <el-form label-width="90px">
        <el-form-item label="章节号" required>
          <el-input v-model="chapterForm.chapterNo" maxlength="20" placeholder="例如 1 或 1.1" />
        </el-form-item>
        <el-form-item label="章节名称" required>
          <el-input v-model="chapterForm.chapterName" maxlength="100" placeholder="例如 绪论" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="chapterDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="chapterSaving" @click="submitChapter">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  addCourseChapter,
  addKnowledgePoint,
  listMaintainableCourses,
  listCourseChapters,
  listKnowledgePoints,
  importKnowledgePoints,
  downloadKnowledgePointTemplate,
  updateKnowledgePointTags
} from '@/api/v1/knowledgePoint'
import BackLink from '@/components/BackLink.vue'

const route = useRoute()
const router = useRouter()
const courses = ref([])
const chapters = ref([])
const selectedCourseKey = ref('')
const courseId = computed(() => {
  if (!selectedCourseKey.value) return null
  return Number(selectedCourseKey.value.split(':')[1])
})
const customCourse = computed(() => selectedCourseKey.value.startsWith('custom:'))
const selectedFile = ref(null)
const importing = ref(false)
const downloading = ref(false)
const result = ref(null)
const uploadRef = ref(null)
const chapterDialogVisible = ref(false)
const chapterSaving = ref(false)
const chapterForm = reactive({ chapterNo: '', chapterName: '' })

const kpDialogVisible = ref(false)
const kpSaving = ref(false)
const kpForm = reactive({
  chapterId: null,
  kpName: '',
  kpCode: '',
  isKey: false,
  isHard: false,
  isExamPoint: false,
  isErrorProne: false,
  importance: 3,
  masteryThreshold: 60
})

// 记住当前课程与筛选条件，返回控制台再进入时自动恢复，避免页面被重置
const STORAGE_KEY = 'teacher:knowledge-points:state'

function saveState() {
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify({
      selectedCourseKey: selectedCourseKey.value,
      chapterId: kpFilter.chapterId,
      keyword: kpFilter.keyword
    }))
  } catch (e) {
    // 忽略存储不可用
  }
}

function readState() {
  try {
    return JSON.parse(sessionStorage.getItem(STORAGE_KEY) || 'null')
  } catch (e) {
    return null
  }
}

const knowledgePoints = ref([])
const kpLoading = ref(false)
const kpFilter = reactive({ chapterId: null, keyword: '' })
const tagDialogVisible = ref(false)
const saving = ref(false)
const editing = reactive({
  id: null,
  kpName: '',
  isKey: false,
  isHard: false,
  isExamPoint: false,
  isErrorProne: false,
  importance: 3
})

const TAG_DEFS = [
  { field: 'isKey', label: '重点', type: 'danger' },
  { field: 'isHard', label: '难点', type: 'warning' },
  { field: 'isExamPoint', label: '考点', type: 'success' },
  { field: 'isErrorProne', label: '易错点', type: 'info' }
]

const canImport = computed(() => Boolean(courseId.value && selectedFile.value && !importing.value))

function rowTags(row) {
  return TAG_DEFS.filter((t) => row[t.field]).map((t) => ({ label: t.label, type: t.type }))
}

function courseKey(c) {
  return (c.customCourse ? 'custom:' : 'course:') + c.courseId
}

function courseLabel(c) {
  if (c.customCourse) {
    return c.teacherName ? `${c.courseName}（自建课）· ${c.teacherName}` : `${c.courseName}（自建课）`
  }
  const parts = [c.courseName]
  if (c.className) parts.push(c.className)
  if (c.teacherName) parts.push(c.teacherName)
  return parts.join(' · ')
}

async function loadCourses() {
  try {
    const res = await listMaintainableCourses()
    if (res.code === 200) {
      courses.value = res.data || []
    } else {
      ElMessage.error(res.msg || '加载课程失败')
    }
  } catch (e) {
    ElMessage.error('加载课程失败：' + (e.response?.data?.msg || e.message))
  }
}

async function loadChapters() {
  try {
    const res = await listCourseChapters(courseId.value, customCourse.value)
    if (res.code === 200) {
      chapters.value = res.data || []
    } else {
      ElMessage.error(res.msg || '加载章节失败')
    }
  } catch (e) {
    ElMessage.error('加载章节失败：' + (e.response?.data?.msg || e.message))
  }
}

async function handleCourseChange(preserveFilter = false) {
  result.value = null
  chapters.value = []
  knowledgePoints.value = []
  if (!preserveFilter) {
    kpFilter.chapterId = null
    kpFilter.keyword = ''
  }
  if (!courseId.value) return
  await loadChapters()
  if (kpFilter.chapterId && !chapters.value.some((ch) => Number(ch.chapterId) === Number(kpFilter.chapterId))) {
    kpFilter.chapterId = null
  }
  await loadKnowledgePoints()
}

function openKpDialog() {
  if (!chapters.value.length) {
    ElMessage.warning('该课程暂无章节，请先新增章节')
    return
  }
  kpForm.chapterId = kpFilter.chapterId || chapters.value[0].chapterId
  kpForm.kpName = ''
  kpForm.kpCode = ''
  kpForm.isKey = false
  kpForm.isHard = false
  kpForm.isExamPoint = false
  kpForm.isErrorProne = false
  kpForm.importance = 3
  kpForm.masteryThreshold = 60
  kpDialogVisible.value = true
}

async function submitKp() {
  const kpName = kpForm.kpName.trim()
  if (!kpForm.chapterId) {
    ElMessage.warning('请选择所属章节')
    return
  }
  if (!kpName) {
    ElMessage.warning('请填写知识点名称')
    return
  }
  if (kpSaving.value) return
  kpSaving.value = true
  try {
    const res = await addKnowledgePoint(courseId.value, {
      chapterId: kpForm.chapterId,
      kpName,
      kpCode: kpForm.kpCode.trim() || null,
      isKey: kpForm.isKey,
      isHard: kpForm.isHard,
      isExamPoint: kpForm.isExamPoint,
      isErrorProne: kpForm.isErrorProne,
      importance: kpForm.importance,
      masteryThreshold: kpForm.masteryThreshold
    }, customCourse.value)
    if (res.code === 200) {
      ElMessage.success('知识点已新增')
      kpDialogVisible.value = false
      kpFilter.chapterId = kpForm.chapterId
      kpFilter.keyword = ''
      await loadKnowledgePoints()
    } else {
      ElMessage.error(res.msg || '新增知识点失败')
    }
  } catch (e) {
    ElMessage.error('新增知识点失败：' + (e.response?.data?.msg || e.message))
  } finally {
    kpSaving.value = false
  }
}

function openChapterDialog() {
  chapterForm.chapterNo = ''
  chapterForm.chapterName = ''
  chapterDialogVisible.value = true
}

async function submitChapter() {
  const chapterNo = chapterForm.chapterNo.trim()
  const chapterName = chapterForm.chapterName.trim()
  if (!chapterNo || !chapterName) {
    ElMessage.warning('请填写章节号和章节名称')
    return
  }
  chapterSaving.value = true
  try {
    const res = await addCourseChapter(courseId.value, { chapterNo, chapterName }, customCourse.value)
    if (res.code === 200) {
      ElMessage.success('章节已新增')
      chapterDialogVisible.value = false
      await loadChapters()
    } else {
      ElMessage.error(res.msg || '新增章节失败')
    }
  } catch (e) {
    ElMessage.error('新增章节失败：' + (e.response?.data?.msg || e.message))
  } finally {
    chapterSaving.value = false
  }
}

async function loadKnowledgePoints() {
  if (!courseId.value) {
    knowledgePoints.value = []
    return
  }
  kpLoading.value = true
  try {
    const params = {}
    if (kpFilter.chapterId) params.chapterId = kpFilter.chapterId
    if (kpFilter.keyword && kpFilter.keyword.trim()) params.keyword = kpFilter.keyword.trim()
    const res = await listKnowledgePoints(courseId.value, params, customCourse.value)
    if (res.code === 200) {
      knowledgePoints.value = res.data || []
    } else {
      ElMessage.error(res.msg || '加载知识点失败')
    }
  } catch (e) {
    ElMessage.error('加载知识点失败：' + (e.response?.data?.msg || e.message))
  } finally {
    kpLoading.value = false
  }
}

function openTagDialog(row) {
  editing.id = row.id
  editing.kpName = row.kpName
  editing.isKey = Boolean(row.isKey)
  editing.isHard = Boolean(row.isHard)
  editing.isExamPoint = Boolean(row.isExamPoint)
  editing.isErrorProne = Boolean(row.isErrorProne)
  editing.importance = row.importance ?? 3
  tagDialogVisible.value = true
}

async function submitTags() {
  saving.value = true
  try {
    const res = await updateKnowledgePointTags(editing.id, {
      isKey: editing.isKey,
      isHard: editing.isHard,
      isExamPoint: editing.isExamPoint,
      isErrorProne: editing.isErrorProne,
      importance: editing.importance
    })
    if (res.code === 200) {
      ElMessage.success('标签已更新')
      tagDialogVisible.value = false
      await loadKnowledgePoints()
    } else {
      ElMessage.error(res.msg || '保存失败')
    }
  } catch (e) {
    ElMessage.error('保存失败：' + (e.response?.data?.msg || e.message))
  } finally {
    saving.value = false
  }
}

function handleFileChange(file) {
  selectedFile.value = file.raw
  result.value = null
}

function handleFileRemove() {
  selectedFile.value = null
}

async function handleImport() {
  if (!canImport.value) return
  importing.value = true
  try {
    const res = await importKnowledgePoints(courseId.value, selectedFile.value, customCourse.value)
    if (res.code === 200) {
      result.value = res.data
      ElMessage.success(`导入完成：成功 ${res.data.success} 行`)
      uploadRef.value?.clearFiles()
      selectedFile.value = null
      await loadKnowledgePoints()
    } else {
      ElMessage.error(res.msg || '导入失败')
    }
  } catch (e) {
    ElMessage.error('导入失败：' + (e.response?.data?.msg || e.message))
  } finally {
    importing.value = false
  }
}

async function handleDownloadTemplate(format = 'xlsx') {
  downloading.value = true
  try {
    const blob = await downloadKnowledgePointTemplate(format)
    const url = URL.createObjectURL(new Blob([blob]))
    const link = document.createElement('a')
    link.href = url
    link.download = `知识点导入模板.${format}`
    link.click()
    URL.revokeObjectURL(url)
  } catch (e) {
    ElMessage.error('下载模板失败：' + (e.response?.data?.msg || e.message))
  } finally {
    downloading.value = false
  }
}

// 课程或筛选条件变化时持久化，返回控制台再进入可恢复原状态
watch(
  [selectedCourseKey, () => kpFilter.chapterId, () => kpFilter.keyword],
  () => saveState()
)

onMounted(async () => {
  await loadCourses()
  // 从自建课页「知识点维护」跳转时，按路由参数预选课程（customCourse=1 视为自建课）
  const qId = Number(route.query.courseId)
  const saved = readState()
  let key = ''
  if (qId) {
    const qCustom = route.query.customCourse === '1' || route.query.customCourse === 'true'
    const qKey = (qCustom ? 'custom:' : 'course:') + qId
    if (courses.value.some((c) => courseKey(c) === qKey)) key = qKey
  }
  const restored = !key && saved?.selectedCourseKey
    && courses.value.some((c) => courseKey(c) === saved.selectedCourseKey)
  if (restored) {
    key = saved.selectedCourseKey
    kpFilter.chapterId = saved.chapterId ?? null
    kpFilter.keyword = saved.keyword || ''
  } else if (saved && !qId) {
    // 存储的课程已不可维护时清理旧状态
    kpFilter.chapterId = null
    kpFilter.keyword = ''
  }
  if (!key) return
  selectedCourseKey.value = key
  await handleCourseChange(restored)
})
</script>

<style scoped>
.kp-page {
  padding: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
}

.page-head h2 {
  margin: 0 0 4px;
  font-size: 20px;
}

.hint,
.tip {
  font-size: var(--text-sm);
  color: var(--color-muted);
  margin: 0;
}

.tip {
  margin-left: 8px;
}

.card {
  border-radius: 10px;
}

.form-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 24px;
}

.result-summary {
  margin-left: var(--space-3);
  font-size: var(--text-sm);
  color: var(--color-muted);
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
}

.kp-filter {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: var(--space-3);
}

.tag-group {
  display: inline-flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.muted {
  color: var(--color-disabled);
}

.flag-group {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
}

.empty {
  text-align: center;
  color: var(--color-muted);
  font-size: var(--text-sm);
  margin: var(--space-3) 0 0;
}
</style>
