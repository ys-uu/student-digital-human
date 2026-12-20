<!--
  RoleConsole —— 应用外壳（侧栏 + 顶栏 + 内容区）
  -----------------------------------------------------------------------------
  规范依据（PPT 第 14 页 NAV / 第 11 页 LAYOUT / 第 21 页 CHECKLIST）：
    · 主导航条目数受控，当前页高亮（原则一 + 原则五：知道自己在哪）
    · 顶层 Tab 与 URL 的 ?group= 同步，刷新/分享不丢位置
    · 顶栏图标按钮统一 .es-hit（≥44×44px，坑 4）
    · 所有图标按钮带 aria-label / 可见文字（坑 4：不只靠图标传达含义）
    · 三档断点：桌面侧边栏常驻 / 平板收窄 / 手机导航收进抽屉（第 11 页表格）
    · 「界面占位」类入口用统一的 info toast 反馈（原则五），不再静默无反应
-->
<template>
  <div class="console">
    <!-- 手机端抽屉开关：aria-expanded 反映展开状态 -->
    <button
      class="nav-toggle es-hit"
      type="button"
      :aria-expanded="String(navOpen)"
      aria-controls="side-nav"
      :aria-label="navOpen ? '收起导航' : '展开导航'"
      @click="navOpen = !navOpen">
      <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
        <path d="M4 7h16M4 12h16M4 17h16" stroke-linecap="round" />
      </svg>
    </button>

    <!-- 遮罩：只在手机端展开时出现，点击关闭 -->
    <div v-if="navOpen" class="nav-mask" aria-hidden="true" @click="navOpen = false" />

    <aside id="side-nav" class="side" :class="{ 'is-open': navOpen }">
      <div class="side-brand">
        <div class="logo" aria-hidden="true">AI</div>
        <div class="brand-txt">
          <strong>AI 数字人助教</strong>
          <span>{{ meta.label }}工作台</span>
        </div>
      </div>

      <!-- 主导航：语义化 nav + 当前项 aria-current="page" -->
      <nav class="nav" aria-label="主导航">
        <button
          v-for="g in groups"
          :key="g.key"
          type="button"
          class="nav-item"
          :class="{ active: activeKey === g.key }"
          :aria-current="activeKey === g.key ? 'page' : undefined"
          @click="selectGroup(g.key)">
          <Icon :name="g.icon" />
          <span>{{ g.title }}</span>
          <em v-if="g.tag !== '—'" class="nav-tag">{{ g.tag }}</em>
        </button>
      </nav>

      <div class="side-user">
        <div class="avatar" aria-hidden="true">{{ initial }}</div>
        <div class="who">
          <strong>{{ username }}</strong>
          <span>{{ meta.label }}</span>
        </div>
        <button class="logout es-hit" type="button" title="退出登录" aria-label="退出登录" @click="handleLogout">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
            <path d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3" stroke-linecap="round" />
            <path d="M10 8l-4 4 4 4M6 12h9" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </button>
      </div>
    </aside>

    <main class="main" :class="{ 'dashboard-main': showDashboard }">
      <header class="topbar">
        <div class="title-wrap">
          <h1>{{ showTeachingSetup ? '课程与班级管理' : current.title }}</h1>
          <p>{{ current.desc }}</p>
        </div>
        <div class="top-right">
          <RouterLink
            v-if="role === 'student'"
            class="enrollment-shortcut"
            :to="{ name: 'student-join-class', query: { group: activeKey, from: 'console' } }">
            申请加入班级
          </RouterLink>
          <RouterLink
            v-if="role === 'teacher'"
            class="enrollment-shortcut"
            :to="consoleEntry({ role, group: activeKey, path: '/teacher/join-requests' })">
            加入班级申请
          </RouterLink>
          <button
            class="icon-btn es-hit"
            type="button"
            :aria-label="role === 'teacher' ? '我教的课' : '课程中心'"
            :title="role === 'teacher' ? '我教的课' : '课程中心'"
            @click="goEntry({ path: role === 'teacher' ? '/teacher/custom-courses' : '/courses' })">
            <Icon name="graduation" />
          </button>
          <!-- 私信入口：学生与教师可用，管理员不参与私信故不展示 -->
          <button
            v-if="role !== 'admin'"
            class="icon-btn es-hit"
            type="button"
            :aria-label="`私信，${unreadCount > 0 ? unreadCount + ' 条未读' : '无未读'}`"
            title="私信"
            @click="$router.push('/chat')">
            <Icon name="chat" />
            <em v-if="unreadCount > 0" class="chat-badge" aria-hidden="true">{{ unreadCount > 99 ? '99+' : unreadCount }}</em>
          </button>
          <span class="role-pill">{{ meta.label }}</span>
          <button
            v-if="role === 'teacher'"
            class="icon-btn es-hit"
            type="button"
            title="入班审批"
            :aria-label="`入班审批，${pendingJoinCount} 条待处理`"
            @click="goEntry({ path: '/teacher/join-requests' })">
            <Icon name="users" />
            <em v-if="pendingJoinCount" class="chat-badge" aria-hidden="true">{{ pendingJoinCount > 99 ? '99+' : pendingJoinCount }}</em>
          </button>
          <button
            class="icon-btn es-hit"
            type="button"
            title="通知提醒"
            :aria-label="`通知提醒，${noticeUnread > 0 ? noticeUnread + ' 条未读' : '无未读'}`"
            @click="openNotice">
            <Icon name="bell" />
            <em v-if="noticeUnread > 0" class="notice-badge" aria-hidden="true">{{ noticeUnread > 99 ? '99+' : noticeUnread }}</em>
            <i v-else class="dot" aria-hidden="true"></i>
          </button>
          <button class="icon-btn es-hit" type="button" title="搜索" aria-label="全局搜索" @click="open('全局搜索')">
            <Icon name="search" />
          </button>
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

      <template v-else>
      <section class="cards" aria-label="功能入口">
        <article v-for="f in current.features" :key="f.name" class="card">
          <div class="card-head">
            <div class="badge" aria-hidden="true"><Icon :name="f.icon" /></div>
            <span v-if="f.prio" class="prio" :class="f.prio === 'P0' ? 'p0' : 'p1'">{{ f.prio }}</span>
          </div>
          <h3>
            {{ f.name }}
            <em v-if="f.noticeBadge && noticeUnread > 0" class="notice-badge card-badge" aria-hidden="true">
              {{ noticeUnread > 99 ? '99+' : noticeUnread }}
            </em>
          </h3>
          <p>{{ f.desc }}</p>
          <div class="card-foot">
            <!-- 用 button 而非在卡片上绑 click：可 Tab 聚焦、可回车触发（坑 4） -->
            <button class="enter" type="button" @click="open(f)">
              {{ f.path ? '进入' : '界面预览' }}<span aria-hidden="true">→</span>
            </button>
            <small>{{ f.path ? '已开放' : '待接入' }}</small>
          </div>
        </article>
      </section>

      <footer class="foot">按《需求分析说明书》FR-01 ～ FR-10 规划 · 界面占位</footer>
      </template>
    </main>

    <ThemeSwitcher />
  </div>
