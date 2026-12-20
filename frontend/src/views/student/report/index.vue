<template>
  <div class="report-page">
    <!-- 返回上级 -->
    <BackLink page-title="学情统计与成长报告" to="/student?group=report" />

    <header class="page-header">
      <div>
        <h2>学情统计与成长报告</h2>
        <p class="hint">统计口径：有效时长=逐题作答用时之和；正确率=答对数÷已判题数（未做题显示“—”）。</p>
      </div>
      <div class="actions">
        <el-button @click="loadAll">刷新</el-button>
        <el-button type="primary" :loading="generating" @click="handleGenerate">生成本周周报</el-button>
      </div>
    </header>

    <!-- 课程切换 -->
    <div class="toolbar">
      <span class="toolbar-label">课程</span>
      <el-select v-model="selectedCourseId" clearable placeholder="全部课程" style="width: 280px" @change="loadStats">
        <el-option label="全部课程" :value="null" />
        <el-option v-for="c in courses" :key="c.courseId" :label="courseLabel(c)" :value="c.courseId" />
      </el-select>
    </div>

    <!-- 今日指标 -->
    <section class="cards">
      <div class="stat-card" v-for="item in todayCards" :key="item.label">
        <div class="label">{{ item.label }}</div>
        <div class="value">{{ item.value }}</div>
      </div>
    </section>

    <!-- 累计与连续天数 -->
    <section class="cards">
      <div class="stat-card" v-for="item in totalCards" :key="item.label">
        <div class="label">{{ item.label }}</div>
        <div class="value">{{ item.value }}</div>
      </div>
    </section>

    <div class="charts">
      <el-card shadow="never">
        <template #header>近 7 天学习趋势（分钟）</template>
        <EChart :option="trendOption" height="260px" />
      </el-card>
      <el-card shadow="never">
        <template #header>知识点掌握度雷达</template>
        <EChart v-if="mastery.length" :option="radarOption" height="260px" />
        <el-empty v-else description="暂无掌握度数据，先完成一次练习或作业" :image-size="72" />
      </el-card>
    </div>

    <!-- 薄弱知识点 -->
    <el-card shadow="never" class="weak-card">
      <template #header>
        <span>薄弱知识点</span>
        <span class="muted">（掌握度低于知识点阈值）</span>
      </template>
      <div v-if="weakKps.length" class="weak-tags">
        <el-tag v-for="kp in weakKps" :key="kp.kpId" type="danger" class="tag">
          {{ kp.kpName }} · {{ kp.masteryScore }}
        </el-tag>
      </div>
      <el-empty v-else description="暂无薄弱知识点" :image-size="64" />
    </el-card>

    <!-- 周报 -->
    <el-card shadow="never" v-loading="loading">
      <template #header>
        <span>成长周报</span>
        <span class="muted">（周期：周一～周日，重复生成不产生第二份）</span>
      </template>
      <el-table :data="reports" stripe>
        <el-table-column label="周期" width="220">
          <template #default="{ row }">{{ row.periodStart }} ~ {{ row.periodEnd }}</template>
        </el-table-column>
        <el-table-column prop="totalMinutes" label="学习时长（分钟）" width="150" />
        <el-table-column prop="createTime" label="生成时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
      <p v-if="!reports.length" class="empty">还没有周报，点击右上角「生成本周周报」～</p>
    </el-card>

    <!-- 周报详情 -->
    <el-dialog v-model="detailVisible" title="周报详情" width="720px">
      <template v-if="detail">
        <div class="detail-period">
          {{ detail.periodStart }} ~ {{ detail.periodEnd }} ｜ 学习 {{ detail.totalMinutes }} 分钟
        </div>
        <EChart v-if="detail.radarData" :option="detailRadarOption" height="280px" />
        <div v-if="detail.weakSubjects && detail.weakSubjects.length" class="weak-block">
          <div class="sub-title">薄弱学科</div>
          <div v-for="weak in detail.weakSubjects" :key="weak.courseId" class="weak-item">
            <el-tag type="danger" size="small">{{ weak.courseName }}</el-tag>
            <span>{{ (weak.kpNames || []).join('、') }}</span>
          </div>
        </div>
        <div class="diag-block">
          <div class="sub-title">学情诊断</div>
          <p>{{ detail.diagnosis }}</p>
        </div>
        <div class="diag-block">
          <div class="sub-title">提升建议</div>
          <p class="tips">{{ detail.suggestions }}</p>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import EChart from '@/views/admin/dashboard/components/EChart.vue'
