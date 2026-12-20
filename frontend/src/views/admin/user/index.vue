<template>
  <div class="user-page">
    <!-- 返回上级 -->
    <BackLink page-title="用户管理" :to="'/admin?group=system'" />

    <div class="page-header">
      <div>
        <h2>用户管理</h2>
        <p class="page-sub">账号由管理员新增或批量导入，学生/教师凭学号（工号）与初始密码激活后登录。</p>
      </div>
      <div class="header-actions">
        <el-button @click="handleDownloadTemplate">下载导入模板</el-button>
        <el-button @click="importVisible = true">批量导入</el-button>
        <el-button type="primary" @click="createVisible = true">新增用户</el-button>
      </div>
    </div>

    <div class="search-bar">
      <el-input
        v-model="queryParams.keyword"
        placeholder="按账号/姓名搜索"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="queryParams.status" placeholder="全部状态" clearable style="width: 140px">
        <el-option label="待激活" :value="2" />
        <el-option label="正常" :value="1" />
        <el-option label="禁用" :value="0" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="userList" border>
        <!-- 规范 §5：表格无数据时不留白，给插图 + 文案 + 引导 -->
        <template #empty>
          <EmptyState title="暂无用户" description="调整筛选条件后重试，或新增用户。" />
        </template>
      <el-table-column prop="userNo" label="学号 / 工号" min-width="130" />
      <el-table-column prop="realName" label="姓名" min-width="100" />
      <el-table-column label="角色" min-width="150">
        <template #default="{ row }">
          <el-select
            v-model="row.role"
            placeholder="未分配"
            style="width: 120px"
            @change="handleRoleChange(row)"
          >
            <el-option
              v-for="role in roleOptions"
              :key="role.id"
              :value="role.id"
              :label="role.roleName"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column prop="phone" label="手机号" min-width="125">
        <template #default="{ row }">{{ row.phone || '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="95">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" effect="light">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" min-width="160">
        <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleResetPassword(row)">重置密码</el-button>
          <el-button
            v-if="row.status === 1"
            link
            type="danger"
            @click="handleStatusChange(row, 0)"
          >禁用</el-button>
          <el-button
            v-else-if="row.status === 0"
            link
            type="success"
            @click="handleStatusChange(row, 1)"
          >启用</el-button>
          <span v-else class="pending-tip">待激活</span>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      :total="total"
      :current-page="queryParams.page"
      :page-size="queryParams.size"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next"
      @current-change="handlePageChange"
      @size-change="handleSizeChange"
    />

    <!-- 新增用户 -->
    <el-dialog v-model="createVisible" title="新增用户" width="480px" @closed="resetCreateForm">
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="90px">
        <el-form-item label="学号/工号" prop="userNo">
          <el-input v-model="createForm.userNo" placeholder="学生学号或教师工号" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="createForm.realName" placeholder="真实姓名" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-radio-group v-model="createForm.role">
            <el-radio :value="1">学生</el-radio>
            <el-radio :value="2">教师</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="createForm.phone" maxlength="11" placeholder="选填，激活时可再绑定" />
        </el-form-item>
        <el-form-item label="初始密码" prop="initialPassword">
          <el-input v-model="createForm.initialPassword" show-password
                    placeholder="留空使用系统默认初始密码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="handleCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 批量导入 -->
    <el-dialog v-model="importVisible" title="批量导入用户" width="600px" @closed="resetImport">
      <p class="import-hint">
        支持 .xlsx / .xls，表头五列：学号/工号、姓名、角色（学生/教师）、手机号、初始密码。
        初始密码留空时使用系统默认初始密码，导入后账号均为待激活。
      </p>
      <div class="import-actions">
        <el-upload
          :auto-upload="false"
          :limit="1"
          accept=".xlsx,.xls"
          :file-list="fileList"
          :on-change="handleFileChange"
          :on-remove="handleFileRemove"
        >
          <el-button>选择文件</el-button>
        </el-upload>
        <el-button link type="primary" @click="handleDownloadTemplate">下载模板</el-button>
      </div>

      <div v-if="importResult" class="import-result">
        <p>
          共 {{ importResult.total }} 行，成功 <strong>{{ importResult.success }}</strong> 行，
          失败 <strong>{{ importResult.failures.length }}</strong> 行
        </p>
        <el-table
          v-if="importResult.failures.length"
          :data="importResult.failures"
          size="small"
          border
          max-height="220"
        >
          <el-table-column prop="row" label="行号" width="70" />
          <el-table-column prop="userNo" label="学号/工号" width="130" />
          <el-table-column prop="reason" label="失败原因" />
        </el-table>
      </div>

      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
        <el-button type="primary" :loading="importing" :disabled="!selectedFile" @click="handleImport">
          开始导入
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listRoles, assignUserRole } from '@/api/v1/rbac'
import {
  pageAdminUsers,
  createUser,
  importUsers,
  downloadTemplate,
  updateUserStatus,
  resetUserPassword
} from '@/api/v1/adminUsers'
import BackLink from '@/components/BackLink.vue'
import EmptyState from '@/components/states/EmptyState.vue'

const loading = ref(false)
const userList = ref([])
const total = ref(0)
const roleOptions = ref([])
const queryParams = reactive({ keyword: '', status: '', page: 1, size: 10 })

