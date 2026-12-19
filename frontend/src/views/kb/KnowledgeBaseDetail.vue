<template>
  <div class="es-page kb-detail-page">
    <PageHeader
      title="知识库详情"
      description="查看知识库信息，上传资料并挂载文档，触发 RAG 入库并查看任务进度与失败原因。"
      :breadcrumb="[{ text: '知识库管理', to: '/kb' }, { text: kb?.kbName || '知识库详情' }]"
      back-to="/kb"
      back-text="返回知识库列表"
    >
      <template #actions>
        <el-button class="es-hit" :loading="kbLoading || docs.loading" @click="refreshAll">刷新</el-button>
        <el-button v-if="canWrite" type="primary" class="es-hit" :disabled="!kb" @click="openUpload">上传并挂载文档</el-button>
      </template>
    </PageHeader>

    <!-- 知识库信息：加载中 / 失败 / 正常 -->
    <LoadingSkeleton v-if="kbLoading && !kb" variant="card" :rows="2" />
    <ErrorState v-else-if="kbError && !kb" :message="kbError" @retry="loadKb" />
    <section v-else-if="kb" class="es-card kb-info" aria-label="知识库信息">
      <div class="kb-info__head">
        <h2 class="es-section-title">{{ kb.kbName }}</h2>
        <span class="es-tag" :class="visibilityTag(kb.visibility)">{{ visibilityLabel(kb.visibility) }}</span>
        <span class="es-tag" :class="kb.status === 1 ? 'es-tag--success' : 'es-tag--neutral'">
          {{ kb.status === 1 ? '正常' : '停用' }}
        </span>
      </div>
      <p v-if="kb.description" class="kb-info__desc">{{ kb.description }}</p>
      <dl class="kb-meta">
        <div class="kb-meta__item"><dt>所有者 ID</dt><dd>{{ kb.ownerId }}</dd></div>
        <div class="kb-meta__item"><dt>关联课程 ID</dt><dd>{{ kb.courseId ?? '—' }}</dd></div>
        <div class="kb-meta__item"><dt>文档数</dt><dd>{{ kb.docCount ?? 0 }}</dd></div>
        <div class="kb-meta__item"><dt>创建时间</dt><dd>{{ fmtTime(kb.createTime) }}</dd></div>
        <div class="kb-meta__item"><dt>更新时间</dt><dd>{{ fmtTime(kb.updateTime) }}</dd></div>
      </dl>
      <el-alert v-if="kb.status === 0" type="warning" show-icon :closable="false"
                title="知识库已停用，请先在知识库列表中启用后再用于检索。" />
    </section>

    <!-- 入库任务状态 -->
    <section v-if="task.taskNo" class="es-card task-card" role="status" aria-live="polite" aria-label="入库任务进度">
      <div class="task-card__row">
        <div class="task-card__title">
          <span class="es-section-title">入库任务</span>
          <code class="task-no">{{ task.taskNo }}</code>
          <span class="es-tag" :class="ingestTag(task.status)">{{ ingestLabel(task.status) }}</span>
        </div>
        <el-button link class="es-hit" @click="clearTask">关闭提示</el-button>
      </div>
      <el-progress :percentage="Number(task.progress || 0)" :status="task.status === 3 ? 'exception' : (task.status === 2 ? 'success' : '')" />
      <p v-if="task.status === 3" class="task-card__error" role="alert">失败原因：{{ task.msg || '未知原因' }}</p>
      <p v-else class="es-hint">{{ task.msg || '正在处理…' }}</p>
    </section>

    <section class="docs-section" aria-label="知识库文档">
      <h2 class="es-section-title">文档列表</h2>
      <FilterBar :loading="docs.loading" @submit="searchDocs" @reset="resetDocFilters">
        <FilterField label="入库状态" for-id="f-doc-status">
          <el-select id="f-doc-status" v-model="docQuery.ingest_status" clearable placeholder="全部" class="filter-select">
            <el-option v-for="(label, value) in INGEST_LABELS" :key="value" :label="label" :value="Number(value)" />
          </el-select>
        </FilterField>
        <FilterField label="文档类型" for-id="f-doc-type">
          <el-select id="f-doc-type" v-model="docQuery.doc_type" clearable placeholder="全部" class="filter-select">
            <el-option v-for="(label, value) in DOC_TYPES" :key="value" :label="label" :value="Number(value)" />
          </el-select>
        </FilterField>
        <FilterField label="文档名称" for-id="f-doc-keyword">
          <el-input id="f-doc-keyword" v-model="docQuery.keyword" clearable placeholder="输入文档名称关键字"
                    @keyup.enter="searchDocs" />
        </FilterField>
      </FilterBar>

      <LoadingSkeleton v-if="docs.loading && !docs.list.length" variant="table" :rows="5" />
      <ErrorState v-else-if="docs.error && !docs.list.length" :message="docs.error" @retry="loadDocs" />
      <EmptyState
        v-else-if="!docs.list.length"
        title="暂无文档"
        description="上传资料并挂载到当前知识库后，可在此触发入库并查看进度。"
        :action-text="canWrite ? '上传并挂载文档' : ''"
        @action="openUpload"
      />
      <div v-else class="es-card table-wrap">
        <el-alert v-if="docs.error" :title="docs.error" type="error" show-icon :closable="false" />
        <el-table v-loading="docs.loading" :data="docs.list" stripe>
          <el-table-column prop="docName" label="文档名称" min-width="180" show-overflow-tooltip />
          <el-table-column label="类型" width="100">
            <template #default="{ row }">{{ DOC_TYPES[row.docType] || '未知' }}</template>
          </el-table-column>
          <el-table-column label="入库状态" width="110">
            <template #default="{ row }">
              <span class="es-tag" :class="ingestTag(row.ingestStatus)">{{ ingestLabel(row.ingestStatus) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="失败原因 / 说明" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">{{ row.ingestError || '—' }}</template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ fmtTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" min-width="280" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" class="es-hit" @click="openDetail(row)">详情</el-button>
              <el-button
                v-if="canWrite"
                link
                type="primary"
                class="es-hit"
                :loading="triggeringId === row.id"
                :disabled="row.ingestStatus === 1 || triggeringId === row.id"
                @click="handleTrigger(row)"
              >{{ triggerLabel(row) }}</el-button>
              <el-button v-if="canWrite" link type="danger" class="es-hit" @click="handleRemove(row)">移除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <el-pagination
            background
            layout="total, prev, pager, next"
            :total="docs.total"
            :current-page="docQuery.page"
            :page-size="docQuery.page_size"
            @current-change="changeDocPage"
          />
        </div>
      </div>
    </section>

    <!-- 上传并挂载文档 -->
    <el-dialog v-model="upload.visible" title="上传并挂载文档" width="520px">
      <form class="upload-form" novalidate @submit.prevent="submitUpload">
        <FilterField label="选择文件" for-id="f-kb-file" required :error="uploadError.file"
                     hint="一期支持 txt / md，单文件不超过 10MB；先直传 MinIO，再确认并挂载">
          <input id="f-kb-file" ref="fileInput" class="file-input" type="file"
                 accept=".txt,.md,.markdown,text/plain,text/markdown" @change="onFileChange" />
        </FilterField>
        <FilterField label="文档名称" for-id="f-kb-doc-name" required :error="uploadError.docName">
          <el-input id="f-kb-doc-name" v-model="upload.form.docName" maxlength="200"
                    placeholder="如：数据结构导学样例" @blur="validateUploadField('docName')" />
        </FilterField>
        <FilterField label="文档类型" for-id="f-kb-doc-type" required :error="uploadError.docType">
          <el-select id="f-kb-doc-type" v-model="upload.form.docType" class="full-width">
            <el-option v-for="(label, value) in DOC_TYPES" :key="value" :label="label" :value="Number(value)" />
          </el-select>
        </FilterField>
        <FilterField label="章节 ID（可选）" for-id="f-kb-chapter" :error="uploadError.chapterId"
                     hint="关联章节 chapter.id，可不填">
          <el-input id="f-kb-chapter" v-model="upload.form.chapterId" inputmode="numeric" placeholder="如：1"
                    @blur="validateUploadField('chapterId')" />
        </FilterField>
        <p v-if="upload.step" class="upload-step" role="status" aria-live="polite">当前步骤：{{ upload.step }}</p>
        <p v-if="uploadError.submit" class="form-error" role="alert">{{ uploadError.submit }}</p>
        <div class="form-actions">
          <el-button type="primary" class="es-hit" native-type="submit" :loading="upload.submitting"
                     :disabled="upload.submitting">{{ upload.submitting ? '处理中…' : '上传并挂载' }}</el-button>
          <el-button class="es-hit" :disabled="upload.submitting" @click="upload.visible = false">取消</el-button>
        </div>
      </form>
    </el-dialog>

    <!-- 文档详情 -->
    <el-dialog v-model="detail.visible" title="文档详情" width="640px">
      <LoadingSkeleton v-if="detail.loading" variant="text" :rows="4" />
      <ErrorState v-else-if="detail.error" :message="detail.error" @retry="reloadDetail" />
      <template v-else-if="detail.data">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="文档 ID">{{ detail.data.id }}</el-descriptions-item>
          <el-descriptions-item label="所属知识库">{{ detail.data.kbId }}</el-descriptions-item>
          <el-descriptions-item label="文档名称">{{ detail.data.docName }}</el-descriptions-item>
          <el-descriptions-item label="文档类型">{{ DOC_TYPES[detail.data.docType] || '未知' }}</el-descriptions-item>
          <el-descriptions-item label="入库状态">
            <span class="es-tag" :class="ingestTag(detail.data.ingestStatus)">{{ ingestLabel(detail.data.ingestStatus) }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="失败原因">{{ detail.data.ingestError || '—' }}</el-descriptions-item>
          <el-descriptions-item label="切片数">{{ detail.data.chunkCount ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="来源文件">{{ detail.data.fileName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="文件类型 / 大小">{{ detail.data.fileType || '—' }} / {{ fmtSize(detail.data.fileSize) }}</el-descriptions-item>
          <el-descriptions-item label="对象 Key">{{ detail.data.objectKey || '—' }}</el-descriptions-item>
          <el-descriptions-item label="上传人 ID">{{ detail.data.uploaderId }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ fmtTime(detail.data.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="更新时间">{{ fmtTime(detail.data.updateTime) }}</el-descriptions-item>
        </el-descriptions>
        <div class="detail-actions">
          <el-button v-if="detail.data.fileId" class="es-hit" :loading="detail.downloading" @click="openDownload">
            下载源文件
          </el-button>
          <el-button class="es-hit" @click="detail.visible = false">关闭</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import FilterBar from '@/components/FilterBar.vue'
import FilterField from '@/components/FilterField.vue'
import EmptyState from '@/components/states/EmptyState.vue'
import ErrorState from '@/components/states/ErrorState.vue'
import LoadingSkeleton from '@/components/states/LoadingSkeleton.vue'
import { useUserStore } from '@/stores/user'
import {
  confirmFile,
  deleteDocument,
  ensureOk,
  getDocument,
  getDownloadUrl,
  getKb,
  getTask,
  listDocuments,
  mountDocument,
  presignFile,
  putFileToMinio,
  sha256OfFile,
  triggerIngest
} from '@/api/v1/kb'

const route = useRoute()
const userStore = useUserStore()
const kbId = computed(() => String(route.params.id || ''))

const kb = ref(null)
const kbLoading = ref(false)
const kbError = ref('')

const docs = reactive({ loading: false, error: '', list: [], total: 0 })
const docQuery = reactive({ ingest_status: null, doc_type: null, keyword: '', page: 1, page_size: 10 })

const task = reactive({ taskNo: '', status: null, progress: 0, msg: '', documentId: '' })
const triggeringId = ref('')
let taskTimer = null
let processingTimer = null
let taskAttempts = 0

const upload = reactive({ visible: false, submitting: false, step: '', file: null, form: { docName: '', docType: 5, chapterId: '' } })
const uploadError = reactive({ file: '', docName: '', docType: '', chapterId: '', submit: '' })
const fileInput = ref(null)

const detail = reactive({ visible: false, loading: false, error: '', data: null, downloading: false })

const VISIBILITY = {
  1: { label: '私有库', tag: 'es-tag--neutral' },
  2: { label: '公共库', tag: 'es-tag--info' },
  3: { label: '课程库', tag: 'es-tag--success' }
}
const INGEST = {
  0: { label: '待处理', tag: 'es-tag--neutral' },
  1: { label: '处理中', tag: 'es-tag--warning' },
  2: { label: '成功', tag: 'es-tag--success' },
  3: { label: '失败', tag: 'es-tag--danger' }
}
const INGEST_LABELS = { 0: '待处理', 1: '处理中', 2: '成功', 3: '失败' }
const DOC_TYPES = { 1: '教材', 2: '课件', 3: '题库', 4: '真题', 5: '教师补充' }

const roleName = computed(() => userStore.roleName || '')
const canWrite = computed(() => {
  if (!kb.value) return false
  return roleName.value === 'admin' || String(kb.value.ownerId) === String(userStore.userInfo?.id)
})

const visibilityLabel = v => VISIBILITY[v]?.label || '未知'
const visibilityTag = v => VISIBILITY[v]?.tag || 'es-tag--neutral'
const ingestLabel = v => INGEST[v]?.label || '未知'
const ingestTag = v => INGEST[v]?.tag || 'es-tag--neutral'

function triggerLabel(row) {
  if (row.ingestStatus === 0) return '触发入库'
  if (row.ingestStatus === 3) return '重试入库'
  if (row.ingestStatus === 2) return '重新入库'
  return '处理中…'
}

function fmtTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 19)
}

function fmtSize(size) {
  if (size === null || size === undefined) return '—'
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}

async function loadKb() {
  kbLoading.value = true
  kbError.value = ''
  try {
    kb.value = ensureOk(await getKb(kbId.value), '获取知识库详情失败')
  } catch (e) {
    kbError.value = e?.message || String(e)
    if (!kb.value) kbError.value = e?.message || '加载失败'
  } finally {
    kbLoading.value = false
  }
}

async function loadDocs(showLoading = true) {
  if (showLoading) docs.loading = true
  docs.error = ''
  try {
    const params = { page: docQuery.page, page_size: docQuery.page_size }
    if (docQuery.ingest_status !== null && docQuery.ingest_status !== '') params.ingestStatus = docQuery.ingest_status
    if (docQuery.doc_type !== null && docQuery.doc_type !== '') params.docType = docQuery.doc_type
    if (docQuery.keyword.trim()) params.keyword = docQuery.keyword.trim()
    const data = ensureOk(await listDocuments(kbId.value, params), '获取文档列表失败')
    docs.list = data?.list || []
    docs.total = Number(data?.total || 0)
    syncProcessingPoll()
  } catch (e) {
    docs.error = e?.message || String(e)
    if (!docs.list.length) docs.total = 0
  } finally {
    docs.loading = false
  }
}

/** 页面加载时若存在「处理中」文档，定时刷新列表直到状态变化 */
function syncProcessingPoll() {
  const hasProcessing = docs.list.some(d => d.ingestStatus === 1)
  if (hasProcessing && !processingTimer) {
    processingTimer = setInterval(() => loadDocs(false), 2000)
  } else if (!hasProcessing && processingTimer) {
    clearInterval(processingTimer)
    processingTimer = null
  }
}

function refreshAll() {
  loadKb()
  loadDocs()
}

function searchDocs() {
  docQuery.page = 1
  loadDocs()
}

function resetDocFilters() {
  docQuery.ingest_status = null
  docQuery.doc_type = null
  docQuery.keyword = ''
  docQuery.page = 1
  loadDocs()
}

function changeDocPage(page) {
  docQuery.page = page
  loadDocs()
}

function clearTask() {
  task.taskNo = ''
  task.status = null
  task.progress = 0
  task.msg = ''
  task.documentId = ''
  if (taskTimer) {
    clearTimeout(taskTimer)
    taskTimer = null
  }
}

function stopTaskPoll() {
  if (taskTimer) {
    clearTimeout(taskTimer)
    taskTimer = null
  }
}

function startTaskPoll(taskNo) {
  stopTaskPoll()
  taskAttempts = 0
  const poll = async () => {
    taskAttempts += 1
    try {
      const data = ensureOk(await getTask(taskNo), '查询任务进度失败')
      task.status = data?.status ?? task.status
      task.progress = data?.progress ?? task.progress
      task.msg = data?.msg || ''
      if (task.status === 2) {
        ElMessage.success('入库成功，可返回列表查看切片与状态')
        stopTaskPoll()
        await Promise.all([loadKb(), loadDocs(false)])
        return
      }
      if (task.status === 3) {
        ElMessage.error(`入库失败：${task.msg || '请查看文档失败原因'}`)
        stopTaskPoll()
        await Promise.all([loadKb(), loadDocs(false)])
        return
      }
      if (taskAttempts >= 80) {
        task.msg = task.msg || '任务仍在处理中，请稍后点击「刷新」查看'
        stopTaskPoll()
        return
      }
      taskTimer = setTimeout(poll, 1500)
    } catch (e) {
      task.msg = e?.message || '查询任务进度失败'
      stopTaskPoll()
    }
  }
  taskTimer = setTimeout(poll, 600)
}

async function handleTrigger(row) {
  if (triggeringId.value) return
  triggeringId.value = row.id
  try {
    const data = ensureOk(await triggerIngest(row.id), '触发入库失败')
    task.taskNo = data.taskId
    task.status = 1
    task.progress = 10
    task.msg = '已提交入库任务'
    task.documentId = row.id
    ElMessage.success('已提交入库任务')
    await loadDocs(false)
    startTaskPoll(data.taskId)
  } catch (e) {
    ElMessage.error(e?.message || '触发入库失败')
  } finally {
    triggeringId.value = ''
  }
}

async function handleRemove(row) {
  try {
    await ElMessageBox.confirm(
      `确认移除文档「${row.docName}」？移除后其切片与向量索引将失效。`,
      '移除文档',
      { type: 'warning', confirmButtonText: '移除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    ensureOk(await deleteDocument(row.id), '移除文档失败')
    ElMessage.success('文档已移除')
    if (task.documentId === row.id) clearTask()
    if (docs.list.length === 1 && docQuery.page > 1) docQuery.page -= 1
    await Promise.all([loadKb(), loadDocs(false)])
  } catch (e) {
    ElMessage.error(e?.message || '移除文档失败')
  }
}

// ---------- 上传并挂载 ----------

function resetUpload() {
  upload.form.docName = ''
  upload.form.docType = 5
  upload.form.chapterId = ''
  upload.file = null
  upload.step = ''
  Object.assign(uploadError, { file: '', docName: '', docType: '', chapterId: '', submit: '' })
  if (fileInput.value) fileInput.value.value = ''
}

function openUpload() {
  resetUpload()
  upload.visible = true
}

function onFileChange(event) {
  const file = event.target.files?.[0] || null
  upload.file = file
  uploadError.file = ''
  if (!file) return
  const name = file.name || ''
  if (!name.includes('.')) {
    uploadError.file = '文件需包含扩展名（一期支持 txt / md）'
  }
  if (!upload.form.docName) {
    upload.form.docName = name.replace(/\.[^.]+$/, '')
  }
  validateUploadField('docName')
}

function validateUploadField(field) {
  if (field === 'file') {
    if (!upload.file) uploadError.file = '请选择要上传的文件'
    else if (!upload.file.name.includes('.')) uploadError.file = '文件需包含扩展名（一期支持 txt / md）'
    else uploadError.file = upload.file.size > 10 * 1024 * 1024 ? '文件不能超过 10MB' : ''
  }
  if (field === 'docName') {
    uploadError.docName = upload.form.docName.trim() ? '' : '请输入文档名称'
  }
  if (field === 'docType') {
    uploadError.docType = upload.form.docType ? '' : '请选择文档类型'
  }
  if (field === 'chapterId') {
    const v = String(upload.form.chapterId || '').trim()
    uploadError.chapterId = !v || /^\d+$/.test(v) ? '' : '章节 ID 必须为数字'
  }
  return !uploadError[field]
}

function validateUpload() {
  validateUploadField('file')
  validateUploadField('docName')
  validateUploadField('docType')
  validateUploadField('chapterId')
  uploadError.submit = ''
  return !uploadError.file && !uploadError.docName && !uploadError.docType && !uploadError.chapterId
}

async function submitUpload() {
  if (upload.submitting) return
  if (!validateUpload()) return
  upload.submitting = true
  uploadError.submit = ''
  try {
    const file = upload.file
    const ext = file.name.split('.').pop().toLowerCase()

    upload.step = '申请预签名上传地址'
    const presign = ensureOk(
      await presignFile({ fileName: file.name, fileType: ext, bizType: 1, fileSize: file.size }),
      '申请上传地址失败'
    )
    if (presign.bucketName !== 'documents') {
      throw new Error('文件桶异常，请稍后重试')
    }

    upload.step = '直传文件到 MinIO'
    await putFileToMinio(presign.uploadUrl, file, file.type)

    upload.step = '确认上传完成'
    const hash = await sha256OfFile(file)
    ensureOk(await confirmFile(presign.fileId, hash || undefined), '上传确认失败')

    upload.step = '挂载文档到知识库'
    const mountPayload = { fileId: presign.fileId, docName: upload.form.docName.trim(), docType: upload.form.docType }
    const chapterId = String(upload.form.chapterId || '').trim()
    if (chapterId) mountPayload.chapterId = chapterId
    ensureOk(await mountDocument(kbId.value, mountPayload), '挂载文档失败')

    ElMessage.success('上传并挂载成功，文档已进入待处理状态')
    upload.visible = false
    upload.step = ''
    await Promise.all([loadKb(), loadDocs(false)])
  } catch (e) {
    uploadError.submit = e?.message || '上传或挂载失败，请检查网络后重试'
  } finally {
    upload.submitting = false
  }
}

// ---------- 文档详情 ----------

async function fetchDetail(id) {
  detail.loading = true
  detail.error = ''
  try {
    detail.data = ensureOk(await getDocument(id), '获取文档详情失败')
  } catch (e) {
    detail.error = e?.message || String(e)
  } finally {
    detail.loading = false
  }
}

function openDetail(row) {
  detail.visible = true
  detail.data = null
  fetchDetail(row.id)
}

function reloadDetail() {
  if (detail.data?.id) fetchDetail(detail.data.id)
  else if (detail.visible) loadDocs(false)
}

async function openDownload() {
  if (!detail.data?.fileId) return
  detail.downloading = true
  try {
    const data = ensureOk(await getDownloadUrl(detail.data.fileId), '获取下载地址失败')
    if (data?.downloadUrl) {
      // 后端签发的已是附件下载 URL（response-content-disposition=attachment），
      // 用 <a download> 触发可保证浏览器走下载器并沿用原始文件名；
      // 直接 window.open 时部分浏览器仍会把 md/txt 当纯文本渲染，导致中文乱码。
      const a = document.createElement('a')
      a.href = data.downloadUrl
      a.download = detail.data.docName || detail.data.fileName || 'document'
      a.rel = 'noopener'
      document.body.appendChild(a)
      a.click()
      document.body.removeChild(a)
    }
  } catch (e) {
    ElMessage.error(e?.message || '获取下载地址失败')
  } finally {
    detail.downloading = false
  }
}

onMounted(() => {
  loadKb()
  loadDocs()
})

onUnmounted(() => {
  stopTaskPoll()
  if (processingTimer) {
    clearInterval(processingTimer)
    processingTimer = null
  }
})
</script>

<style scoped>
.kb-detail-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.kb-info {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.kb-info__head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.kb-info__desc {
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
}

.kb-meta {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: var(--space-2) var(--space-4);
}

.kb-meta__item {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.kb-meta__item dt {
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.kb-meta__item dd {
  font-size: var(--text-sm);
  color: var(--color-text);
}

.task-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.task-card__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.task-card__title {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.task-no {
  font-family: var(--font-mono);
  font-size: var(--text-xs);
  color: var(--color-text-secondary);
}

.task-card__error {
  font-size: var(--text-sm);
  color: var(--color-danger);
}

.docs-section {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.table-wrap {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  overflow-x: auto;
}

.pager {
  display: flex;
  justify-content: flex-end;
}

.filter-select {
  width: 180px;
  max-width: 100%;
}

.full-width {
  width: 100%;
}

.file-input {
  width: 100%;
  min-height: var(--hit-target);
  font-size: var(--text-sm);
  color: var(--color-text);
}

.upload-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.upload-step {
  font-size: var(--text-sm);
  color: var(--color-info);
}

.form-error {
  font-size: var(--text-sm);
  color: var(--color-danger);
}

.form-actions,
.detail-actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-2);
}

.detail-actions {
  margin-top: var(--space-3);
}
</style>
