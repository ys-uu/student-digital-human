<template>
  <div class="plan-page">
    <!-- 返回上级 -->
    <BackLink :page-title="pageTitle" to="/student?group=guide" />

    <header class="page-header">
      <div>
        <h2>{{ pageTitle }}</h2>
        <p class="hint">{{ pageHint }}</p>
      </div>
      <div class="header-actions">
        <el-button type="primary" @click="goCreate">{{ createText }}</el-button>
      </div>
    </header>

    <el-card shadow="never" class="filter-card">
      <el-form :inline="true" :model="filters">
        <el-form-item label="计划类型">
          <el-select v-model="filters.planType" placeholder="全部" clearable style="width: 140px" @change="reload">
            <el-option :value="1" label="预习" />
            <el-option :value="2" label="复习" />
            <el-option :value="3" label="备考" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="filters.status" placeholder="全部" clearable style="width: 140px" @change="reload">
            <el-option :value="0" label="未开始" />
            <el-option :value="1" label="进行中" />
            <el-option :value="2" label="已完成" />
            <el-option :value="3" label="已过期" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="reload">刷新</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading" @row-click="goDetail" style="cursor: pointer">
        <el-table-column prop="title" label="计划标题" min-width="180">
          <template #default="{ row }">
            <el-link type="primary" :underline="false">{{ row.title }}</el-link>
          </template>
        </el-table-column>
        <el-table-column prop="courseName" label="课程" min-width="160">
          <template #default="{ row }">
            <el-link v-if="row.courseId" type="primary" :underline="false" @click.stop="goCourse(row.courseId)">
              {{ row.courseName || '未命名课程' }}
            </el-link>
            <span v-else class="muted">未关联课程</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="80">
          <template #default="{ row }">{{ planTypeLabel(row.planType) }}</template>
        </el-table-column>
        <el-table-column label="进度" width="200">
          <template #default="{ row }">
            <el-progress
              :percentage="row.progress ?? 0"
              :status="row.status === 2 ? 'success' : ''"
            />
          </template>
        </el-table-column>
        <el-table-column label="任务" width="120">
          <template #default="{ row }">{{ row.finishedCount ?? 0 }} / {{ row.itemCount ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="今日待办" width="110" align="center">
          <template #default="{ row }">
            <el-link v-if="todayPending(row.planId)" type="warning" :underline="false" @click.stop="goToday">
              {{ todayPending(row.planId) }} 项
            </el-link>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" min-width="160" />
        <template #empty>
          <div class="empty-block">{{ emptyText }}</div>
        </template>
      </el-table>
      <el-pagination
        class="pager"
        background
        layout="total, prev, pager, next, sizes"
        :total="total"
        :current-page="page"
        :page-size="size"
        :page-sizes="[10, 20, 50]"
        @current-change="onPageChange"
        @size-change="onSizeChange"
      />
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listMyPlans } from '@/api/v1/studyPlan'
import { getTodayTasks } from '@/api/v1/planTask'
import BackLink from '@/components/BackLink.vue'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)

/** 页面类型由 URL 的 ?type= 决定：1 预习清单 / 2 复习计划 / 空 全部计划 */
function queryPlanType() {
  const t = Number(route.query.type)
  return [1, 2, 3].includes(t) ? t : null
}

const filters = reactive({ planType: queryPlanType(), status: null })
const todayPendingMap = ref({})

const pageTitle = computed(() => {
  if (filters.planType === 1) return '预习清单'
  if (filters.planType === 2) return '复习计划'
  if (filters.planType === 3) return '备考计划'
  return '我的学习计划'
})

const pageHint = computed(() => {
  if (filters.planType === 1) return '课前按章节挑知识点生成预习任务，系统自动排好后续复习节点。'
  if (filters.planType === 2) return '按艾宾浩斯记忆曲线安排的复习任务，完成情况实时回写进度。'
  return '查看自建与教师发布的学习计划及完成进度。'
})

const createText = computed(() => (filters.planType === 1 ? '新建预习清单' : '新建计划'))

const emptyText = computed(() =>
  filters.planType === 1
    ? '还没有预习清单，点右上角「新建预习清单」，选课程与知识点即可生成'
    : '暂无符合条件的计划'
)

function todayPending(planId) {
  return todayPendingMap.value[planId] || 0
}

function planTypeLabel(t) {
  return { 1: '预习', 2: '复习', 3: '备考' }[t] || '—'
}
function statusLabel(s) {
  return { 0: '未开始', 1: '进行中', 2: '已完成', 3: '已过期' }[s] || '—'
}
function statusTagType(s) {
  return { 0: 'info', 1: 'warning', 2: 'success', 3: 'danger' }[s] || 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await listMyPlans({
      courseId: null,
      planType: filters.planType,
      status: filters.status,
      page: page.value,
      size: size.value
    })
    if (res.code === 200) {
      list.value = res.data?.list || []
      total.value = res.data?.total || 0
    } else {
      ElMessage.error(res.msg || '加载计划列表失败')
    }
  } catch (e) {
    ElMessage.error('加载计划列表失败：' + (e.response?.data?.msg || e.message))
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}
function onPageChange(p) {
  page.value = p
  load()
}
function onSizeChange(s) {
  size.value = s
  page.value = 1
  load()
}
function goDetail(row) {
  router.push({ path: `/student/plans/${row.planId}`, query: route.query })
}
function goCourse(courseId) {
  router.push({ path: `/student/course/${courseId}`, query: { group: route.query.group } })
}
function goToday() {
  router.push('/student/tasks/today')
}
function goCreate() {
  router.push({
    path: '/student/plans/create',
    query: filters.planType ? { planType: filters.planType } : {}
  })
}

async function loadTodayPending() {
  try {
    const res = await getTodayTasks()
    if (res.code === 200) {
      const map = {}
      for (const t of res.data || []) {
        if (t && t.planId && t.status === 0) {
          map[t.planId] = (map[t.planId] || 0) + 1
        }
      }
      todayPendingMap.value = map
    }
  } catch (e) {
    // 今日任务加载失败不影响计划列表展示
  }
}

onMounted(() => {
  load()
  loadTodayPending()
})

// 从预习/复习入口切换 ?type= 时，同步筛选条件并重新加载
watch(
  () => route.query.type,
  () => {
    filters.planType = queryPlanType()
    reload()
  }
)
</script>

<style scoped>
.plan-page {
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
.filter-card {
  margin-bottom: 16px;
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
  display: flex;
}
.muted {
  color: var(--color-muted);
}
.empty-block {
  padding: var(--space-5) var(--space-3);
  color: var(--color-muted);
  font-size: var(--text-sm);
  text-align: center;
}
</style>
