<template>
  <EnrollmentWorkspace title="入班审批" back="/teacher?group=class">
    <section class="enrollment-panel">
      <div class="enrollment-toolbar">
        <el-button :loading="loading" @click="load">刷新申请</el-button>
        <span>待审批 {{ total }} 条</span>
      </div>
      <el-alert v-if="error" class="enrollment-alert" :title="error" type="error" :closable="false" show-icon />
      <el-table v-loading="loading" :data="applications" row-key="id" empty-text="暂无待审批申请">
        <el-table-column prop="className" label="班级" min-width="150" />
        <el-table-column prop="studentName" label="学生" min-width="110" />
        <el-table-column prop="studentNo" label="学号" min-width="120" />
        <el-table-column label="申请时间" min-width="170">
          <template #default="{ row }">{{ row.requestedAt.replace('T', ' ') }}</template>
        </el-table-column>
        <el-table-column label="审批" width="160">
          <template #default="{ row }">
            <el-button link type="primary" :disabled="Boolean(reviewing)" @click="review(row, 'APPROVED')">同意</el-button>
            <el-popconfirm title="确定拒绝这条入班申请？" @confirm="review(row, 'REJECTED')">
              <template #reference>
                <el-button link type="danger" :disabled="Boolean(reviewing)">拒绝</el-button>
              </template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > pageSize" v-model:current-page="page" class="enrollment-pagination"
        :total="total" :page-size="pageSize" layout="prev, pager, next" @current-change="load" />
    </section>
  </EnrollmentWorkspace>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import EnrollmentWorkspace from '@/components/EnrollmentWorkspace.vue'
import { enrollmentError, listPendingApplications, reviewApplication } from '@/api/v1/enrollment'
import { joinInboxRevision, pendingJoinCount } from '@/composables/useEnrollmentNotifications'

const applications = ref([])
const loading = ref(false)
const reviewing = ref(null)
const error = ref('')
const total = ref(0)
const page = ref(1)
const pageSize = 20
let loadVersion = 0

async function load() {
  const version = ++loadVersion
  loading.value = true
  error.value = ''
  try {
    const result = await listPendingApplications({ page: page.value, page_size: pageSize })
    if (version !== loadVersion) return
    total.value = result.total
    const lastPage = Math.max(1, Math.ceil(result.total / pageSize))
    if (page.value > lastPage) {
      page.value = lastPage
      return load()
    }
    applications.value = result.list
  } catch (failure) {
    if (version === loadVersion) error.value = enrollmentError(failure)
  } finally {
    if (version === loadVersion) loading.value = false
  }
}

async function review(row, decision) {
  if (reviewing.value) return
  reviewing.value = row.id
  try {
    await reviewApplication(row.id, decision)
    ElMessage.success(decision === 'APPROVED' ? '已同意，学生已加入班级' : '已拒绝入班申请')
  } catch (failure) {
    ElMessage.error(enrollmentError(failure))
  } finally {
    reviewing.value = null
    joinInboxRevision.value++
  }
}

onMounted(load)
watch([joinInboxRevision, pendingJoinCount], load)
</script>
