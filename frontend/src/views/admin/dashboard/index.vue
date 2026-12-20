<template>
  <div ref="screenRef" class="screen" :class="{ embedded }">
    <header class="screen-header">
      <div v-if="!embedded" class="brand">
        <span class="brand-dot"></span>
        <h1>AI 助教教务数据大屏</h1>
      </div>
      <div class="toolbar">
        <select v-model.number="days" class="ctl" @change="loadSnapshot">
          <option :value="7">近 7 天</option>
          <option :value="30">近 30 天</option>
          <option :value="90">近 90 天</option>
        </select>
        <select v-model="courseId" class="ctl" @change="loadSnapshot">
          <option value="">全部课程</option>
          <option v-for="course in courseOptions" :key="course.id" :value="course.id">
            {{ course.name }}
          </option>
        </select>
        <span class="live-status" :class="status">
          <span class="live-dot"></span>{{ statusText }}
        </span>
        <span class="updated">{{ generatedAt }}</span>
        <button class="ctl btn" @click="loadSnapshot">刷新</button>
        <button class="ctl btn" @click="toggleFullscreen">全屏</button>
        <button v-if="!embedded" class="ctl btn" @click="router.push(backToConsole({ role: 'admin', route }))">返回</button>
      </div>
    </header>

    <div v-loading="loading" class="grid">
      <div class="metric-row">
        <MetricCard
          v-for="item in metrics"
          :key="item.label"
          :label="item.label"
          :value="item.value"
          :unit="item.unit"
          :decimals="item.decimals || 0"
          :hint="item.hint || ''"
        />
      </div>

      <section class="panel cell-trend">
        <div class="panel-head">
          <span>学生活跃趋势</span>
          <em>近 {{ days }} 天</em>
        </div>
        <div class="panel-body">
          <EChart :option="trendOption" />
        </div>
      </section>

      <section class="panel cell-rank">
        <div class="panel-head">
          <span>课程学习排行</span>
          <em>在学人数</em>
        </div>
        <div class="panel-body">
          <EChart :option="rankOption" />
        </div>
      </section>

      <section class="panel cell-live">
        <div class="panel-head">
          <span>运营动态</span>
          <em>注册 / 开课 / 班级 / 入班</em>
        </div>
        <div class="panel-body scroll">
          <LiveFeed :events="overview.liveEvents" />
        </div>
      </section>

      <section class="panel cell-class">
        <div class="panel-head">
          <span>班级学习对比</span>
          <em>近 {{ days }} 天</em>
        </div>
        <div class="panel-body scroll">
          <table class="data-table">
            <thead>
              <tr>
                <th>班级</th>
                <th>学生数</th>
                <th>人均时长</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in overview.classCompare" :key="row.name">
                <td>{{ row.name }}</td>
                <td>{{ row.students }}</td>
                <td>{{ row.avgMinutes }} 分钟</td>
              </tr>
              <tr v-if="!overview.classCompare.length">
                <td colspan="3" class="empty">暂无数据</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="panel cell-warn">
        <div class="panel-head">
          <span>学情预警</span>
          <em>待批改作业 {{ overview.summary.pendingHomework || 0 }} 份</em>
        </div>
        <div class="panel-body scroll">
          <ul class="warn-list">
            <li v-for="(row, index) in overview.warnings" :key="index">
              <span class="warn-name">{{ row.studentName }}</span>
              <span class="warn-class">{{ row.className }}</span>
              <span class="warn-reason">{{ row.reason }}</span>
            </li>
            <li v-if="!overview.warnings.length" class="empty">暂无预警</li>
          </ul>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getDashboardOverview } from '@/api/v1/dashboard'
import { useDashboardSocket } from '@/composables/useDashboardSocket'
import { backToConsole } from '@/utils/consoleNav'
import EChart from './components/EChart.vue'
import MetricCard from './components/MetricCard.vue'
import LiveFeed from './components/LiveFeed.vue'

