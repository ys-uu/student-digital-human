import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { useConsoleGroup } from './useConsoleGroup'

// 从收藏夹或新标签页进入详情时，没有可退回的站内历史。
const parents = {
  'student-homework-detail': 'student-homework',
  'student-exam-paper': 'student-exam-papers',
  'teacher-homework-submissions': 'teacher-homework',
  'teacher-custom-course-detail': 'teacher-custom-courses',
  'teacher-enrollment': 'teacher-custom-courses',
  'student-course-detail': 'student-enrollment',
  'student-plan-detail': 'student-plans',
  'student-plan-create': 'student-plans',
  'kb-detail': 'kb-list'
}

export function useBackTarget(props = {}) {
  const route = useRoute()
  const router = useRouter()
  const user = useUserStore()
  const { groups, activeKey } = useConsoleGroup()

  function allowed(page) {
    const { roles, permissions, public: isPublic } = page.meta
    return page.matched.length && !isPublic && !page.matched.some(record => record.redirect)
      && (!roles || user.hasRole(roles))
      && (!permissions || permissions.some(code => user.hasPermission(code)))
  }

  // Vue Router 的 back 指向上一条站内记录，刷新后仍保留；不把登录页当作上级。
  const previous = computed(() => {
    const state = router.options.history.state
    if (state?.current !== route.fullPath) return null
    const back = state.back
    if (typeof back !== 'string' || !back.startsWith('/') || back.startsWith('//')) return null
    const page = router.resolve(back)
    return page.path !== route.path && allowed(page) ? page.fullPath : null
  })

  const target = computed(() => {
    if (previous.value) return previous.value
    const group = activeKey.value
    const parent = parents[route.name]
    if (parent) {
      const page = { name: parent, query: { group } }
      if (allowed(router.resolve(page))) return page
    }
    if (props.to) {
      const page = router.resolve(props.to)
      if (!['teacher', 'admin', 'student'].includes(page.name) && allowed(page)) return props.to
    }
    const requested = groups.value.find(item => item.key === route.query.group)
    const fallback = user.roleName === 'student' ? 'guide' : user.roleName === 'teacher' ? 'kb' : 'course'
    return {
      name: user.roleName === 'student' ? 'student' : 'admin',
      query: { group: requested?.key || (group === 'my-courses' ? fallback : group) }
    }
  })

  function goBack(event) {
    if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
    event.preventDefault()
    if (previous.value) router.back()
    else router.replace(target.value)
  }
  const href = computed(() => router.resolve(target.value).href)
  return { target, href, goBack }
}
