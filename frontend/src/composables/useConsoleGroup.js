import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user'
import menus from '@/config/menus'

// 详情页未携带来源分组时，按功能还原侧栏选中项。
const defaults = {
  chat: 'chat', 'ai-chat': 'companion', 'digital-human': 'companion',
  'student-wrong-book': 'homework', 'student-plan-create': 'guide', 'student-plan-detail': 'guide',
  'student-join-class': 'guide', 'admin-dashboard': 'data', 'admin-enrollment': 'course',
  'teacher-quick-homework': 'hw', 'teacher-enrollment': 'kb',
  'student-course-detail': 'guide', 'quick-ask': 'companion'
}

export function useConsoleGroup() {
  const user = useUserStore()
  const route = useRoute()
  const menu = computed(() => menus[user.roleName] || menus.student)
  const groups = computed(() => menu.value.groups)
  const meta = computed(() => menu.value.meta)
  const current = computed(() => {
    const requested = groups.value.find(group => group.key === route.query.group)
    if (requested) return requested
    if (route.name === 'student-plans' && route.query.type) {
      return groups.value.find(group => group.key === 'preview') || groups.value[0]
    }
    const fallback = groups.value.find(group => group.key === defaults[route.name])
    if (fallback) return fallback
    return groups.value.find(group => group.features?.some(feature => {
      const path = feature.path?.split('?')[0]
      return path && (route.path === path || route.path.startsWith(path + '/'))
    })) || groups.value[0]
  })
  const activeKey = computed(() => current.value.key)
  return { meta, groups, current, activeKey }
}