const router = useRouter()
// 「返回」要把来源分组带回工作台，否则会落到默认分组（数据统计之外的组）
const route = useRoute()
defineProps({ embedded: Boolean })

const screenRef = ref(null)
const loading = ref(false)
const days = ref(7)
const courseId = ref('')
const generatedAt = ref('--')

const courseOptions = [
  { id: 1, name: '数据结构' },
  { id: 2, name: '大学英语' },
  { id: 3, name: '高等数学' }
]

function emptyOverview() {
  return {
    summary: {},
    activeTrend: [],
    courseRanking: [],
    classCompare: [],
    warnings: [],
    aiUsage: { sceneDistribution: [] },
    liveEvents: []
  }
}

const overview = ref(emptyOverview())

const AXIS = '#334155'
const LABEL = 'var(--color-muted)'
const SPLIT = 'rgba(148, 163, 184, 0.12)'
const TOOLTIP = {
  backgroundColor: 'rgba(15, 23, 42, 0.94)',
  borderColor: 'rgba(56, 189, 248, 0.3)',
  textStyle: { color: 'var(--color-border)', fontSize: 12 }
}

const metrics = computed(() => {
  const s = overview.value.summary || {}
  return [
    {
      label: '注册学生',
      value: Number(s.registeredStudents || 0),
      unit: '人',
      hint: `本月新增 ${Number(s.studentNewThisMonth || 0)}`
    },
    {
      label: '注册教师',
      value: Number(s.registeredTeachers || 0),
      unit: '人',
      hint: `本月新增 ${Number(s.teacherNewThisMonth || 0)}`
    },
    { label: '课程数', value: Number(s.courseCount || 0), unit: '门' },
    { label: '班级数', value: Number(s.classCount || 0), unit: '个' },
    {
      label: '今日活跃学生',
      value: Number(s.activeStudents || 0),
      unit: '人',
      hint: `注册学生 ${Number(s.registeredStudents || 0)}`
    },
    {
      label: '预警学生数',
      value: Number(s.pendingWarnings || 0),
      unit: '人',
      hint: '需跟进学情'
    }
  ]
})

const trendOption = computed(() => {
  const list = overview.value.activeTrend || []
  return {
    backgroundColor: 'transparent',
    grid: { left: 52, right: 24, top: 44, bottom: 32 },
    tooltip: { trigger: 'axis', ...TOOLTIP },
    legend: {
      top: 4,
      right: 8,
      itemWidth: 12,
      itemHeight: 8,
      textStyle: { color: LABEL, fontSize: 12 }
    },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: list.map((i) => i.date),
      axisLine: { lineStyle: { color: AXIS } },
      axisTick: { show: false },
      axisLabel: { color: LABEL, fontSize: 11 }
    },
    yAxis: [
      {
        type: 'value',
        name: '人',
        minInterval: 1,
        nameTextStyle: { color: LABEL, fontSize: 11 },
        splitLine: { lineStyle: { color: SPLIT } },
        axisLabel: { color: LABEL, fontSize: 11 }
      }
    ],
    series: [
      {
        name: '活跃学生数',
        type: 'line',
        smooth: true,
        symbol: 'none',
        data: list.map((i) => i.activeStudents),
        lineStyle: { width: 2, color: 'var(--color-info)' },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: 'rgba(56, 189, 248, 0.35)' },
              { offset: 1, color: 'rgba(56, 189, 248, 0)' }
            ]
          }
        }
      },
      {
        name: '新增注册学生',
        type: 'line',
        smooth: true,
        symbol: 'none',
        data: list.map((i) => i.newStudents),
        lineStyle: { width: 2, color: '#34D399' }
      }
    ]
  }
})

