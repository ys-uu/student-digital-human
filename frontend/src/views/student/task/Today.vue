<template>
  <div class="task-page">
    <header class="page-header">
      <div>
        <h2>今日任务</h2>
        <p class="hint">今日到期与逾期未完成的复习任务。完成后点「刷新」确认状态；通知已读与任务完成相互独立。</p>
      </div>
      <div class="header-actions">
        <el-button @click="router.push(backTarget)">返回</el-button>
        <el-button type="primary" :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <el-row :gutter="16" class="stats-row">
      <el-col :span="8">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value">{{ pendingCount }}</div>
          <div class="stat-label">待完成（含逾期）</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value warn">{{ overdueCount }}</div>
          <div class="stat-label">已逾期</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value success">{{ doneCount }}</div>
          <div class="stat-label">今日已完成</div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never">
      <template #header>
        <div class="table-header">
          <b>任务列表</b>
          <el-button link size="small" @click="router.push('/student/notifications')">到期提醒走通知中心 →</el-button>
        </div>
      </template>

      <el-table :data="tasks" v-loading="loading">
        <el-table-column prop="courseName" label="课程" min-width="140">
          <template #default="{ row }">{{ row.courseName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="planTitle" label="所属计划" min-width="160" />
        <el-table-column prop="kpName" label="知识点" min-width="150">
          <template #default="{ row }">{{ row.kpName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="stageLabel" label="阶段" width="90" />
        <el-table-column prop="remindContent" label="提醒内容" min-width="180">
          <template #default="{ row }">{{ row.remindContent || '—' }}</template>
        </el-table-column>
        <el-table-column label="提醒时间" width="170">
          <template #default="{ row }">{{ row.remindAt || '—' }}</template>
        </el-table-column>
        <el-table-column label="到期状态" width="110">
          <template #default="{ row }">
            <el-tag :type="dueStatusType(row.dueStatus)" size="small">{{ dueStatusLabel(row.dueStatus) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 0"
              type="primary"
              size="small"
              :loading="finishingId === row.taskId"
              @click="handleFinish(row)"
            >
              完成
            </el-button>
            <el-button v-else link type="success" size="small" disabled>已完成</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !tasks.length" description="今日暂无任务" :image-size="100" />
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getTodayTasks, finishTask } from '@/api/v1/planTask'
import { backToConsole } from '@/utils/consoleNav'

const router = useRouter()
const route = useRoute()
// 「返回」回到来源工作台分组，没有 group 时回工作台首页
const backTarget = computed(() => backToConsole({ role: 'student', route }))
const loading = ref(false)
const finishingId = ref(null)
const tasks = ref([])

const pendingCount = computed(() => tasks.value.filter((t) => t.status === 0).length)
const overdueCount = computed(() => tasks.value.filter((t) => t.status === 0 && t.dueStatus === 2).length)
const doneCount = computed(() => tasks.value.filter((t) => t.status === 1).length)

function dueStatusLabel(s) {
  return { 1: '今日待办', 2: '已逾期', 3: '今日已完成' }[s] || '—'
}
function dueStatusType(s) {
  return { 1: 'warning', 2: 'danger', 3: 'success' }[s] || 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await getTodayTasks()
    if (res.code === 200) {
      tasks.value = res.data || []
    } else {
      ElMessage.error(res.msg || '加载今日任务失败')
    }
  } catch (e) {
    ElMessage.error('加载今日任务失败：' + (e.response?.data?.msg || e.message))
  } finally {
    loading.value = false
  }
}

async function handleFinish(row) {
  finishingId.value = row.taskId
  try {
    const res = await finishTask(row.taskId)
    if (res.code === 200) {
      if (res.data?.repeated) {
        ElMessage.info('该任务已是完成状态，未重复计数')
      } else {
        ElMessage.success('任务已完成，计划进度已更新')
      }
      await load()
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
.task-page {
  padding: var(--space-4) 24px 32px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}
.page-header h2 {
  margin: 0 0 var(--space-2);
  font-size: 20px;
}
.hint {
  margin: 0;
  color: var(--color-muted);
  font-size: var(--text-sm);
}
.header-actions {
  display: flex;
  gap: 8px;
}
.stats-row {
  margin-bottom: 16px;
}
.stat-card {
  text-align: center;
}
.stat-value {
  font-size: 26px;
  font-weight: 600;
  color: var(--color-primary);
}
.stat-value.warn {
  color: var(--color-danger);
}
.stat-value.success {
  color: var(--color-success);
}
.stat-label {
  margin-top: 4px;
  font-size: var(--text-sm);
  color: var(--color-muted);
}
.table-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
