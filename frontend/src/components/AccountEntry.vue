<template>
  <div class="account">
    <template v-if="admin">
      <div class="identity">
        <AccountAvatar :size="34" />
        <span class="details"><strong>{{ name }}</strong><small>{{ label }}</small></span>
      </div>
      <LogoutButton compact />
    </template>
    <el-popover v-else ref="menu" placement="right-end" trigger="click" :width="190"
      :show-arrow="false" :persistent="false" :popper-style="{ padding: '6px' }">
      <template #reference>
        <button type="button" class="identity" :aria-label="name + '，账号菜单'" @keydown.esc="menu?.hide()">
          <AccountAvatar :size="34" />
          <span class="details"><strong>{{ name }}</strong><small>{{ label }}</small></span>
          <span aria-hidden="true">›</span>
        </button>
      </template>
      <div class="account-actions" @keydown.esc="menu?.hide()">
        <RouterLink :to="{ name: 'profile', query: { group } }" @click="menu?.hide()">个人中心</RouterLink>
        <LogoutButton compact />
      </div>
    </el-popover>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useUserStore } from '@/stores/user'
import AccountAvatar from '@/components/AccountAvatar.vue'
import LogoutButton from './LogoutButton.vue'

const props = defineProps({ role: String, label: String, group: String })
const user = useUserStore()
const menu = ref(null)
const admin = computed(() => props.role === 'admin')
const name = computed(() => String(user.userInfo?.realName || user.userInfo?.nickname || user.userInfo?.username || props.label))
</script>

<style scoped>
.account {
  display: flex; align-items: center; flex-wrap: wrap; background: var(--color-surface-2);
  border: 1px solid var(--color-border); border-radius: var(--radius-md);
}
.identity {
  display: flex; align-items: center; flex: 1 1 116px; min-width: 0; gap: 9px;
  color: var(--color-text); text-decoration: none; padding: 10px;
}
button.identity {
  border: 0; background: transparent; font: inherit; text-align: left;
  cursor: pointer; border-radius: inherit; width: 100%;
}
.account-actions { display: grid; gap: 2px; }
.account-actions a, .account-actions :deep(.el-button) {
  display: flex; align-items: center; justify-content: flex-start;
  padding: 0 14px; height: 40px; width: 100%; font-size: var(--text-sm);
  border-radius: var(--radius-sm); text-decoration: none;
}
.account-actions a { color: var(--color-text); }
button.identity:hover, .account-actions a:hover { color: var(--color-primary); background: var(--color-primary-soft); }

.details { min-width: 0; flex: 1; display: grid; gap: 4px; }
strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
small { color: var(--color-muted); font-size: var(--text-xs); }
.account :deep(.el-button) { margin-left: auto; padding-inline: 6px; font-size: var(--text-xs); }
</style>
