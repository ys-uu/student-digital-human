/**
 * 返回目标的统一解析。
 *
 * 背景：《前端页面规范》§7 要求「每个内页都要能回到上级，不做死胡同页」，
 * 且「返回文案与上级页面标题同名」「顶层分组与 ?group= 同步」。
 * 之前 29 个页面里 23 个是手写 <RouterLink class="es-back" :to="/写死的路径">，
 * 路径和文案散落各处，改路由就得逐个页面改，还容易丢 group。
 *
 * 这里把四种来源收敛成一个解析器，优先级从高到低：
 *   ① 显式传入的 to                —— 弹窗、跨层跳转等特殊场景
 *   ② 路由 meta.back.parent        —— 路由表集中声明，页面零配置（推荐）
 *   ③ 按 role 回落工作台           —— 无上级配置时的兜底，走 consoleNav 保证 group 不丢
 *   都拿不到就返回 null，由 BackLink 决定不渲染（宁可没有，也不做死链）。
 *
 * 文案规则：
 *   ① 显式 text
 *   ② 上级路由的 meta.title（保证与导航项同名）
 *   ③ meta.back.label
 *   ④ 角色对应的「学生工作台 / 教师工作台 / 管理后台」
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { backToConsole, CONSOLE_HOME } from '@/utils/consoleNav'

/** 角色 → 工作台名称，用于兜底文案 */
const ROLE_HOME_LABEL = {
  student: '学生工作台',
  teacher: '教师工作台',
  admin: '管理后台'
}

export function useBackTarget(props = {}) {
  const route = useRoute()
  const router = useRouter()

  const backMeta = computed(() => route.meta?.back || null)

  const target = computed(() => {
    // ① 显式指定
    if (props.to) return props.to

    // ② 路由表声明
    const parent = backMeta.value?.parent
    if (parent) {
      if (!router.hasRoute(parent)) {
        // 路由名写错时给出明确提示，避免线上出现死链却没人发现
        if (import.meta.env.DEV) {
          console.warn(`[BackLink] meta.back.parent="${parent}" 在路由表中不存在，已跳过渲染`)
        }
        return null
      }
      // §7：顶层分组与 ?group= 同步，返回时把当前 query 带回去
      return { name: parent, query: route.query }
    }

    // ③ 按角色回落工作台（consoleNav 内部会做 group 白名单校验）
    if (props.role) return backToConsole({ role: props.role, route })

    return null
  })

  const labelText = computed(() => {
    // ① 显式文案
    if (props.text) return props.text

    // ② 上级路由的 title，保证「标题与导航项同名」
    const parent = backMeta.value?.parent
    if (parent && router.hasRoute(parent)) {
      const parentTitle = router.getRoutes().find((r) => r.name === parent)?.meta?.title
      if (parentTitle) return parentTitle
      if (backMeta.value?.label) return backMeta.value.label
    }

    // ③ 角色兜底
    if (props.role) return ROLE_HOME_LABEL[props.role] || '上一级'

    return '上一级'
  })

  return { target, labelText }
}

export { ROLE_HOME_LABEL, CONSOLE_HOME }