const createVisible = ref(false)
const createFormRef = ref(null)
const creating = ref(false)
const createForm = reactive({
  userNo: '',
  realName: '',
  role: 1,
  phone: '',
  initialPassword: ''
})
const createRules = {
  userNo: [{ required: true, message: '请输入学号/工号', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  initialPassword: [{ min: 8, max: 20, message: '初始密码长度需为 8-20 位', trigger: 'blur' }]
}

const importVisible = ref(false)
const importing = ref(false)
const fileList = ref([])
const selectedFile = ref(null)
const importResult = ref(null)

function statusText(status) {
  return { 0: '禁用', 1: '正常', 2: '待激活' }[status] ?? '未知'
}

function statusType(status) {
  return { 0: 'danger', 1: 'success', 2: 'warning' }[status] ?? 'info'
}

function formatTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 19)
}

async function fetchUsers() {
  loading.value = true
  try {
    const res = await pageAdminUsers({
      keyword: queryParams.keyword,
      status: queryParams.status === '' ? undefined : queryParams.status,
      page: queryParams.page,
      size: queryParams.size
    })
    if (res.code === 200) {
      userList.value = res.data.list
      total.value = res.data.total
    }
  } finally {
    loading.value = false
  }
}

async function fetchRoles() {
  const res = await listRoles()
  if (res.code === 200) {
    roleOptions.value = res.data
  }
}

function handleSearch() {
  queryParams.page = 1
  fetchUsers()
}

function handleReset() {
  queryParams.keyword = ''
  queryParams.status = ''
  queryParams.page = 1
  fetchUsers()
}

function handlePageChange(page) {
  queryParams.page = page
  fetchUsers()
}

function handleSizeChange(size) {
  queryParams.size = size
  queryParams.page = 1
  fetchUsers()
}

async function handleRoleChange(row) {
  const res = await assignUserRole({ userId: row.id, roleId: row.role })
  if (res.code === 200) {
    ElMessage.success('角色已更新')
  } else {
    ElMessage.error(res.msg || '角色更新失败')
    fetchUsers()
  }
}

async function handleCreate() {
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return
  creating.value = true
  try {
    const res = await createUser({
      userNo: createForm.userNo,
      realName: createForm.realName,
      role: createForm.role,
      phone: createForm.phone,
      initialPassword: createForm.initialPassword
    })
    if (res.code === 200) {
      ElMessage.success('用户已创建，账号为待激活状态')
      createVisible.value = false
      fetchUsers()
    } else {
      ElMessage.error(res.msg || '创建失败')
    }
  } catch (error) {
    ElMessage.error(error.response?.data?.msg || '创建失败')
  } finally {
    creating.value = false
  }
}

function resetCreateForm() {
  createFormRef.value?.resetFields()
  createForm.userNo = ''
  createForm.realName = ''
  createForm.role = 1
  createForm.phone = ''
  createForm.initialPassword = ''
}

async function handleStatusChange(row, status) {
  const action = status === 0 ? '禁用' : '启用'
  try {
    await ElMessageBox.confirm(`确定${action}「${row.realName || row.userNo}」的账号？`, `${action}账号`, {
      type: 'warning'
    })
  } catch {
    return
  }
  const res = await updateUserStatus(row.id, status)
  if (res.code === 200) {
    ElMessage.success(`已${action}`)
    fetchUsers()
  } else {
    ElMessage.error(res.msg || `${action}失败`)
  }
}

async function handleResetPassword(row) {
  try {
    await ElMessageBox.confirm(
      `确定重置「${row.realName || row.userNo}」的密码？重置后账号回到待激活，用户需用初始密码重新激活。`,
      '重置密码',
      { type: 'warning' }
    )
  } catch {
    return
  }
  const res = await resetUserPassword(row.id)
  if (res.code === 200) {
    ElMessage.success('已重置为默认初始密码')
    fetchUsers()
  } else {
    ElMessage.error(res.msg || '重置失败')
  }
}

function handleFileChange(file) {
  selectedFile.value = file.raw
  fileList.value = [file]
  importResult.value = null
}

function handleFileRemove() {
  selectedFile.value = null
  fileList.value = []
}

async function handleImport() {
  if (!selectedFile.value) return
  importing.value = true
  try {
    const res = await importUsers(selectedFile.value)
    if (res.code === 200) {
      importResult.value = res.data
      ElMessage.success(`导入完成：成功 ${res.data.success} 行`)
      fetchUsers()
    } else {
      ElMessage.error(res.msg || '导入失败')
    }
  } catch (error) {
    ElMessage.error(error.response?.data?.msg || '导入失败')
  } finally {
    importing.value = false
  }
}

function resetImport() {
  selectedFile.value = null
  fileList.value = []
  importResult.value = null
}

async function handleDownloadTemplate() {
  try {
    const blob = await downloadTemplate()
    const url = URL.createObjectURL(blob instanceof Blob ? blob : new Blob([blob]))
    const link = document.createElement('a')
    link.href = url
    link.download = '用户导入模板.xlsx'
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    ElMessage.error('模板下载失败')
  }
}

onMounted(() => {
  fetchRoles()
  fetchUsers()
})
</script>

<style scoped>
.user-page {
  padding: 24px;
}
.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.page-header h2 {
  margin: 0 0 4px;
}
.page-sub {
  margin: 0;
  font-size: 13.5px;
  color: var(--muted);
}
.header-actions {
  display: flex;
  gap: 8px;
  flex: none;
}
.search-bar {
  display: flex;
  gap: var(--space-2);
  margin-bottom: var(--space-3);
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
.pending-tip {
  font-size: var(--text-xs);
  color: var(--muted);
}
.import-hint {
  margin: 0 0 var(--space-3);
  font-size: 13.5px;
  line-height: 1.7;
  color: var(--muted);
}
.import-actions {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}
.import-result {
  margin-top: var(--space-3);
}
.import-result p {
  margin: 0 0 8px;
  font-size: var(--text-sm);
}
</style>