const rankOption = computed(() => {
  const list = [...(overview.value.courseRanking || [])].reverse()
  return {
    backgroundColor: 'transparent',
    grid: { left: 92, right: 56, top: 8, bottom: 8 },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, ...TOOLTIP },
    xAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: SPLIT } },
      axisLabel: { color: LABEL, fontSize: 11 }
    },
    yAxis: {
      type: 'category',
      data: list.map((i) => i.name),
      axisLine: { lineStyle: { color: AXIS } },
      axisTick: { show: false },
      axisLabel: { color: LABEL, fontSize: 12 }
    },
    series: [
      {
        type: 'bar',
        barWidth: 12,
        data: list.map((i) => i.value),
        itemStyle: { color: 'var(--color-info)', borderRadius: [0, 6, 6, 0] },
        label: { show: true, position: 'right', color: LABEL, fontSize: 11, formatter: '{c} 人' }
      }
    ]
  }
})

async function loadSnapshot() {
  if (fatal) return
  loading.value = true
  try {
    const params = { days: days.value }
    if (courseId.value) params.courseId = courseId.value
    const res = await getDashboardOverview(params)
    if (res.code === 200 && res.data) {
      overview.value = { ...emptyOverview(), ...res.data }
      generatedAt.value = res.data.generatedAt || '--'
      errorNotified = false
    } else {
      ElMessage.error(res.msg || '数据加载失败')
    }
  } catch (e) {
    const status = e?.response?.status
    if (status === 401 || status === 403) {
      // 同一浏览器其他标签页登录了教师/学生账号，会把 localStorage 中的 token 覆盖成非教务身份
      fatal = true
      stopPolling()
      closeSocket()
      status.value = 'unauthorized'
      ElMessage.error('当前登录身份不是教务账号，数据大屏仅教务可访问')
      return
    }
    if (!errorNotified) {
      errorNotified = true
      ElMessage.error('数据加载失败，请检查后端服务')
    }
  } finally {
    loading.value = false
  }
}

let pollTimer = null
// 身份无权限（401/403）后停止所有重试，避免弹窗持续叠加
let fatal = false
// 网络类错误只提示一次，避免轮询与重连反复弹窗
let errorNotified = false

function startPolling() {
  if (pollTimer || fatal) return
  pollTimer = setInterval(loadSnapshot, 15000)
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

const { status, close: closeSocket } = useDashboardSocket({
  onMessage: (data) => {
    // 实时推送的指标为全校今日口径，选中课程时保留快照结果避免口径被覆盖
    if (data.summary && !courseId.value) overview.value.summary = data.summary
    if (data.liveEvents) overview.value.liveEvents = data.liveEvents
    if (data.generatedAt) generatedAt.value = data.generatedAt
  },
  onFallback: startPolling
})

const statusText = computed(
  () =>
    ({
      live: '实时推送',
      fallback: '轮询模式',
      connecting: '连接中',
      unauthorized: '无权限'
    })[status.value] || ''
)

watch(status, (value) => {
  if (value === 'live') stopPolling()
})

function toggleFullscreen() {
  if (!document.fullscreenElement) {
    screenRef.value?.requestFullscreen?.()
  } else {
    document.exitFullscreen?.()
  }
}

loadSnapshot()

onUnmounted(stopPolling)
</script>

<style scoped>
.screen {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: radial-gradient(circle at 20% 0%, #16233a 0%, #0b1220 55%, #080e19 100%);
  color: var(--color-border);
  font-family: 'PingFang SC', 'Microsoft YaHei', system-ui, sans-serif;
  overflow: hidden;
}

.screen.embedded {
  container-type: inline-size;
  overflow: auto;
}

.screen.embedded:not(:fullscreen) {
  flex: 1 0 700px;
  height: auto;
  border-radius: 14px;
}

.screen-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: var(--space-3) var(--space-4);
  border-bottom: 1px solid rgba(56, 189, 248, 0.16);
  background: rgba(11, 18, 32, 0.72);
  flex: none;
}

.brand {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.brand-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--color-info);
  box-shadow: 0 0 12px rgba(56, 189, 248, 0.8);
}

.brand h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  letter-spacing: 2px;
  color: var(--color-border);
}