</template>

<script setup>
import { computed, defineAsyncComponent, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../stores/user'
import { usePrivateSocket } from '../composables/usePrivateSocket'
import { pendingJoinCount } from '../composables/useEnrollmentNotifications'
import { ElMessage } from 'element-plus'
import Icon from './Icon.vue'
import ThemeSwitcher from './ThemeSwitcher.vue'
import { applyTheme, currentTheme } from '../config/themes.js'
import menus from '../config/menus.js'
import { getUnreadCount } from '../api/v1/notification'
import { consoleEntry } from '../utils/consoleNav'

const props = defineProps({ role: { type: String, required: true } })
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { unreadCount } = usePrivateSocket()

const meta = computed(() => menus[props.role].meta)
const groups = computed(() => menus[props.role].groups)

const AdminDashboard = defineAsyncComponent(() => import('../views/admin/dashboard/index.vue'))
const showDashboard = computed(() => props.role === 'admin' && activeKey.value === 'data')

/** 顶层分组与 URL ?group= 同步：刷新/分享不丢当前位置 */
const activeKey = ref(
  groups.value.some((g) => g.key === route.query.group) ? route.query.group : groups.value[0].key
)
const current = computed(() => groups.value.find((g) => g.key === activeKey.value) || groups.value[0])
const TeachingSetup = defineAsyncComponent(() => import('../views/admin/TeachingSetup.vue'))
const showTeachingSetup = computed(() => props.role === 'admin' && activeKey.value === 'course')

/** 预习与复习（FR-05）已接入真实数据，用专门页面替换通用占位卡片 */
const PreviewReview = defineAsyncComponent(() => import('../views/student/preview/PreviewReview.vue'))
const showPreviewView = computed(() => props.role === 'student' && activeKey.value === 'preview')

/** 我的课程：班级课程与自主选修 */
const MyCourses = defineAsyncComponent(() => import('../views/student/my-course/MyCourses.vue'))
const showMyCourses = computed(() => props.role === 'student' && activeKey.value === 'my-courses')

/** 教师我的课程：任教课程与自建课程 */
const TeacherMyCourses = defineAsyncComponent(() => import('../views/teacher/MyCourses.vue'))
const showTeacherMyCourses = computed(() => props.role === 'teacher' && activeKey.value === 'my-courses')

/** 手机端导航抽屉 */
const navOpen = ref(false)

const username = computed(() => userStore.userInfo?.realName || userStore.userInfo?.userNo || meta.value.label)
const initial = computed(() => (username.value || 'U').slice(0, 1).toUpperCase())

watch(
  () => props.role,
  () => {
    if (!groups.value.some((g) => g.key === activeKey.value)) {
      activeKey.value = groups.value[0].key
    }
  }
)

function selectGroup(key) {
  activeKey.value = key
  navOpen.value = false
  router.replace({ query: { ...route.query, group: key } })
}

// 通知未读数：5 秒轮询，用于顶栏铃铛和「完成提醒」卡片角标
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

function openNotice() {
  if (props.role === 'student') {
    router.push('/student/notifications')
    return
  }
  open('通知中心')
}

onMounted(() => {
  applyTheme(currentTheme())
  loadNoticeUnread()
  noticeTimer = setInterval(loadNoticeUnread, 5000)
})

onUnmounted(() => {
  if (noticeTimer) clearInterval(noticeTimer)
})

/**
 * 顶部快捷入口：同样要带上来源分组。
 * 模板里不要直接写 consoleEntry(...)：<script setup> 的绑定在模板里要通过 $setup/直接引用，
 * 早期写成 $router.push(consoleEntry(...)) 会因为拿不到函数而报 ReferenceError，
 * 表现就是「点击按钮毫无反应」。这里用普通方法包一层，模板只调这个方法。
 */
function goEntry({ path, query = {} }) {
  router.push(consoleEntry({
    role: props.role,
    group: activeKey.value,
    path,
    query,
    existingQuery: route.query
  }))
}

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

const handleLogout = async () => {
  await userStore.logout()
  router.push('/login')
}
</script>

<style scoped>
/* ===== 布局：栅格 + 断点（PPT 第 11 页） ===== */
.console {
  display: grid;
  grid-template-columns: 240px minmax(0, 1fr);
  min-height: 100vh;
  background-color: var(--color-bg);
  background-image: var(--color-bg-image);
  color: var(--color-text);
  font-family: var(--font-sans);
  font-size: var(--text-sm);
}

.nav-toggle {
  display: none;
  position: fixed;
  top: var(--space-2);
  left: var(--space-2);
  z-index: calc(var(--z-sticky) + 2);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text);
  border-radius: var(--radius-md);
  cursor: pointer;
}

