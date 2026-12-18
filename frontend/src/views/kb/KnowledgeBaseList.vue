<template>
  <div class="es-page kb-page">
    <PageHeader
      title="知识库管理"
      description="创建私有、公共或课程知识库；进入详情后上传资料、挂载文档并查看入库状态。"
      :breadcrumb="breadcrumb"
      :back-to="homePath"
      :back-text="backText"
    >
      <template #actions>
        <el-button class="es-hit" :loading="loading" @click="fetchList">刷新</el-button>
        <el-button type="primary" class="es-hit" @click="openCreate">新建知识库</el-button>
      </template>
    </PageHeader>

    <FilterBar :loading="loading" @submit="handleSearch" @reset="handleReset">
      <FilterField label="可见范围" for-id="f-kb-visibility">
        <el-select id="f-kb-visibility" v-model="query.visibility" clearable placeholder="全部" class="filter-select">
          <el-option label="私有库（仅本人）" :value="1" />
          <el-option label="公共库（全体）" :value="2" />
          <el-option label="课程库（课程成员）" :value="3" />
        </el-select>
      </FilterField>
      <FilterField label="知识库名称" for-id="f-kb-keyword">
        <el-input id="f-kb-keyword" v-model="query.keyword" clearable placeholder="输入名称关键字" @keyup.enter="handleSearch" />
      </FilterField>
    </FilterBar>

    <LoadingSkeleton v-if="loading && !list.length" variant="table" :rows="6" />
    <ErrorState v-else-if="error && !list.length" :message="error" @retry="fetchList" />
    <EmptyState
      v-else-if="!list.length"
      title="暂无知识库"
      description="还没有可访问的知识库，点击下方按钮创建第一个知识库。"
      action-text="新建知识库"
      @action="openCreate"
    />
    <div v-else class="table-wrap es-card">
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="inline-alert" />
      <el-table v-loading="loading" :data="list" stripe>
        <el-table-column prop="kbName" label="知识库名称" min-width="180" show-overflow-tooltip />
        <el-table-column label="可见范围" width="140">
          <template #default="{ row }">
            <span class="es-tag" :class="visibilityTag(row.visibility)">{{ visibilityLabel(row.visibility) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="关联课程" width="120">
          <template #default="{ row }">{{ row.courseId ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="docCount" label="文档数" width="100" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="es-tag" :class="row.status === 1 ? 'es-tag--success' : 'es-tag--neutral'">
              {{ row.status === 1 ? '正常' : '停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" min-width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" class="es-hit" @click="goDetail(row)">查看</el-button>
            <el-button v-if="canManage(row)" link type="primary" class="es-hit" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="canManage(row)" link type="danger" class="es-hit" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          background
          layout="total, prev, pager, next"
          :total="total"
          :current-page="query.page"
          :page-size="query.page_size"
          @current-change="handlePageChange"
        />
      </div>
    </div>

    <!-- 新建 / 编辑知识库 -->
    <el-dialog v-model="dialog.visible" :title="dialog.mode === 'create' ? '新建知识库' : '编辑知识库'" width="520px">
      <form class="kb-form" novalidate @submit.prevent="submitForm">
        <FilterField label="知识库名称" for-id="f-kb-name" required :error="formError.kbName">
          <el-input
            id="f-kb-name"
            v-model="form.kbName"
            maxlength="100"
            placeholder="如：数据结构导学资料"
            @blur="validateField('kbName')"
          />
        </FilterField>
        <FilterField label="描述" for-id="f-kb-desc" :error="formError.description">
          <el-input
            id="f-kb-desc"
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="500"
            placeholder="可选，说明知识库用途"
            @blur="validateField('description')"
          />
        </FilterField>
        <FilterField
          label="可见范围"
          for-id="f-kb-vis"
          required
          :error="formError.visibility"
          :hint="dialog.mode === 'edit' ? '可见范围创建后不可修改' : '公共库仅教师/教务可创建'"
        >
          <el-select
            id="f-kb-vis"
            v-model="form.visibility"
            :disabled="dialog.mode === 'edit'"
            class="full-width"
            @change="validateField('visibility')"
          >
            <el-option label="私有库（仅本人可见）" :value="1" />
            <el-option v-if="isTeacherOrAdmin" label="公共库（全体登录用户可见）" :value="2" />
            <el-option label="课程库（课程成员/任课教师可见）" :value="3" />
          </el-select>
        </FilterField>
        <FilterField
          v-if="form.visibility === 3"
          label="关联课程 ID"
          for-id="f-kb-course"
          required
          :error="formError.courseId"
          hint="填写开课记录 course.id（数字）"
        >
          <el-input
            id="f-kb-course"
            v-model="form.courseId"
            inputmode="numeric"
            placeholder="如：1"
            @blur="validateField('courseId')"
          />
        </FilterField>
        <FilterField v-if="dialog.mode === 'edit'" label="状态" for-id="f-kb-status">
          <el-select id="f-kb-status" v-model="form.status" class="full-width">
            <el-option label="正常" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </FilterField>

        <p v-if="formError.submit" class="submit-error" role="alert">{{ formError.submit }}</p>
        <div class="form-actions">
          <el-button type="primary" class="es-hit" native-type="submit" :loading="dialog.submitting" :disabled="dialog.submitting">
            {{ dialog.mode === 'create' ? '创建' : '保存' }}
          </el-button>
          <el-button class="es-hit" :disabled="dialog.submitting" @click="dialog.visible = false">取消</el-button>
        </div>
      </form>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { backToConsole } from '@/utils/consoleNav'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import FilterBar from '@/components/FilterBar.vue'
import FilterField from '@/components/FilterField.vue'
import EmptyState from '@/components/states/EmptyState.vue'
import ErrorState from '@/components/states/ErrorState.vue'
import LoadingSkeleton from '@/components/states/LoadingSkeleton.vue'
import { useUserStore } from '@/stores/user'
import { createKb, deleteKb, ensureOk, listKb, updateKb } from '@/api/v1/kb'

const router = useRouter()
const route = useRoute()
// 返回工作台时带上来源分组（工具函数内部做白名单校验，见 utils/consoleNav.js）
const userStore = useUserStore()

const loading = ref(false)
const error = ref('')
const list = ref([])
const total = ref(0)
const query = reactive({ visibility: null, keyword: '', page: 1, page_size: 10 })

const dialog = reactive({ visible: false, mode: 'create', submitting: false, id: null })
const form = reactive({ kbName: '', description: '', visibility: 1, courseId: '', status: 1 })
const formError = reactive({ kbName: '', description: '', visibility: '', courseId: '', submit: '' })

const roleName = computed(() => userStore.roleName || '')
const isTeacherOrAdmin = computed(() => ['teacher', 'admin'].includes(roleName.value))
const homePath = computed(() => backToConsole({
  role: roleName.value,
  route: { query: route.query }
}))
const backText = computed(() => (roleName.value === 'student' ? '返回学生工作台' : '返回工作台'))
const breadcrumb = computed(() => [
  { text: roleName.value === 'admin' ? '工作台' : '工作台', to: homePath.value },
  { text: '知识库管理' }
])

const VISIBILITY = {
  1: { label: '私有库', tag: 'es-tag--neutral' },
  2: { label: '公共库', tag: 'es-tag--info' },
  3: { label: '课程库', tag: 'es-tag--success' }
}
const visibilityLabel = v => VISIBILITY[v]?.label || '未知'
const visibilityTag = v => VISIBILITY[v]?.tag || 'es-tag--neutral'

function fmtTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 19)
}

function canManage(row) {
  return String(row.ownerId) === String(userStore.userInfo?.id) || roleName.value === 'admin'
}

async function fetchList() {
  loading.value = true
  error.value = ''
  try {
    const params = { page: query.page, page_size: query.page_size }
    if (query.visibility !== null && query.visibility !== '') params.visibility = query.visibility
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    const data = ensureOk(await listKb(params), '获取知识库列表失败')
    list.value = data?.list || []
    total.value = Number(data?.total || 0)
  } catch (e) {
    list.value = []
    total.value = 0
    error.value = e?.message || String(e)
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  fetchList()
}

function handleReset() {
  query.visibility = null
  query.keyword = ''
  query.page = 1
  fetchList()
}

function handlePageChange(page) {
  query.page = page
  fetchList()
}

function resetForm() {
  form.kbName = ''
  form.description = ''
  form.visibility = 1
  form.courseId = ''
  form.status = 1
  Object.assign(formError, { kbName: '', description: '', visibility: '', courseId: '', submit: '' })
}

function openCreate() {
  resetForm()
  if (isTeacherOrAdmin.value) form.visibility = 2
  dialog.mode = 'create'
  dialog.id = null
  dialog.visible = true
}

function openEdit(row) {
  resetForm()
  dialog.mode = 'edit'
  dialog.id = row.id
  form.kbName = row.kbName || ''
  form.description = row.description || ''
  form.visibility = row.visibility
  form.courseId = row.courseId || ''
  form.status = row.status ?? 1
  dialog.visible = true
}

function validateField(field) {
  if (field === 'kbName') {
    formError.kbName = form.kbName.trim() ? '' : '请输入知识库名称'
  }
  if (field === 'description') {
    formError.description = (form.description || '').length > 500 ? '描述不能超过 500 字' : ''
  }
  if (field === 'visibility') {
    formError.visibility = form.visibility ? '' : '请选择可见范围'
    if (form.visibility !== 3) formError.courseId = ''
  }
  if (field === 'courseId') {
    formError.courseId = /^\d+$/.test(String(form.courseId).trim()) ? '' : '请输入数字课程 ID'
  }
  return !formError[field]
}

function validateForm() {
  validateField('kbName')
  validateField('description')
  validateField('visibility')
  if (dialog.mode === 'create' && form.visibility === 3) validateField('courseId')
  formError.submit = ''
  return !formError.kbName && !formError.description && !formError.visibility && !formError.courseId
}

async function submitForm() {
  if (dialog.submitting) return
  if (!validateForm()) return
  dialog.submitting = true
  formError.submit = ''
  try {
    if (dialog.mode === 'create') {
      const payload = {
        kbName: form.kbName.trim(),
        description: form.description?.trim() || null,
        visibility: form.visibility
      }
      if (form.visibility === 3) payload.courseId = String(form.courseId).trim()
      ensureOk(await createKb(payload), '创建知识库失败')
      ElMessage.success('知识库创建成功')
    } else {
      ensureOk(
        await updateKb(dialog.id, {
          kbName: form.kbName.trim(),
          description: form.description?.trim() || '',
          status: form.status
        }),
        '更新知识库失败'
      )
      ElMessage.success('知识库已更新')
    }
    dialog.visible = false
    await fetchList()
  } catch (e) {
    formError.submit = e?.message || '提交失败，请稍后重试'
  } finally {
    dialog.submitting = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确认删除知识库「${row.kbName}」？库内仍有文档时需先移除文档。`,
      '删除知识库',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    ensureOk(await deleteKb(row.id), '删除知识库失败')
    ElMessage.success('知识库已删除')
    if (list.value.length === 1 && query.page > 1) query.page -= 1
    await fetchList()
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}

function goDetail(row) {
  // 带上 group，详情页「返回知识库列表」再带回来，最终回到原工作台分组
  router.push({
    path: `/kb/${row.id}`,
    query: route.query.group ? { group: String(route.query.group) } : {}
  })
}

onMounted(fetchList)
</script>

<style scoped>
.kb-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.filter-select {
  width: 220px;
  max-width: 100%;
}

.full-width {
  width: 100%;
}

.table-wrap {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  overflow-x: auto;
}

.inline-alert {
  margin-bottom: var(--space-1);
}

.pager {
  display: flex;
  justify-content: flex-end;
}

.kb-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.form-actions {
  display: flex;
  gap: var(--space-2);
  justify-content: flex-end;
  margin-top: var(--space-2);
}

.submit-error {
  font-size: var(--text-sm);
  color: var(--color-danger);
}
</style>
