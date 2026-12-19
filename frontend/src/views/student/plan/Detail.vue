<template>
  <div class="plan-page">
    <!-- 返回上级 -->
    <RouterLink class="es-back" :to="'/student/plans'">
      <span aria-hidden="true">←</span>返回计划列表
    </RouterLink>

    <header class="page-header">
      <div>
        <h2>{{ detail.title || '计划详情' }}</h2>
        <p class="hint" v-if="detail.planId">
          {{ detail.courseName || '—' }} · {{ planTypeLabel(detail.planType) }}
          <template v-if="detail.startDate"> · {{ detail.startDate }} 起</template>
        </p>
      </div>
      <div class="header-actions">
        <el-button @click="router.back()">返回</el-button>
        <el-button @click="load">刷新</el-button>
      </div>
    </header>

    <el-card shadow="never" v-loading="loading" class="summary-card">
      <el-row :gutter="16">
        <el-col :span="6">
          <div class="summary-item">
            <div class="label">整体进度</div>
            <el-progress :percentage="detail.progress ?? 0" :status="detail.status === 2 ? 'success' : ''" />
          </div>
        </el-col>
        <el-col :span="6">
          <div class="summary-item">
            <div class="label">任务完成</div>
            <div class="value">{{ detail.finishedCount ?? 0 }} / {{ detail.itemCount ?? 0 }}</div>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="summary-item">
            <div class="label">状态</div>
            <el-tag :type="statusTagType(detail.status)" size="small">{{ statusLabel(detail.status) }}</el-tag>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="summary-item">
            <div class="label">创建时间</div>
            <div class="value-sm">{{ detail.createTime || '—' }}</div>
          </div>
        </el-col>
      </el-row>
    </el-card>

    <el-card shadow="never" style="margin-top: 16px">
      <template #header><b>任务项（按记忆曲线 6 阶段）</b></template>
      <el-table :data="tasks" v-loading="loading">
        <el-table-column prop="kpName" label="知识点" min-width="160">
          <template #default="{ row }">{{ row.kpName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="stageLabel" label="阶段" width="100" />
        <el-table-column prop="remindAt" label="提醒时间" min-width="170" />
        <el-table-column prop="remindContent" label="提醒内容" min-width="180">
          <template #default="{ row }">{{ row.remindContent || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="taskStatusType(row.status)" size="small">{{ taskStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 0"
              type="primary"
              link
              size="small"
              :loading="finishingId === row.taskId"
              @click="handleFinish(row)"
            >
              完成
            </el-button>
            <span v-else-if="row.status === 1" class="muted">已完成</span>
            <span v-else class="muted">已跳过</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getPlanDetail } from '@/api/v1/studyPlan'
import { finishTask } from '@/api/v1/planTask'

const route = useRoute()
const router = useRouter()
const planId = Number(route.params.planId)

const loading = ref(false)
const finishingId = ref(null)
const detail = reactive({})
const tasks = ref([])

function planTypeLabel(t) {
  return { 1: '预习', 2: '复习', 3: '备考' }[t] || '—'
}
function statusLabel(s) {
  return { 0: '未开始', 1: '进行中', 2: '已完成', 3: '已过期' }[s] || '—'
}
function statusTagType(s) {
  return { 0: 'info', 1: 'warning', 2: 'success', 3: 'danger' }[s] || 'info'
}
function taskStatusLabel(s) {
  return { 0: '待完成', 1: '已完成', 2: '已跳过' }[s] || '—'
}
function taskStatusType(s) {
  return { 0: 'warning', 1: 'success', 2: 'info' }[s] || 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await getPlanDetail(planId)
    if (res.code === 200) {
      Object.assign(detail, res.data || {})
      tasks.value = res.data?.planTasks || []
    } else {
      ElMessage.error(res.msg || '加载计划详情失败')
    }
  } catch (e) {
    ElMessage.error('加载计划详情失败：' + (e.response?.data?.msg || e.message))
  } finally {
    loading.value = false
  }
}

async function handleFinish(row) {
  finishingId.value = row.taskId
  try {
    const res = await finishTask(row.taskId)
    if (res.code === 200) {
      ElMessage.success(res.data?.repeated ? '该任务已是完成状态' : '任务已完成')
      load()
    } else {
      ElMessage.error(res.msg || '完成失败')
    }
  } catch (e) {
    ElMessage.error('完成失败：' + (e.response?.data?.msg || e.message))
  } finally {
    finishingId.value = null
  }
}

onMounted(load)
</script>

<style scoped>
.plan-page {
  padding: 20px 24px 32px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}
.page-header h2 {
  margin: 0 0 6px;
  font-size: 20px;
}
.hint {
  margin: 0;
  color: #909399;
  font-size: 13px;
}
.header-actions {
  display: flex;
  gap: 8px;
}
.summary-card .summary-item {
  text-align: center;
}
.summary-card .label {
  font-size: 12px;
  color: #909399;
  margin-bottom: 6px;
}
.summary-card .value {
  font-size: 20px;
  font-weight: 600;
}
.summary-card .value-sm {
  font-size: 14px;
}
.muted {
  color: #909399;
  font-size: 12px;
}
</style>
