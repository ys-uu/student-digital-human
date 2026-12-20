<template>
  <div class="notice-page">
    <header class="page-header">
      <div>
        <h2>通知提醒</h2>
        <p class="hint">
          教师发布学习任务后，到期提醒由后端定时任务扫描生成，本页每 5 秒自动刷新。
        </p>
      </div>
      <div class="actions">
        <el-tag v-if="unread > 0" type="danger">未读 {{ unread }}</el-tag>
        <RouterLink class="es-back" :to="backTarget">← 返回</RouterLink>
      </div>
    </header>

    <el-card v-loading="loading" shadow="never">
      <el-table :data="list" stripe max-height="560">
        <el-table-column prop="sendAt" label="提醒时间" width="170">
          <template #default="{ row }">{{ fmtTime(row.sendAt) }}</template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template #default="{ row }">{{ bizLabel(row.bizType) }}</template>
        </el-table-column>
        <el-table-column prop="title" label="标题" width="120" />
        <el-table-column prop="content" label="内容" show-overflow-tooltip />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.readStatus === 0 ? 'danger' : 'info'" size="small">
              {{ row.readStatus === 0 ? '未读' : '已读' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="row.readStatus === 1" @click="handleRead(row)">
              标记已读
            </el-button>
            <el-button link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <p v-if="!list.length" class="empty">暂无提醒，等待教师发布学习任务～</p>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listNotifications, markNotificationRead, deleteMyNotification } from '@/api/v1/notification'
import { backToConsole } from '@/utils/consoleNav'

const router = useRouter()
const route = useRoute()
// 从工作台某个分组进来就回该分组，直接访问则回工作台首页
const backTarget = computed(() => backToConsole({ role: 'student', route }))
const loading = ref(false)
const list = ref([])
let timer = null

const unread = computed(() => list.value.filter((n) => n.readStatus === 0).length)

function bizLabel(type) {
  const map = { 1: '作业截止', 2: '复习提醒', 3: '疲劳提醒', 4: '学情预警', 5: '系统通知' }
  return map[type] || '通知'
}

function fmtTime(t) {
  return t ? t.replace('T', ' ').slice(0, 19) : ''
}

async function loadList() {
  loading.value = !list.value.length
  try {
    const res = await listNotifications()
    if (res.code === 200) {
      list.value = res.data || []
    }
  } catch (e) { /* 轮询失败静默，下次重试 */ } finally {
    loading.value = false
  }
}

async function handleRead(row) {
  try {
    const res = await markNotificationRead(row.id)
    if (res.code === 200) {
      ElMessage.success('已标记为已读')
      loadList()
    }
  } catch (e) {
    ElMessage.error('操作失败：' + (e.response?.data?.msg || e.message))
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm('删除后不可恢复，对应复习提醒会同时置为已跳过，确认删除？', '删除通知', {
      type: 'warning'
    })
  } catch (e) {
    return
  }
  try {
    const res = await deleteMyNotification(row.id)
    if (res.code === 200) {
      ElMessage.success('已删除')
      loadList()
    } else {
      ElMessage.error(res.msg || '删除失败')
    }
  } catch (e) {
    ElMessage.error('删除失败：' + (e.response?.data?.msg || e.message))
  }
}

onMounted(() => {
  loadList()
  timer = setInterval(loadList, 5000)
})
onUnmounted(() => {
  if (timer) clearInterval(timer)
})
</script>

<style scoped>
.notice-page {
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
  margin: 4px 0 0;
  color: var(--color-muted);
  font-size: var(--text-sm);
}
.actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.empty {
  text-align: center;
  color: var(--color-disabled);
  padding: var(--space-4) 0;
  font-size: var(--text-sm);
}
</style>
