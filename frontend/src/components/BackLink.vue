<template>
  <div class="page-navigation">
    <nav class="es-breadcrumb" aria-label="面包屑导航">
      <RouterLink class="es-breadcrumb__link" :to="workspace" @click="onLocalBack?.()">{{ current.title }}</RouterLink>
      <template v-for="(item, index) in trail" :key="index">
        <span class="es-breadcrumb__sep" aria-hidden="true">/</span>
        <RouterLink v-if="item.to" class="es-breadcrumb__link" :to="item.to">{{ item.text }}</RouterLink>
        <span v-else class="es-breadcrumb__text" :aria-current="index === trail.length - 1 ? 'page' : undefined">{{ item.text }}</span>
      </template>
    </nav>
    <a :href="onLocalBack ? router.resolve(workspace).href : href" class="es-back" :class="{ 'es-back--sm': size === 'sm' }" @click="handleBack">
      <span class="es-back__arrow" aria-hidden="true">←</span>{{ text }}
    </a>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useConsoleGroup } from '@/composables/useConsoleGroup'
import { useUserStore } from '@/stores/user'
import { useBackTarget } from '@/composables/useBackTarget'

const props = defineProps({
  pageTitle: { type: String, required: true },
  breadcrumb: { type: Array, default: () => [] },
  onLocalBack: Function,
  // 无站内历史时可指定特殊的返回地址，例如带会话编号的对话页面。
  to: { type: [String, Object], default: null },
  text: { type: String, default: '返回' },
  size: { type: String, default: 'md' }
})
const { href, goBack } = useBackTarget(props)
const router = useRouter()
const user = useUserStore()
const { current } = useConsoleGroup()
const workspace = computed(() => ({
  name: user.roleName === 'student' ? 'student' : 'admin',
  query: { group: current.value.key }
}))
const trail = computed(() => props.breadcrumb.length ? props.breadcrumb : [{ text: props.pageTitle }])

function handleBack(event) {
  if (!props.onLocalBack) return goBack(event)
  event.preventDefault()
  props.onLocalBack()
}
</script>

<style scoped>
.page-navigation {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-2);
}

.es-breadcrumb {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.es-breadcrumb__link {
  color: var(--color-muted);
  text-decoration: none;
}

.es-breadcrumb__link:hover {
  color: var(--color-primary);
  text-decoration: underline;
}

.es-breadcrumb__text {
  color: var(--color-text-secondary);
}

.es-breadcrumb__text[aria-current='page'] {
  color: var(--color-text-strong);
  font-weight: var(--weight-medium);
}

.es-breadcrumb__sep {
  color: var(--color-placeholder);
}
</style>
