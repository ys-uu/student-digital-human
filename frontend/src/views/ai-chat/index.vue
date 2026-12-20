<!--
  /ai-chat 独立路由的壳层。
  真正的对话实现在 components/AiChatPanel.vue，同一份组件也被
  工作台的「数字人陪伴」分组直接内嵌渲染（见 RoleConsole.vue）。
  保留这个路由是为了让教师/管理员等没有该分组角色的入口仍可直接访问。
-->
<template>
  <AiChatPanel class="ai-chat-standalone" />
</template>

<script setup>
import AiChatPanel from '@/components/AiChatPanel.vue'
</script>

<style scoped>
/* 独立页：撑满视口高度（内嵌时高度由父容器决定，不走这条） */
.ai-chat-standalone {
  height: calc(100vh - 100px);
}
</style>