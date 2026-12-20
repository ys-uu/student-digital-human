<!--
  BackLink —— 统一的「返回」入口
  ---------------------------------------------------------------
  《前端页面规范》§7 要求：每个内页都要能回到上级，不做死胡同页。

  全站文案统一为「返回」（箭头 + 返回），不写具体上级名称：
  按钮空间统一、多语言/改名时不用逐个页面改文案。
  目标是哪个由 to / 路由 meta.back / role 决定，文案不随目标变化。

  这是全站唯一的返回入口：PageHeader 与 EnrollmentWorkspace 内部也用它，
  页面里不再手写 <RouterLink class="es-back" to="/写死的路径">。

  用法（优先级从高到低）：
    <BackLink />                                     // 读路由 meta.back.parent
    <BackLink role="student" />                      // 无上级配置时回工作台，带当前 ?group=
    <BackLink :to="{ name: 'student-plans' }" />     // 显式指定

  解析不到目标时不渲染——宁可没有，也不做死链。
-->
<template>
  <RouterLink
    v-if="target"
    :class="['es-back', sizeClass]"
    :to="target"
  >
    <span class="es-back__arrow" aria-hidden="true">←</span>{{ labelText }}
  </RouterLink>
</template>

<script setup>
import { computed } from 'vue'
import { useBackTarget } from '@/composables/useBackTarget'

/** 全站统一的返回文案 */
const DEFAULT_LABEL = '返回'

const props = defineProps({
  /** 显式目标：路由 location 对象或路径字符串。不传则读路由 meta.back */
  to: { type: [String, Object], default: null },
  /** 覆盖文案；默认「返回」，一般不需要传 */
  text: { type: String, default: DEFAULT_LABEL },
  /** 无上级配置时按角色回落工作台：student / teacher / admin */
  role: { type: String, default: '' },
  /** 尺寸：md 用于页面顶部，sm 用于侧栏/卡片内等紧凑处 */
  size: { type: String, default: 'md', validator: (v) => ['sm', 'md'].includes(v) }
})

const { target } = useBackTarget(props)

// 文案固定为「返回」；props.text 仅用于极少数需要区分措辞的场景
const labelText = computed(() => props.text || DEFAULT_LABEL)

const sizeClass = computed(() => (props.size === 'sm' ? 'es-back--sm' : ''))
</script>