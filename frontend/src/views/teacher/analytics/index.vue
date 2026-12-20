<template>
  <div class="teacher-analytics">
    <!-- 返回上级 -->
    <BackLink page-title="班级学情" to="/teacher?group=class" />

    <header class="page-header">
      <div>
        <h2>班级学情</h2>
        <p class="hint">可见范围：自己任课的班级与担任班主任的班级，数据来自学生端学情统计。</p>
      </div>
      <el-button :loading="loading" @click="loadDashboard">刷新</el-button>
    </header>

    <el-alert v-if="dashboardError" type="error" show-icon :closable="false"
      title="班级学情加载失败，请点击右上角「刷新」重试。" />
    <el-tabs v-model="activeTab">
      <!-- 工作台 -->
      <el-tab-pane label="工作台" name="dashboard">
        <div v-if="dashboard" v-loading="loading">
          <section class="cards">
            <div class="stat-card" v-for="item in dashCards" :key="item.label">
              <div class="label">{{ item.label }}</div>
              <div class="value">{{ item.value }}</div>
            </div>
          </section>

          <div class="two-col">
            <el-card shadow="never">
              <template #header>我的班级</template>
              <el-table :data="dashboard.classes" stripe size="small">
                <el-table-column prop="className" label="班级" />
                <el-table-column prop="grade" label="年级" width="90" />
                <el-table-column prop="studentCount" label="人数" width="80" />
                <el-table-column label="操作" width="110">
                  <template #default="{ row }">
                    <el-button link type="primary" size="small" @click="openClass(row)">班级分析</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </el-card>

            <el-card shadow="never">
              <template #header>预警学生</template>
              <el-table :data="dashboard.riskStudents" stripe size="small" max-height="300">
                <el-table-column prop="realName" label="姓名" width="90" />
                <el-table-column prop="userNo" label="学号" width="120" />
                <el-table-column prop="className" label="班级" width="110" />
                <el-table-column prop="signal" label="预警原因" show-overflow-tooltip />
                <el-table-column label="操作" width="90">
                  <template #default="{ row }">
                    <el-button link type="primary" size="small" @click="openStudent(row)">画像</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </el-card>
          </div>

          <el-card shadow="never" class="mt">
            <template #header>班级薄弱知识点（Top 10）</template>
            <div v-if="dashboard.weakKps.length" class="weak-tags">
              <el-tag v-for="kp in dashboard.weakKps" :key="kp.kpId" type="danger" class="tag">
                {{ kp.kpName }} ×{{ kp.weakStudents }}
              </el-tag>
            </div>
            <el-empty v-else description="暂无薄弱知识点" :image-size="64" />
          </el-card>
        </div>
      </el-tab-pane>

      <!-- 班级分析 -->
      <el-tab-pane label="班级分析" name="class">
        <div v-if="dashboard">
          <el-select v-model="currentClassId" placeholder="选择班级" style="width: 260px" @change="loadClass">
            <el-option v-for="c in dashboard.classes" :key="c.classId" :label="c.className" :value="c.classId" />
          </el-select>

          <template v-if="analysis">
            <section class="cards mt">
              <div class="stat-card" v-for="item in classCards" :key="item.label">
                <div class="label">{{ item.label }}</div>
                <div class="value">{{ item.value }}</div>
              </div>
            </section>

            <el-card shadow="never" class="mt">
              <template #header>掌握度分布（按学生加权后分档）</template>
              <EChart :option="bucketOption" height="260px" />
            </el-card>
          </template>
          <el-empty v-else class="mt" description="请选择班级查看学情" :image-size="80" />
        </div>
      </el-tab-pane>

      <!-- 学生画像 -->
      <el-tab-pane label="学生画像" name="student">
        <div class="student-search">
          <el-input v-model="studentId" placeholder="输入学生 ID（如 8）" style="width: 220px" clearable />
          <el-button type="primary" @click="loadStudent">查询</el-button>
        </div>

        <template v-if="profile">
          <section class="cards mt">
            <div class="stat-card" v-for="item in profileCards" :key="item.label">
              <div class="label">{{ item.label }}</div>
              <div class="value">{{ item.value }}</div>
            </div>
          </section>
          <el-card shadow="never" class="mt" v-if="profile.riskSignals.length">
            <template #header>风险信号</template>
            <el-tag v-for="s in profile.riskSignals" :key="s" type="danger" class="tag">{{ s }}</el-tag>
          </el-card>
        </template>
        <el-empty v-else class="mt" description="输入学生 ID 查询个人学情" :image-size="80" />
      </el-tab-pane>
    </el-tabs>

    <!-- 学生画像弹窗（从预警列表进入） -->
    <el-dialog v-model="profileVisible" :title="profileTitle" width="640px">
      <template v-if="profile">
        <section class="cards">
          <div class="stat-card" v-for="item in profileCards" :key="item.label">
            <div class="label">{{ item.label }}</div>
            <div class="value">{{ item.value }}</div>
          </div>
        </section>
        <div v-if="profile.riskSignals.length" class="mt">
          <el-tag v-for="s in profile.riskSignals" :key="s" type="danger" class="tag">{{ s }}</el-tag>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import EChart from '@/views/admin/dashboard/components/EChart.vue'
