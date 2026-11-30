<template>
  <div class="reminder-demo">
    <h3>学习提醒 · 演示控制台</h3>
    <p class="hint">仅教务可见。用于演示「造到期任务 → 扫描 → 生成通知」完整链路。</p>

    <el-row :gutter="16">
      <!-- ① 造测试数据 -->
      <el-col :span="8">
        <el-card shadow="never" class="card">
          <template #header><b>① 造到期任务</b></template>
          <el-form :model="form" label-width="80px" size="default">
            <el-form-item label="学生ID">
              <el-input v-model.number="form.userId" placeholder="如 6" />
            </el-form-item>
            <el-form-item label="多久后到期">
              <el-select v-model="form.offsetSeconds" style="width:100%">
                <el-option v-for="s in [0, 30, 60, 90]" :key="s" :label="s === 0 ? '立即到期' : `${s} 秒后`" :value="s" />
              </el-select>
            </el-form-item>
            <el-form-item label="知识点ID">
              <el-input v-model.number="form.kpId" placeholder="默认 1" />
            </el-form-item>
            <el-form-item label="提醒内容">
              <el-input v-model="form.content" placeholder="可空，默认考点抽背" />
            </el-form-item>
            <el-button type="primary" :loading="creating" @click="handleCreate">生成测试提醒</el-button>
          </el-form>
        </el-card>
      </el-col>

      <!-- ② 扫描控制 -->
      <el-col :span="8">
        <el-card shadow="never" class="card">
          <template #header><b>② 扫描控制</b></template>
          <p class="scan-line">下次自动扫描：<el-tag>{{ formatCountdown(nextScanIn) }}</el-tag></p>
          <p class="scan-line" v-if="lastScan">最近扫描：{{ lastScan.tip }}</p>
          <el-button type="success" :loading="scanning" @click="handleScan">立即执行扫描</el-button>
        </el-card>
      </el-col>

      <!-- ③ 实时通知流 -->
      <el-col :span="8">
        <el-card shadow="never" class="card">
          <template #header>
            <div class="notice-head">
              <span>
                <b>③ 通知流</b>
                <el-tag type="danger" class="unread-tag" v-if="unreadCount > 0">未读 {{ unreadCount }}</el-tag>
              </span>
              <el-button
                link
                type="danger"
                size="small"
                :disabled="!notifications.length"
                @click="handleClear"
              >
                清空
              </el-button>
            </div>
          </template>
          <el-table :data="notifications" size="small" max-height="320" stripe>
            <el-table-column prop="sendAt" label="时间" width="150">
              <template #default="{ row }">{{ fmtTime(row.sendAt) }}</template>
            </el-table-column>
            <el-table-column prop="title" label="标题" width="90" />
            <el-table-column prop="content" label="内容" show-overflow-tooltip />
            <el-table-column label="状态" width="70">
              <template #default="{ row }">
                <el-tag :type="row.readStatus === 0 ? 'danger' : 'info'" size="small">
                  {{ row.readStatus === 0 ? '未读' : '已读' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="110">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="row.readStatus === 1" @click="handleRead(row)">
                  已读
                </el-button>
                <el-button link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <p v-if="!notifications.length" class="empty">暂无通知</p>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { scanRemindersNow, createDemoReminder } from '@/api/v1/reminder'
import {
  listUserNotifications,
  markNotificationRead,
  deleteUserNotification,
  clearUserNotifications
} from '@/api/v1/notification'

const form = reactive({ userId: 6, offsetSeconds: 0, kpId: 1, content: '' })
const creating = ref(false)
const scanning = ref(false)
const lastScan = ref(null)
const nextScanIn = ref(300)      // 倒计时（秒），仅展示，默认 5min
const notifications = ref([])
const unreadCount = ref(0)
let pollTimer = null
let cdTimer = null

// 拉取目标学生的通知列表与未读数
async function loadNotifications() {
  try {
    const res = await listUserNotifications(form.userId)
    if (res.code === 200) {
      notifications.value = res.data.list || []
      unreadCount.value = res.data.unread || 0
    }
  } catch (e) { /* 轮询失败静默，下次重试 */ }
}

async function handleCreate() {
  creating.value = true
  try {
    const res = await createDemoReminder({
      userId: form.userId,
      offsetSeconds: form.offsetSeconds,
      kpId: form.kpId || undefined,
      content: form.content || undefined
    })
    if (res.code === 200) {
      ElMessage.success(res.data.tip || '已生成测试提醒')
      loadNotifications()
    } else {
      ElMessage.error(res.msg || '生成失败')
    }
  } catch (e) {
    ElMessage.error('生成失败：' + (e.response?.data?.msg || e.message))
  } finally {
    creating.value = false
  }
}

async function handleScan() {
  scanning.value = true
  try {
    const res = await scanRemindersNow()
    if (res.code === 200) {
      lastScan.value = res.data
      nextScanIn.value = 300
      ElMessage.success(res.data.tip || '扫描完成')
      loadNotifications()
    } else {
      ElMessage.error(res.msg || '扫描失败')
    }
  } catch (e) {
    ElMessage.error('扫描失败：' + (e.response?.data?.msg || e.message))
  } finally {
    scanning.value = false
  }
}

async function handleRead(row) {
  try {
    const res = await markNotificationRead(row.id)
    if (res.code === 200) loadNotifications()
  } catch (e) { /* ignore */ }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm('删除后不可恢复，且对应复习提醒会被置为已跳过，确认删除？', '删除通知', {
      type: 'warning'
    })
  } catch (e) {
    return
  }
  try {
    const res = await deleteUserNotification(row.id, form.userId)
    if (res.code === 200) {
      ElMessage.success('已删除')
      loadNotifications()
    } else {
      ElMessage.error(res.msg || '删除失败')
    }
  } catch (e) {
    ElMessage.error('删除失败：' + (e.response?.data?.msg || e.message))
  }
}

async function handleClear() {
  try {
    await ElMessageBox.confirm(
      `确认清空学生 ${form.userId} 的全部通知？对应复习提醒会同时置为已跳过，不会再次生成。`,
      '清空通知',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await clearUserNotifications(form.userId)
    if (res.code === 200) {
      ElMessage.success(res.data.tip || '已清空')
      loadNotifications()
    } else {
      ElMessage.error(res.msg || '清空失败')
    }
  } catch (e) {
    ElMessage.error('清空失败：' + (e.response?.data?.msg || e.message))
  }
}

function formatCountdown(s) {
  const m = Math.floor(s / 60), sec = s % 60
  return `${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`
}
function fmtTime(t) {
  return t ? t.replace('T', ' ').slice(0, 19) : ''
}

onMounted(() => {
  loadNotifications()
  pollTimer = setInterval(loadNotifications, 5000)
  cdTimer = setInterval(() => { nextScanIn.value = Math.max(0, nextScanIn.value - 1) }, 1000)
})
onUnmounted(() => {
  if (pollTimer) clearInterval(pollTimer)
  if (cdTimer) clearInterval(cdTimer)
})
</script>

<style scoped>
.reminder-demo { margin-top: 8px; }
.hint { color: #909399; font-size: 13px; margin: 4px 0 12px; }
.card { height: 100%; }
.scan-line { margin: 6px 0; }
.unread-tag { margin-left: 8px; }
.notice-head { display: flex; align-items: center; justify-content: space-between; }
.empty { text-align: center; color: #c0c4cc; padding: 12px 0; font-size: 13px; }
</style>
