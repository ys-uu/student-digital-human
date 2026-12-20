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
          <Icon :name="g.icon" aria-hidden="true" />
          <span>{{ g.title }}</span>
          <em v-if="g.key === 'chat' && unreadCount > 0" class="card-badge unread" :aria-label="unreadCount + ' 条未读'">
            {{ unreadCount > 99 ? '99+' : unreadCount }}
          </em>
        </button>
      </nav>

      <div class="side-bottom">
        <AccountEntry :role="role" :label="meta.label" :group="activeKey" />
      </div>
    </aside>

    <div ref="content" class="workspace-content" :class="{ 'inner-page': !home }">
      <RouterView />
    </div>
    <ThemeSwitcher />
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { usePrivateSocket } from '@/composables/usePrivateSocket'
import { applyTheme, currentTheme } from '@/config/themes'
import { useConsoleGroup } from '@/composables/useConsoleGroup'
import AccountEntry from './AccountEntry.vue'
import Icon from './Icon.vue'
import ThemeSwitcher from './ThemeSwitcher.vue'

const route = useRoute()
const router = useRouter()
const user = useUserStore()
const role = computed(() => user.roleName)
const { meta, groups, activeKey } = useConsoleGroup()
const { unreadCount } = usePrivateSocket()
const navOpen = ref(false)
const content = ref(null)
const home = computed(() => route.name === 'student' || route.name === 'admin')
applyTheme(currentTheme())

watch(() => route.fullPath, () => { navOpen.value = false })
watch(() => route.path, () => content.value?.scrollTo(0, 0), { flush: 'post' })

function selectGroup(group) {
  navOpen.value = false
  const target = { name: role.value === 'student' ? 'student' : 'admin', query: { group } }
  if (home.value) router.replace(target)
  else router.push(target)
}
</script>

<style scoped>
.console {
  display: grid;
  grid-template-columns: 240px minmax(0, 1fr);
  /* 整屏固定：内容在内部滚动，浏览器窗口本身不出现滚动条 */
  height: 100vh;
  overflow: hidden;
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
  height: 100vh;
  overflow-y: auto;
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
  font-size: var(--text-heading-sm);
  color: var(--color-on-primary);
  background: var(--color-primary);
}

.brand-txt {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.brand-txt strong {
  font-size: var(--text-heading-sm);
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
  text-decoration: none;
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

.nav-item .unread { margin-left: auto; }

.side-bottom {
  margin-top: auto;
  flex: none;
  display: grid;
  gap: var(--space-2);
  padding-top: var(--space-3);
  border-top: 1px solid var(--color-border);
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


.workspace-content {
  min-width: 0;
  height: 100vh;
  overflow: auto;
}
.inner-page > :deep(:is(.card-page, .hw-workspace, .enrollment-workspace)) {
  background: transparent;
}
@media (min-width: 640px) and (max-width: 1024px) {
  .console { grid-template-columns: 200px minmax(0, 1fr); }
}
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

  .inner-page { padding-top: calc(var(--hit-target) + var(--space-2)); }
  .inner-page > :deep(*) { max-width: 100%; }
}
</style>