.toolbar {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.ctl {
  height: 30px;
  padding: 0 var(--space-2);
  font-size: var(--text-sm);
  color: var(--color-border-strong);
  background: rgba(30, 41, 59, 0.9);
  border: 1px solid rgba(56, 189, 248, 0.22);
  border-radius: 6px;
  outline: none;
  cursor: pointer;
}

.ctl:focus {
  border-color: rgba(56, 189, 248, 0.6);
}

.btn:hover {
  border-color: rgba(56, 189, 248, 0.6);
  color: var(--color-border);
}

.live-status {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 12px;
  color: var(--color-muted);
}

.live-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--color-text-secondary);
}

.live-status.live .live-dot {
  background: #34d399;
  box-shadow: 0 0 8px rgba(52, 211, 153, 0.8);
}

.live-status.fallback .live-dot {
  background: var(--color-warning);
}

.live-status.unauthorized .live-dot {
  background: #f87171;
}

.updated {
  font-size: 12px;
  color: var(--color-text-secondary);
  font-variant-numeric: tabular-nums;
}

.grid {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: repeat(12, minmax(0, 1fr));
  grid-template-rows: 104px minmax(0, 1.2fr) minmax(0, 1fr);
  gap: var(--space-3);
  padding: var(--space-3);
}

.metric-row {
  grid-column: span 12;
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: var(--space-3);
  min-height: 0;
}

.cell-trend {
  grid-column: span 8;
}

.cell-rank {
  grid-column: span 4;
}

.cell-live {
  grid-column: span 4;
}

.cell-class {
  grid-column: span 4;
}

.cell-warn {
  grid-column: span 4;
}

.panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: var(--space-3) var(--space-3);
  background: rgba(17, 28, 46, 0.86);
  border: 1px solid rgba(148, 163, 184, 0.14);
  border-radius: 10px;
}

.panel-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 8px;
  flex: none;
}

.panel-head span {
  font-size: 14px;
  font-weight: 600;
  color: var(--color-border);
}

.panel-head em {
  font-style: normal;
  font-size: 12px;
  color: var(--color-text-secondary);
}

.panel-body {
  flex: 1;
  min-height: 0;
}

.scroll {
  overflow: auto;
}

.scroll::-webkit-scrollbar {
  width: 4px;
}

.scroll::-webkit-scrollbar-thumb {
  background: rgba(148, 163, 184, 0.3);
  border-radius: 2px;
}

.data-table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--text-sm);
}

.data-table th {
  text-align: left;
  font-weight: 500;
  color: var(--color-text-secondary);
  padding: var(--space-2) 8px;
  border-bottom: 1px solid rgba(148, 163, 184, 0.14);
}

.data-table td {
  padding: 8px;
  color: var(--color-border-strong);
  border-bottom: 1px solid rgba(148, 163, 184, 0.07);
  font-variant-numeric: tabular-nums;
}

.warn-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.warn-list li {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--text-sm);
  line-height: 20px;
  color: var(--color-border-strong);
}

.warn-name {
  flex: none;
  width: 64px;
  font-weight: 500;
  color: var(--color-border);
}

.warn-class {
  flex: none;
  width: 108px;
  color: var(--color-text-secondary);
}

.warn-reason {
  flex: 1;
  min-width: 0;
  color: var(--color-warning);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.empty {
  display: block;
  text-align: center;
  color: var(--color-text-secondary);
  padding: var(--space-3) 0;
}

@container (max-width: 980px) {
  .grid {
    flex: none;
    grid-template-rows: auto;
    grid-auto-rows: 300px;
  }
  .grid > * { grid-column: 1 / -1; }
  .metric-row {
    grid-template-columns: repeat(auto-fit, minmax(min(160px, 100%), 1fr));
    grid-auto-rows: 104px;
  }
  .ctl { max-width: 100%; }
  .toolbar { min-width: 0; }
}
</style>