import { getTodayStat, getDailyStat, getTotalStat, getMyCourses } from '@/api/v1/studyStat'
import { listMastery } from '@/api/v1/mastery'
import { listGrowthReports, getGrowthReport, generateGrowthReport, getReportTask } from '@/api/v1/growthReport'
import BackLink from '@/components/BackLink.vue'

const loading = ref(false)
const generating = ref(false)
const today = ref(null)
const total = ref(null)
const daily = ref([])
const mastery = ref([])
const reports = ref([])
const courses = ref([])
const selectedCourseId = ref(null)
const detailVisible = ref(false)
const detail = ref(null)
let pollTimer = null

const fmt = value => (value === null || value === undefined ? '—' : value)
const pct = value => (value === null || value === undefined ? '—' : `${value}%`)
const courseLabel = c => [c.courseName, c.className, c.academicTerm].filter(Boolean).join(' · ')

const todayCards = computed(() => [
  { label: '今日学习（分钟）', value: today.value ? fmt(today.value.effectiveMinutes) : '—' },
  { label: '今日答疑', value: today.value ? fmt(today.value.qaCount) : '—' },
  { label: '今日提交作业', value: today.value ? fmt(today.value.homeworkCount) : '—' },
  { label: '今日做题', value: today.value ? fmt(today.value.exerciseCount) : '—' },
  { label: '今日答对', value: today.value ? fmt(today.value.correctCount) : '—' },
  { label: '今日正确率', value: today.value ? pct(today.value.correctRate) : '—' },
  { label: '今日复习完成', value: today.value ? fmt(today.value.reviewFinished) : '—' },
  { label: '平均作答用时（秒）', value: today.value ? fmt(today.value.avgAnswerSeconds) : '—' }
])

const totalCards = computed(() => [
  { label: '累计学习（分钟）', value: total.value ? fmt(total.value.totalMinutes) : '—' },
  { label: '累计做题', value: total.value ? fmt(total.value.totalExercise) : '—' },
  { label: '累计答对', value: total.value ? fmt(total.value.totalCorrect) : '—' },
  { label: '累计正确率', value: total.value ? pct(total.value.correctRate) : '—' },
  { label: '连续学习（天）', value: total.value ? fmt(total.value.currentStreakDays) : '—' }
])

const trendOption = computed(() => ({
  tooltip: { trigger: 'axis' },
  grid: { left: 40, right: 16, top: 24, bottom: 28 },
  xAxis: { type: 'category', data: daily.value.map(d => d.statDate) },
  yAxis: { type: 'value', name: '分钟' },
  series: [{
    type: 'line',
    smooth: true,
    areaStyle: { opacity: 0.15 },
    data: daily.value.map(d => d.effectiveMinutes)
  }]
}))

const radarOption = computed(() => {
  const top = mastery.value.slice(0, 8)
  return {
    tooltip: {},
    radar: {
      indicator: top.map(m => ({ name: m.kpName, max: 100 })),
      radius: '62%'
    },
    series: [{
      type: 'radar',
      data: [{ value: top.map(m => m.masteryScore), name: '掌握度' }]
    }]
  }
})

const weakKps = computed(() => mastery.value.filter(m => m.weakFlag === 1))

const detailRadarOption = computed(() => {
  if (!detail.value?.radarData) return {}
  const keys = Object.keys(detail.value.radarData)
  return {
    tooltip: {},
    radar: { indicator: keys.map(k => ({ name: k, max: 100 })), radius: '62%' },
    series: [{
      type: 'radar',
      data: [{ value: keys.map(k => detail.value.radarData[k]), name: '五维得分' }]
    }]
  }
})

