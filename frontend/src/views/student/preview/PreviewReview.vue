<!--
  预习与复习（FR-05）
  -----------------------------------------------------------------------------
  页面职责：只回答“今天该预习什么、该复习什么”，以及记忆曲线的完成情况。
  数据全部来自既有表（study_stat_daily / homework / knowledge_mastery /
  review_reminder / study_plan），通过 /student/learning/* 聚合接口一次取回。
  计划的新建与完成仍复用「学习计划」「今日任务」两个既有页面，不重复实现。
-->
<template>
  <div class="preview-page" v-loading="loading">
    <header class="page-header">
      <div>
        <h2>预习与复习</h2>
        <p class="hint">今天该预习什么、该复习什么，按艾宾浩斯记忆曲线自动排好。</p>
      </div>
      <div class="header-actions">
        <el-button @click="refresh">刷新</el-button>
        <el-button type="primary" @click="goCreate(1)">新建预习清单</el-button>
      </div>
    </header>

    <!-- ① 指标条 -->
    <section class="kpis" aria-label="学习概览">
      <article v-for="k in kpis" :key="k.label" class="kpi">
        <span class="kpi-label">{{ k.label }}</span>
        <strong class="kpi-value">{{ k.value }}</strong>
        <em class="kpi-hint">{{ k.hint }}</em>
      </article>
    </section>

    <!-- ② 今日动作 -->
    <section class="today" aria-label="今日动作">
      <div class="section-head">
        <h3>今日动作</h3>
        <small>到点未完成的任务会汇总在这里</small>
      </div>
      <div class="today-grid">
        <article class="today-card is-focus">
          <h4>今日预习 {{ overview?.todayPreviewCount ?? 0 }} 项</h4>
          <p>
            先看章节导学，再带着问题进课堂
            <template v-if="overview?.overdueCount"> · 含逾期 {{ overview.overdueCount }} 项</template>
          </p>
          <div class="today-actions">
            <el-button type="primary" size="small" @click="goToday">开始预习</el-button>
            <el-button text size="small" @click="goPlans(1)">查看预习清单</el-button>
          </div>
        </article>
        <article class="today-card">
          <h4>今日复习 {{ overview?.todayReviewCount ?? 0 }} 项</h4>
          <p>记忆曲线到点的复习任务，完成后会自动推进进度</p>
          <div class="today-actions">
            <el-button size="small" @click="goToday">去复习</el-button>
            <el-button text size="small" @click="goPlans(2)">查看复习计划</el-button>
          </div>
        </article>
      </div>
    </section>

    <!-- ③ 模块实况卡 -->
    <section class="modules" aria-label="模块入口">
      <article class="module" role="button" tabindex="0" @click="goPlans(1)" @keyup.enter="goPlans(1)">
        <h4>预习清单</h4>
        <p class="module-metric">{{ overview?.previewPlanCount ?? 0 }} 个预习计划</p>
        <span class="module-go">按课程章节挑知识点 →</span>
      </article>
      <article class="module" role="button" tabindex="0" @click="goPlans(2)" @keyup.enter="goPlans(2)">
        <h4>复习计划</h4>
        <p class="module-metric">{{ overview?.reviewPlanCount ?? 0 }} 个复习 / 备考计划</p>
        <span class="module-go">看进度与任务明细 →</span>
      </article>
      <article class="module" role="button" tabindex="0" @click="scrollToCurve" @keyup.enter="scrollToCurve">
        <h4>记忆曲线</h4>
        <p class="module-metric">保持率 {{ curve?.retention == null ? '暂无' : curve.retention + '%' }}</p>
        <span class="module-go">6 个复习节点 →</span>
      </article>
    </section>

    <!-- ④ 计划清单：新建的预习/复习计划立刻可见 -->
    <section class="plans" aria-label="我的计划">
      <div class="section-head">
        <h3>我的计划</h3>
        <small>新建的预习清单和复习计划会立刻出现在这里</small>
      </div>
      <div class="plan-grid">
        <article class="plan-card">
          <header class="plan-card-head">
            <h4>预习清单 <em>{{ overview?.previewPlanCount ?? 0 }}</em></h4>
            <el-button text type="primary" size="small" @click="goCreate(1)">新建</el-button>
          </header>
          <ul v-if="previewPlans.length" class="plan-list">
            <li v-for="p in previewPlans" :key="p.planId" @click="goPlanDetail(p.planId)">
              <div class="plan-main">
                <span class="plan-title">{{ p.title }}</span>
                <span class="plan-meta">
                  {{ p.courseName || '未关联课程' }} · {{ p.finishedCount ?? 0 }}/{{ p.itemCount ?? 0 }} 项
                </span>
              </div>
              <div class="plan-side">
                <el-progress :percentage="p.progress ?? 0" :stroke-width="6" :show-text="false" class="plan-bar" />
                <el-tag size="small" :type="statusTagType(p.status)">{{ statusLabel(p.status) }}</el-tag>
              </div>
            </li>
          </ul>
          <p v-else class="empty">还没有预习清单，点「新建」选课程与知识点即可生成</p>
        </article>

        <article class="plan-card">
          <header class="plan-card-head">
            <h4>复习计划 <em>{{ overview?.reviewPlanCount ?? 0 }}</em></h4>
            <el-button text type="primary" size="small" @click="goCreate(2)">新建</el-button>
          </header>
          <ul v-if="reviewPlans.length" class="plan-list">
            <li v-for="p in reviewPlans" :key="p.planId" @click="goPlanDetail(p.planId)">
              <div class="plan-main">
                <span class="plan-title">
                  {{ p.title }}
                  <el-tag v-if="p.planType === 3" size="small" type="warning">备考</el-tag>
                </span>
                <span class="plan-meta">
                  {{ p.courseName || '未关联课程' }} · {{ p.finishedCount ?? 0 }}/{{ p.itemCount ?? 0 }} 项
                </span>
              </div>
              <div class="plan-side">
                <el-progress :percentage="p.progress ?? 0" :stroke-width="6" :show-text="false" class="plan-bar" />
                <el-tag size="small" :type="statusTagType(p.status)">{{ statusLabel(p.status) }}</el-tag>
              </div>
            </li>
          </ul>
          <p v-else class="empty">还没有复习计划，点「新建」按记忆曲线生成 6 个复习节点</p>
        </article>
      </div>
    </section>

    <!-- ⑤ 记忆曲线 -->
    <section ref="curveRef" class="curve" aria-label="记忆曲线">
      <div class="section-head">
        <h3>记忆曲线</h3>
        <small>当天 / 第1天 / 第2天 / 第4天 / 第7天 / 第15天</small>
      </div>
      <div v-if="hasCurveData" class="curve-grid">
        <div v-for="s in stages" :key="s.stage" class="curve-item">
          <div class="curve-bar">
            <div class="curve-fill" :class="{ 'is-weak': s.stage === curve?.weakestStage }" :style="{ height: s.rate + '%' }" />
          </div>
          <strong class="curve-rate">{{ s.rate }}%</strong>
          <span class="curve-label">{{ s.label }}</span>
          <em class="curve-count">{{ s.done }}/{{ s.total }}</em>
        </div>
      </div>
      <p v-else class="empty">
        还没有复习任务。先创建预习清单或复习计划，系统会按记忆曲线自动生成 6 个复习节点。
      </p>
      <p v-if="hasCurveData" class="curve-foot">
        <span>保持率：{{ curve?.retention == null ? '暂无掌握度记录' : curve.retention + '%' }}</span>
        <span v-if="curve?.weakestLabel">最需补强：{{ curve.weakestLabel }}</span>
      </p>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getLearningOverview, getMemoryCurve } from '@/api/v1/learning'
import { listMyPlans } from '@/api/v1/studyPlan'

const router = useRouter()
const loading = ref(false)
const overview = ref(null)
const curve = ref(null)
const curveRef = ref(null)
const previewPlans = ref([])
const reviewPlans = ref([])

const kpis = computed(() => {
  const o = overview.value || {}
  return [
    {
      label: '今日学习',
      value: `${o.todayMinutes ?? 0} min`,
      hint: (o.todayMinutes ?? 0) > 0 ? '今日有效学习时长' : '今日暂无学习记录'
    },
    {
      label: '待完成作业',
      value: `${o.pendingHomework ?? 0} 项`,
      hint: (o.pendingHomework ?? 0) > 0 ? '请留意截止时间' : '作业都已提交'
    },
    {
      label: '连续打卡',
      value: `${o.streakDays ?? 0} 天`,
      hint: '单日学习 ≥ 5 分钟计一次'
    },
    {
      label: '知识掌握度',
      value: o.masteryRate == null ? '暂无' : `${o.masteryRate}%`,
      hint: o.masteryRate == null ? '暂无掌握度记录' : '按知识点加权平均'
    }
  ]
})

const stages = computed(() => {
  const list = curve.value?.stages || []
  if (list.length) return list
  return ['当天', '第1天', '第2天', '第4天', '第7天', '第15天'].map((label, i) => ({
    stage: i + 1,
    label,
    total: 0,
    done: 0,
    rate: 0
  }))
})

const hasCurveData = computed(() => stages.value.some((s) => s.total > 0))

async function loadOverview() {
  const res = await getLearningOverview()
  if (res.code === 200) {
    overview.value = res.data
  } else {
    ElMessage.error(res.msg || '加载学习概览失败')
  }
}

async function loadCurve() {
  const res = await getMemoryCurve()
  if (res.code === 200) {
    curve.value = res.data
  } else {
    ElMessage.error(res.msg || '加载记忆曲线失败')
  }
}

async function loadPlans() {
  // 一次取回本人全部计划再按类型分组：预习=1，复习=2，备考=3
  const res = await listMyPlans({ page: 1, size: 100 })
  if (res.code !== 200) {
    ElMessage.error(res.msg || '加载计划清单失败')
    return
  }
  const all = res.data?.list || []
  previewPlans.value = all.filter((p) => p.planType === 1).slice(0, 5)
  reviewPlans.value = all.filter((p) => p.planType === 2 || p.planType === 3).slice(0, 5)
}

async function refresh() {
  loading.value = true
  try {
    await Promise.all([loadOverview(), loadCurve(), loadPlans()])
  } catch (e) {
    ElMessage.error('加载失败：' + (e.response?.data?.msg || e.message))
  } finally {
    loading.value = false
  }
}

function statusLabel(s) {
  return { 0: '未开始', 1: '进行中', 2: '已完成', 3: '已过期' }[s] || '—'
}
function statusTagType(s) {
  return { 0: 'info', 1: 'warning', 2: 'success', 3: 'danger' }[s] || 'info'
}
function goPlanDetail(planId) {
  router.push(`/student/plans/${planId}`)
}

function goPlans(type) {
  router.push({ path: '/student/plans', query: type ? { type } : {} })
}
function goCreate(planType) {
  router.push({ path: '/student/plans/create', query: { planType } })
}
function goToday() {
  router.push('/student/tasks/today')
}
function scrollToCurve() {
  curveRef.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

onMounted(refresh)
</script>

<style scoped>
.preview-page {
  padding: var(--space-4) 24px 32px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  flex-wrap: wrap;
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

.kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-3);
  margin-bottom: 16px;
}

.kpi {
  padding: var(--space-3) 16px;
  border-radius: var(--radius-lg, 12px);
  background: var(--color-surface, var(--color-surface));
  border: 1px solid var(--color-border, var(--color-border));
  box-shadow: var(--shadow-sm, 0 1px 2px rgba(0, 0, 0, 0.04));
}

.kpi-label {
  display: block;
  font-size: 12px;
  color: var(--color-muted);
  margin-bottom: 4px;
}

.kpi-value {
  display: block;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-text-strong);
}

.kpi-hint {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  font-style: normal;
  color: var(--color-muted);
}

.section-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
}

.section-head h3 {
  margin: 0;
  font-size: var(--text-md);
  color: var(--color-text-strong);
}

.section-head small {
  color: var(--color-muted);
}

.today {
  margin-bottom: 16px;
}

.today-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

.today-card {
  padding: 16px;
  border-radius: var(--radius-lg, 12px);
  background: var(--color-surface, var(--color-surface));
  border: 1px solid var(--color-border, var(--color-border));
}

.today-card.is-focus {
  border-color: var(--color-primary-border);
  background: var(--color-primary-soft);
}

.today-card h4 {
  margin: 0 0 var(--space-2);
  font-size: 16px;
  color: var(--color-text-strong);
}

.today-card p {
  margin: 0 0 var(--space-3);
  font-size: var(--text-sm);
  color: var(--color-muted);
  line-height: 1.6;
}

.today-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.modules {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-3);
  margin-bottom: 16px;
}

.module {
  padding: 16px;
  border-radius: var(--radius-lg, 12px);
  background: var(--color-surface, var(--color-surface));
  border: 1px solid var(--color-border, var(--color-border));
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.module:hover,
.module:focus-visible {
  border-color: var(--color-primary-border);
  box-shadow: var(--shadow-md, 0 4px 12px rgba(0, 0, 0, 0.08));
  outline: none;
}

.module h4 {
  margin: 0 0 var(--space-2);
  font-size: var(--text-md);
  color: var(--color-text-strong);
}

.module-metric {
  margin: 0 0 var(--space-2);
  font-size: 20px;
  font-weight: 600;
  color: var(--color-primary);
}

.module-go {
  font-size: 12px;
  color: var(--color-muted);
}

.plans {
  margin-bottom: 16px;
}

.plan-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

.plan-card {
  padding: 16px;
  border-radius: var(--radius-lg, 12px);
  background: var(--color-surface, var(--color-surface));
  border: 1px solid var(--color-border, var(--color-border));
}

.plan-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.plan-card-head h4 {
  margin: 0;
  font-size: var(--text-md);
  color: var(--color-text-strong);
}

.plan-card-head em {
  margin-left: 4px;
  font-style: normal;
  font-weight: 400;
  font-size: 12px;
  color: var(--color-muted);
}

.plan-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.plan-list li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-2) 8px;
  border-bottom: 1px solid var(--color-border, var(--color-surface-3));
  border-radius: 8px;
  cursor: pointer;
}

.plan-list li:last-child {
  border-bottom: none;
}

.plan-list li:hover {
  background: var(--color-fill, var(--color-surface-2));
}

.plan-main {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
}

.plan-title {
  font-size: 14px;
  color: var(--color-text-strong);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.plan-meta {
  font-size: 12px;
  color: var(--color-muted);
}

.plan-side {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.plan-bar {
  width: 72px;
}

.curve {
  padding: 16px;
  border-radius: var(--radius-lg, 12px);
  background: var(--color-surface, var(--color-surface));
  border: 1px solid var(--color-border, var(--color-border));
}

.curve-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: var(--space-3);
  align-items: end;
  margin-top: 8px;
}

.curve-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.curve-bar {
  width: 100%;
  max-width: 56px;
  height: 110px;
  border-radius: 8px;
  background: var(--color-fill, var(--color-surface-3));
  display: flex;
  align-items: flex-end;
  overflow: hidden;
}

.curve-fill {
  width: 100%;
  border-radius: 8px 8px 0 0;
  background: var(--color-primary);
  transition: height 0.25s ease;
}

.curve-fill.is-weak {
  background: var(--state-warning-fg, var(--color-warning));
}

.curve-rate {
  font-size: 14px;
  color: var(--color-text-strong);
}

.curve-label {
  font-size: 12px;
  color: var(--color-text);
}

.curve-count {
  font-size: 12px;
  font-style: normal;
  color: var(--color-muted);
}

.curve-foot {
  display: flex;
  gap: 16px;
  margin: var(--space-3) 0 0;
  font-size: 12px;
  color: var(--color-muted);
}

.empty {
  margin: 8px 0 0;
  font-size: var(--text-sm);
  color: var(--color-muted);
}

@media (max-width: 1024px) {
  .kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .modules {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 639px) {
  .kpis,
  .today-grid,
  .modules,
  .plan-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .curve-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
</style>