.nav-mask {
  display: none;
}

/* ===== 侧栏 ===== */
.side {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-4) var(--space-3) var(--space-3);
  background: var(--color-sidebar);
  border-right: 1px solid var(--color-border);
  min-height: 100vh;
}

.side-brand {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: 0 var(--space-2) var(--space-3);
}

.logo {
  width: 38px;
  height: 38px;
  border-radius: var(--radius-lg);
  flex: none;
  display: grid;
  place-items: center;
  font-weight: var(--weight-bold);
  font-size: var(--text-sm);
  color: var(--color-on-primary);
  background: var(--color-primary);
}

.brand-txt {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.brand-txt strong {
  font-size: var(--text-sm);
  color: var(--color-text-strong);
  font-family: var(--font-head);
}

.brand-txt span {
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.nav {
  display: grid;
  gap: var(--space-1);
  overflow-y: auto;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  min-height: var(--hit-target); /* 坑 4：可点区域 ≥ 44px */
  padding: var(--space-1) var(--space-2);
  border-radius: var(--radius-md);
  border: 1px solid transparent;
  background: transparent;
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  font-family: inherit;
  cursor: pointer;
  text-align: left;
  transition:
    background var(--duration-fast) var(--easing-standard),
    color var(--duration-fast) var(--easing-standard);
}

.nav-item:hover {
  color: var(--color-text-strong);
  background: var(--color-surface-2);
}

/* 当前项高亮：主色 + 主色浅底 + 左侧色条（不只用颜色，还有字重与边框） */
.nav-item.active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary-border);
  font-weight: var(--weight-semibold);
}

.nav-item :deep(.ic) {
  width: 17px;
  height: 17px;
  flex: none;
}

.nav-tag {
  margin-left: auto;
  font-style: normal;
  font-size: var(--text-xs);
  padding: 0 var(--space-1);
  border-radius: var(--radius-sm);
  color: var(--color-muted);
  background: var(--color-surface-2);
}

.side-user {
  margin-top: auto;
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-2);
  border-radius: var(--radius-md);
  background: var(--color-surface-2);
  border: 1px solid var(--color-border);
}

.avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  flex: none;
  display: grid;
  place-items: center;
  font-size: var(--text-xs);
  font-weight: var(--weight-bold);
  color: var(--color-on-primary);
  background: var(--color-primary);
}

