<template>
  <main class="main" :class="{ 'dashboard-main': showDashboard, 'has-embedded-panel': showCompanionChat || showPrivateChat }">
    <header v-if="!showPrivateChat && !showPreviewView" class="topbar" :class="{ 'card-hero': !showCompanionChat && !showDashboard }">
      <div class="title-wrap">
        <h1>{{ showTeachingSetup ? '课程与班级管理' : current.title }}</h1>
        <p>{{ current.desc }}</p>
      </div>
    </header>

    <!-- 我的课程：已选课程列表 + 课程内学习数据 -->
    <MyCourses v-if="showMyCourses" />

    <!-- 教师我的课程：任教课程与自建课程列表 + 课程详情 -->
    <TeacherMyCourses v-else-if="showTeacherMyCourses" />

    <!-- 预习与复习：已接入真实数据，替换占位卡片 -->
    <PreviewReview v-else-if="showPreviewView" />
    <AdminDashboard v-else-if="showDashboard" embedded />
    <TeachingSetup v-else-if="showTeachingSetup" embedded />

    <!-- 数字人陪伴（FR-01）：直接内嵌对话面板，侧栏保持不动，可随时切分组 -->
    <AiChatPanel v-else-if="showCompanionChat" />
    <PrivateChat v-else-if="showPrivateChat" embedded />

    <template v-else>
    <section class="cards card-panel" aria-label="功能入口">
      <article v-for="f in current.features" :key="f.name" class="card">
        <div class="card-head">
          <div class="badge" aria-hidden="true"><Icon :name="f.icon" aria-hidden="true" /></div>
        </div>
        <h3>
          {{ f.name }}
          <em v-if="f.noticeBadge && noticeUnread > 0" class="card-badge" aria-hidden="true">
            {{ noticeUnread > 99 ? '99+' : noticeUnread }}
          </em>
        </h3>
        <p>{{ f.desc }}</p>
        <div class="card-foot">
          <!-- 用 button 而非在卡片上绑 click：可 Tab 聚焦、可回车触发（坑 4） -->
          <button class="enter" type="button" @click="open(f)">
            {{ f.path ? '进入' : '界面预览' }}<span aria-hidden="true">→</span>
          </button>
        </div>
      </article>
    </section>

    </template>
  </main>

</template>

<script setup>
import { computed, defineAsyncComponent, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useConsoleGroup } from '@/composables/useConsoleGroup'
import Icon from './Icon.vue'
import { getUnreadCount } from '../api/v1/notification'
import { consoleEntry } from '../utils/consoleNav'

const props = defineProps({ role: { type: String, required: true } })
const route = useRoute()
const router = useRouter()
const { groups, current, activeKey } = useConsoleGroup()

const AdminDashboard = defineAsyncComponent(() => import('../views/admin/dashboard/index.vue'))
const showDashboard = computed(() => props.role === 'admin' && activeKey.value === 'data')

const TeachingSetup = defineAsyncComponent(() => import('../views/admin/TeachingSetup.vue'))
const showTeachingSetup = computed(() => props.role === 'admin' && activeKey.value === 'course')

/** 数字人陪伴（FR-01）：直接在工作台内嵌对话面板，不跳页、侧栏不变 */
const AiChatPanel = defineAsyncComponent(() => import('./AiChatPanel.vue'))
const PrivateChat = defineAsyncComponent(() => import('../views/chat/index.vue'))
const showPrivateChat = computed(() => props.role !== 'admin' && activeKey.value === 'chat')
const showCompanionChat = computed(() => activeKey.value === 'companion')

/** 预习与复习（FR-05）已接入真实数据，用专门页面替换通用占位卡片 */
const PreviewReview = defineAsyncComponent(() => import('../views/student/preview/PreviewReview.vue'))
const showPreviewView = computed(() => props.role === 'student' && activeKey.value === 'preview')

/** 我的课程：班级课程与自主选修 */
const MyCourses = defineAsyncComponent(() => import('../views/student/my-course/MyCourses.vue'))
const showMyCourses = computed(() => props.role === 'student' && activeKey.value === 'my-courses')

/** 教师我的课程：任教课程与自建课程 */
const TeacherMyCourses = defineAsyncComponent(() => import('../views/teacher/MyCourses.vue'))
const showTeacherMyCourses = computed(() => props.role === 'teacher' && activeKey.value === 'my-courses')

// 仅有提醒卡片的工作台需要轮询通知数
const noticeUnread = ref(0)
let noticeTimer = null

async function loadNoticeUnread() {
  try {
    const res = await getUnreadCount()
    if (res.code === 200) noticeUnread.value = res.data?.count || 0
  } catch (e) {
    /* 未登录或接口异常时忽略：不打扰用户，也不在控制台刷错误 */
  }
}