import { getTeacherDashboard, getClassAnalysis, getStudentProfile } from '@/api/v1/teacherAnalytics'
import BackLink from '@/components/BackLink.vue'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
// Tab 与 URL ?tab= 同步（规范 §7）：刷新 / 分享不丢位置，浏览器前进后退可用
const TAB_KEYS = ['dashboard', 'class', 'student']
const activeTab = ref(
  TAB_KEYS.includes(String(route.query.tab || '')) ? String(route.query.tab) : 'dashboard'
)

// 切换 Tab 时写回 URL，用 replace 避免污染历史栈
watch(activeTab, (v) => {
  if (route.query.tab === v) return
  router.replace({ query: { ...route.query, tab: v } })
})

// 浏览器前进/后退或外部导航时，把 URL 上的 tab 同步回来
watch(
  () => route.query.tab,
  (v) => {
    const key = TAB_KEYS.includes(String(v || '')) ? String(v) : 'dashboard'
    if (activeTab.value !== key) activeTab.value = key
  }
)
const dashboard = ref(null)
const dashboardError = ref(false)
const currentClassId = ref(null)
const analysis = ref(null)
const studentId = ref('')
const profile = ref(null)
const profileVisible = ref(false)
const profileTitle = ref('学生画像')

const fmt = value => (value === null || value === undefined ? '—' : value)

const dashCards = computed(() => [
  { label: '班级数', value: fmt(dashboard.value?.classCount) },
  { label: '学生数', value: fmt(dashboard.value?.studentCount) },
  { label: '待批改提交', value: fmt(dashboard.value?.pendingGradeCount) },
  { label: '预警学生', value: fmt(dashboard.value?.riskStudents?.length) }
])

const classCards = computed(() => [
  { label: '班级人数', value: fmt(analysis.value?.studentCount) },
  { label: '近7天人均时长（分钟）', value: fmt(analysis.value?.avgMinutes) },
  { label: '作业完成率', value: analysis.value?.homeworkCompletionRate == null ? '—' : `${analysis.value.homeworkCompletionRate}%` },
  { label: '平均掌握度', value: fmt(analysis.value?.avgMastery) }
])

const profileCards = computed(() => [
  { label: '姓名 / 学号', value: profile.value ? `${profile.value.realName} / ${profile.value.userNo || profile.value.studentNo || '—'}` : '—' },
  { label: '班级', value: profile.value ? (profile.value.className || []).join('、') || '—' : '—' },
  { label: '今日学习（分钟）', value: fmt(profile.value?.todayMinutes) },
  { label: '本周学习（分钟）', value: fmt(profile.value?.weekMinutes) },
  { label: '本周正确率', value: profile.value?.weekCorrectRate == null ? '—' : `${profile.value.weekCorrectRate}%` },
  { label: '平均掌握度', value: fmt(profile.value?.avgMastery) },
  { label: '薄弱知识点', value: fmt(profile.value?.weakKpCount) },
  { label: '错题数', value: fmt(profile.value?.wrongBookCount) }
])

const bucketOption = computed(() => {
  const buckets = analysis.value?.masteryDistribution || []
  return {
    tooltip: {},
    grid: { left: 40, right: 16, top: 24, bottom: 28 },
    xAxis: { type: 'category', data: buckets.map(b => b.label) },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{ type: 'bar', data: buckets.map(b => b.count), barMaxWidth: 56 }]
  }
})

async function loadDashboard() {
  loading.value = true
  dashboardError.value = false
  try {
    const res = await getTeacherDashboard()
    if (!res.data || res.code !== 200) throw new Error('班级学情加载失败')
    dashboard.value = res.data
  } catch {
    dashboardError.value = true
  } finally {
    loading.value = false
  }
}

async function openClass(row) {
  activeTab.value = 'class'
  currentClassId.value = row.classId
  await loadClass()
}

async function loadClass() {
  if (!currentClassId.value) return
  try {
    const res = await getClassAnalysis(currentClassId.value)
    analysis.value = res.data
  } catch (e) {
    // 拦截器已统一提示
  }
}

async function loadStudent() {
  const id = Number(studentId.value)
  if (!id) return
  try {
    const res = await getStudentProfile(id)
    profile.value = res.data
  } catch (e) {
    // 拦截器已统一提示
  }
}

async function openStudent(row) {
  try {
    const res = await getStudentProfile(row.userId)
    profile.value = res.data
    profileTitle.value = `${row.realName} 的学情画像`
    profileVisible.value = true
  } catch (e) {
    // 拦截器已统一提示
  }
}

onMounted(loadDashboard)
</script>

<style scoped>
.teacher-analytics { padding: 16px; }
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.page-header h2 { margin: 0 0 4px; }
.hint { color: var(--color-muted); font-size: var(--text-xs); margin: 0; }
.cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 12px; }
.stat-card { background: var(--color-surface); border-radius: 8px; padding: 14px 16px; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
.stat-card .label { color: var(--color-muted); font-size: var(--text-xs); }
.stat-card .value { font-size: 20px; font-weight: 600; margin-top: 6px; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.mt { margin-top: 12px; }
.weak-tags .tag { margin: 0 8px 8px 0; }
.student-search { display: flex; gap: 8px; }
</style>