.who {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.who strong {
  font-size: var(--text-sm);
  color: var(--color-text-strong);
}

.who span {
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.logout {
  margin-left: auto;
  padding: 0;
  display: grid;
  place-items: center;
  cursor: pointer;
  border: 0;
  background: transparent;
  color: var(--color-muted);
  border-radius: var(--radius-md);
}

.logout svg {
  width: 16px;
  height: 16px;
}

.logout:hover {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

/* ===== 主区 ===== */
.main {
  padding: var(--space-4) var(--space-5);
  overflow: auto;
  min-width: 0;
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

.top-right {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

.enrollment-shortcut {
  display: inline-flex;
  align-items: center;
  min-height: var(--hit-target);
  padding: 0 var(--space-3);
  border: 1px solid var(--color-primary-border);
  border-radius: var(--radius-md);
  background: var(--color-primary-soft);
  color: var(--color-primary);
  font-size: var(--text-sm);
  font-weight: var(--weight-semibold);
  text-decoration: none;
  white-space: nowrap;
}

.enrollment-shortcut:hover {
  border-color: var(--color-primary);
  text-decoration: none;
}

.role-pill {
  font-size: var(--text-xs);
  padding: var(--space-1) var(--space-3);
  border-radius: var(--radius-pill);
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary-border);
}

.icon-btn {
  position: relative;
  padding: 0;
  display: grid;
  place-items: center;
  border-radius: var(--radius-md);
  cursor: pointer;
  color: var(--color-text-secondary);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
}

.icon-btn:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.icon-btn :deep(.ic) {
  width: 17px;
  height: 17px;
}

.icon-btn .dot,
.chat-badge,
.notice-badge {
  position: absolute;
  border-radius: var(--radius-pill);
  background: var(--color-danger);
  color: var(--color-surface);
  text-align: center;
}

.icon-btn .dot {
  top: 7px;
  right: 8px;
  width: 6px;
  height: 6px;
}

.chat-badge,
.notice-badge {
  top: -5px;
  right: -5px;
  min-width: 16px;
  height: 16px;
  padding: 0 var(--space-1);
  font-size: var(--text-2xs);
  font-style: normal;
  line-height: 16px;
}

.card-badge {
  position: static;
  display: inline-block;
  margin-left: var(--space-1);
  vertical-align: 2px;
}

/* ===== 功能卡片：auto-fill 响应式栅格 ===== */
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(246px, 1fr));
  gap: var(--space-3);
}

.card {
  display: flex;
  flex-direction: column;
  padding: var(--space-3);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-sm);
  transition:
    box-shadow var(--duration-base) var(--easing-standard),
    border-color var(--duration-base) var(--easing-standard);
}

.card:hover {
  box-shadow: var(--shadow-md);
  border-color: var(--color-primary-border);
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.badge {
  width: 38px;
  height: 38px;
  border-radius: var(--radius-md);
  display: grid;
  place-items: center;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary-border);
}

.badge :deep(.ic) {
  width: 20px;
  height: 20px;
}

/* 优先级标签：用语义色文字 + 文字内容，不只靠颜色 */
.prio {
  font-size: var(--text-xs);
  letter-spacing: 0;
  padding: 0 var(--space-2);
  border-radius: var(--radius-sm);
}

.prio.p0 {
  color: var(--state-success-fg);
  background: var(--state-success-bg);
}

.prio.p1 {
  color: var(--state-warning-fg);
  background: var(--state-warning-bg);
}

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

.card-foot small {
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.foot {
  margin-top: var(--space-4);
  text-align: center;
  font-size: var(--text-xs);
  color: var(--color-muted);
}

/* ===== 断点：平板 640–1024 ===== */
@media (min-width: 640px) and (max-width: 1024px) {
  .console {
    grid-template-columns: 200px minmax(0, 1fr);
  }

  .main {
    padding: var(--space-3) var(--space-4);
  }
}

/* ===== 断点：手机 < 640（导航收进抽屉，禁止横向滚动） ===== */
@media (max-width: 639px) {
  .console {
    grid-template-columns: minmax(0, 1fr);
  }

  .nav-toggle {
    display: grid;
  }

  .nav-mask {
    display: block;
    position: fixed;
    inset: 0;
    z-index: var(--z-sticky);
    background: rgba(16, 24, 40, 0.36);
  }

  .side {
    position: fixed;
    top: 0;
    left: 0;
    bottom: 0;
    width: min(78vw, 280px);
    z-index: calc(var(--z-sticky) + 1);
    transform: translateX(-100%);
    transition: transform var(--duration-base) var(--easing-standard);
    overflow-y: auto;
  }

  .side.is-open {
    transform: translateX(0);
  }

  .main {
    padding: calc(var(--hit-target) + var(--space-2)) var(--space-3) var(--space-4);
  }

  .topbar {
    flex-direction: column;
    align-items: stretch;
  }

  .top-right {
    justify-content: flex-start;
  }
}
</style>
