<template>
  <div class="teacher-page">
    <header class="topbar">
      <div class="brand">
        <span class="dot"></span>
        <h1>教师工作台</h1>
      </div>
      <div class="actions">
        <span v-if="teacherName" class="who">{{ teacherName }}</span>
        <RouterLink v-if="userStore.roleName === 'teacher'" class="btn" :to="{ name: 'teacher-custom-courses' }">我教的课</RouterLink>
        <RouterLink v-if="userStore.roleName === 'teacher'" class="btn" to="/teacher/join-requests">
          入班审批{{ pendingJoinCount ? `（${pendingJoinCount}）` : '' }}
        </RouterLink>
        <RouterLink v-if="userStore.roleName === 'teacher' && userStore.hasPermission('homework:list')" class="btn" to="/teacher/homework">作业管理</RouterLink>
        <button class="btn" @click="router.push('/admin')">返回后台</button>
      </div>
    </header>

    <main class="content">
      <section class="card">
        <h2>一键布置随堂练习</h2>
        <p class="desc">
          点击后系统会为你的课程创建一份随堂练习。教务数据大屏将在 3 秒内刷新
          「今日布置作业」指标，并在实时动态中显示这条记录。
        </p>
        <button class="publish" :disabled="submitting" @click="publish">
          {{ submitting ? '布置中...' : '布置随堂练习' }}
        </button>
        <p v-if="lastResult" class="result">
          已布置：{{ lastResult.courseName }} · {{ lastResult.title }}
        </p>
      </section>

      <section class="card">
        <h2>本次操作记录</h2>
        <ul class="records">
          <li v-for="(item, index) in records" :key="index">
            <span class="time">{{ item.time }}</span>
            <span class="text">{{ item.text }}</span>
          </li>
          <li v-if="!records.length" class="empty">暂无操作记录</li>
        </ul>
      </section>
    </main>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { publishQuickHomework } from '@/api/v1/teacher'
import { pendingJoinCount } from '@/composables/useEnrollmentNotifications'

const router = useRouter()
const userStore = useUserStore()

const teacherName = computed(
  () => userStore.userInfo?.realName || userStore.userInfo?.userNo || ''
)

const submitting = ref(false)
const lastResult = ref(null)
const records = ref([])

async function publish() {
  submitting.value = true
  try {
    const res = await publishQuickHomework()
    if (res.code === 200 && res.data) {
      lastResult.value = res.data
      records.value.unshift({
        time: new Date().toLocaleTimeString('zh-CN', { hour12: false }),
        text: `布置《${res.data.title}》 · ${res.data.courseName}`
      })
      records.value = records.value.slice(0, 6)
      ElMessage.success('已布置，教务大屏将在 3 秒内更新')
    } else {
      ElMessage.error(res.msg || '布置失败')
    }
  } catch (e) {
    ElMessage.error('布置失败，请检查后端服务')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.teacher-page {
  min-height: 100vh;
  background: var(--color-surface-2);
  color: var(--color-text-strong);
  font-family: 'PingFang SC', 'Microsoft YaHei', system-ui, sans-serif;
}

.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px var(--space-5);
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-border);
}

.brand {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--color-primary);
}

.brand h1 {
  margin: 0;
  font-size: var(--text-lg);
  font-weight: 600;
}

.actions {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.who {
  font-size: 14px;
  color: var(--color-text-secondary);
}

.btn {
  height: 32px;
  padding: 0 var(--space-3);
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 6px;
  cursor: pointer;
}

.btn:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.content {
  max-width: 760px;
  margin: 0 auto;
  padding: var(--space-5) var(--space-4) 48px;
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.card {
  padding: 24px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.card h2 {
  margin: 0 0 var(--space-2);
  font-size: 16px;
  font-weight: 600;
}

.desc {
  margin: 0 0 var(--space-4);
  font-size: var(--text-sm);
  line-height: 22px;
  color: var(--color-muted);
}

.publish {
  width: 100%;
  height: 46px;
  font-size: var(--text-md);
  font-weight: 500;
  color: var(--color-surface);
  background: var(--color-primary);
  border: none;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s;
}

.publish:hover:not(:disabled) {
  background: #337ecc;
}

.publish:disabled {
  background: #a0cfff;
  cursor: not-allowed;
}

.result {
  margin: 16px 0 0;
  font-size: var(--text-sm);
  color: var(--color-success);
}

.records {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.records li {
  display: flex;
  gap: var(--space-3);
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
}

.records .time {
  flex: none;
  color: var(--color-muted);
  font-variant-numeric: tabular-nums;
}

.records .text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.empty {
  color: var(--color-disabled);
}
</style>