onMounted(() => {
  if (!groups.value.some(group => group.features?.some(item => item.noticeBadge))) return
  loadNoticeUnread()
  noticeTimer = setInterval(loadNoticeUnread, 5000)
})

onUnmounted(() => {
  if (noticeTimer) clearInterval(noticeTimer)
})

/** 入口点击：有 path 直接跳；占位功能统一 toast，避免「点了没反应」（原则五） */
function open(item) {
  if (item && typeof item === 'object' && item.path) {
    // 带上来源分组：内页的「返回工作台」据此回到用户点进来的那个分组，
    // 而不是一律回落到默认的第一组（统一走 utils/consoleNav.js）。
    router.push(consoleEntry({
      role: props.role,
      group: activeKey.value,
      path: item.path,
      existingQuery: route.query
    }))
    return
  }
  const name = typeof item === 'string' ? item : item.name
  ElMessage({ message: `「${name}」界面占位，功能待接入`, type: 'info', duration: 1800 })
}

</script>

<style scoped>
/* ===== 布局：栅格 + 断点（PPT 第 11 页） ===== */
.main {
  padding: var(--space-4) var(--space-5);
  /* 只有主区滚动：整屏不随浏览器滚动，翻页在内部完成 */
  overflow-y: auto;
  min-width: 0;
  height: 100vh;
}

/* 内嵌对话面板时：主区不滚动，交给面板自己滚（否则出现双滚动条） */
.main.has-embedded-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.dashboard-main {
  display: flex;
  flex-direction: column;
}

.dashboard-main > .topbar {
  flex: none;
}

.topbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
  flex-wrap: wrap;
}

.title-wrap h1 {
  margin: 0 0 var(--space-1);
  font-size: var(--text-xl);
  color: var(--color-text-strong);
  font-family: var(--font-head);
}

.title-wrap p {
  margin: 0;
  font-size: var(--text-xs);
  color: var(--color-muted);
  max-width: 72ch;
}

.card-badge {
  background: var(--color-danger);
  color: white;
  padding: 0 5px;
  font: normal var(--text-xs)/1.5 var(--font-sans);
  border-radius: var(--radius-pill);
  position: static;
  display: inline-block;
  margin-left: var(--space-1);
  vertical-align: 2px;
}

/* ===== 功能卡片：auto-fill 响应式栅格 ===== */
.main:has(> .cards) > :is(.topbar, .cards) {
  max-width: 980px;
  margin-inline: auto;
}
.cards { overflow: hidden; }
.card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  column-gap: var(--space-3);
  padding: 16px clamp(16px, 4vw, 28px);
}
.card + .card { border-top: 1px solid var(--border); }
.card:hover, .card:focus-within { background: var(--surface-2); }
.card-head { grid-row: 1 / 3; }
.card-foot { grid-column: 3; grid-row: 1 / 3; }
.card h3, .card p {
  margin: 0;
  font-size: var(--text-sm);
  line-height: var(--leading-normal);
  color: var(--color-muted);
}

.badge :deep(.ic) {
  width: 20px;
  height: 20px;
}

/* 优先级标签：用语义色文字 + 文字内容，不只靠颜色 */
.card h3 {
  margin: 0 0 var(--space-1);
  font-size: var(--text-md);
  font-weight: var(--weight-semibold);
  color: var(--color-text-strong);
}

.card p {
  margin: 0 0 var(--space-3);
  font-size: var(--text-xs);
  line-height: var(--leading-normal);
  color: var(--color-muted);
  min-height: 40px;
  flex: 1;
}

.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

.enter {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  min-height: 36px;
  padding: 0 var(--space-3);
  border-radius: var(--radius-md);
  cursor: pointer;
  font-size: var(--text-sm);
  font-family: inherit;
  font-weight: var(--weight-medium);
  border: 1px solid var(--color-primary);
  color: var(--color-on-primary);
  background: var(--color-primary);
  transition: background var(--duration-fast) var(--easing-standard);
}

.enter:hover {
  background: var(--color-primary-hover);
  border-color: var(--color-primary-hover);
}

.enter:active {
  background: var(--color-primary-active);
}

.enter span {
  transition: transform var(--duration-fast) var(--easing-standard);
}

.card:hover .enter span {
  transform: translateX(3px);
}

.foot {
  margin-top: var(--space-4);
  text-align: center;
  font-size: var(--text-xs);
  color: var(--color-muted);
}

/* ===== 断点：平板 640–1024 ===== */
@media (min-width: 640px) and (max-width: 1024px) {

  .main {
    padding: var(--space-3) var(--space-4);
  }
}

/* ===== 断点：手机 < 640（导航收进抽屉，禁止横向滚动） ===== */
@media (max-width: 639px) {

  .main {
    padding: calc(var(--hit-target) + var(--space-2)) var(--space-3) var(--space-4);
  }

  .topbar {
    flex-direction: column;
    align-items: stretch;
  }


}
</style>