const fmtTime = time => (time ? time.replace('T', ' ').slice(0, 19) : '—')

async function loadCourses() {
  try {
    const res = await getMyCourses()
    courses.value = res.data || []
  } catch (e) {
    // 拦截器已统一提示
  }
}

async function loadStats() {
  loading.value = true
  try {
    const courseId = selectedCourseId.value || null
    const params = courseId ? { course_id: courseId } : {}
    const [t, s, d, m] = await Promise.all([
      getTodayStat(params),
      getTotalStat(params),
      getDailyStat(params),
      listMastery(params)
    ])
    today.value = t.data
    total.value = s.data
    daily.value = d.data || []
    mastery.value = m.data || []
  } catch (e) {
    // 拦截器已统一提示
  } finally {
    loading.value = false
  }
}

async function loadReports() {
  try {
    const res = await listGrowthReports()
    reports.value = res.data || []
  } catch (e) {
    // 拦截器已统一提示
  }
}

async function loadAll() {
  await Promise.all([loadCourses(), loadStats(), loadReports()])
}

async function handleGenerate() {
  generating.value = true
  try {
    const res = await generateGrowthReport({ report_type: 1 })
    const { reportId, taskId } = res.data || {}
    if (reportId) {
      ElMessage.success('本周报告已存在，已为你打开')
      await loadAll()
      openDetail(reportId)
    } else {
      ElMessage.info('报告生成中，稍后自动刷新')
      pollTask(taskId)
    }
  } catch (e) {
    // 拦截器已统一提示
  } finally {
    generating.value = false
  }
}

function pollTask(taskNo) {
  clearInterval(pollTimer)
  let times = 0
  pollTimer = setInterval(async () => {
    try {
      const res = await getReportTask(taskNo)
      const task = res.data || {}
      if (task.status === 2) {
        clearInterval(pollTimer)
        ElMessage.success('周报生成完成')
        await loadAll()
        if (task.reportId) openDetail(task.reportId)
      } else if (task.status === 3) {
        clearInterval(pollTimer)
        ElMessage.error(task.msg || '周报生成失败')
      }
    } catch (e) {
      clearInterval(pollTimer)
    }
    if (++times > 60) {
      clearInterval(pollTimer)
      ElMessage.warning('生成超时，请稍后刷新查看')
    }
  }, 2000)
}

async function openDetail(id) {
  try {
    const res = await getGrowthReport(id)
    detail.value = res.data
    detailVisible.value = true
  } catch (e) {
    // 拦截器已统一提示
  }
}

onMounted(loadAll)
onUnmounted(() => clearInterval(pollTimer))
</script>

<style scoped>
.report-page { padding: 16px; }
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.page-header h2 { margin: 0 0 4px; }
.hint { color: var(--color-muted); font-size: var(--text-xs); margin: 0; }
.toolbar { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; }
.toolbar-label { color: var(--color-text-secondary); font-size: var(--text-sm); }
.cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 12px; }
.stat-card { background: var(--color-surface); border-radius: 8px; padding: 14px 16px; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
.stat-card .label { color: var(--color-muted); font-size: var(--text-xs); }
.stat-card .value { font-size: var(--text-lg); font-weight: 600; margin-top: 6px; }
.charts { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-bottom: 12px; }
.weak-card { margin-bottom: 12px; }
.weak-tags .tag { margin: 0 8px 8px 0; }
.muted { color: var(--color-disabled); font-size: var(--text-xs); margin-left: 8px; }
.empty { color: var(--color-muted); text-align: center; padding: 24px 0; margin: 0; }
.detail-period { font-weight: 600; margin-bottom: 8px; }
.sub-title { font-weight: 600; margin: 12px 0 6px; }
.weak-block .weak-item { margin-bottom: 4px; display: flex; align-items: center; gap: 8px; }
.diag-block p { margin: 0; color: var(--color-text-secondary); line-height: 1.7; }
.diag-block .tips { white-space: pre-line; }
</style>
