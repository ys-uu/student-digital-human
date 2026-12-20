<template>
  <div class="feed">
    <div v-if="!events.length" class="empty">暂无实时动态</div>
    <transition-group v-else name="slide" tag="ul" class="feed-list">
      <li v-for="(item, index) in events" :key="`${item.type}-${item.time}-${index}`">
        <span class="dot" :class="item.type"></span>
        <span class="name">{{ item.userName }}</span>
        <span class="content">{{ item.content }}</span>
        <span class="time">{{ item.time }}</span>
      </li>
    </transition-group>
  </div>
</template>

<script setup>
defineProps({
  events: { type: Array, default: () => [] }
})
</script>

<style scoped>
.feed {
  height: 100%;
  overflow: hidden;
}

.feed-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.feed-list li {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--text-sm);
  line-height: 20px;
  color: var(--color-text);
  white-space: nowrap;
  overflow: hidden;
}

.dot {
  flex: none;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--color-info);
}

.dot.user {
  background: var(--color-success);
}

.dot.course {
  background: var(--color-info);
}

.dot.class {
  background: var(--color-warning);
}

.dot.join {
  background: #a78bfa;
}

.name {
  flex: none;
  color: var(--color-text-strong);
  font-weight: 500;
}

.content {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--color-muted);
}

.time {
  flex: none;
  font-size: var(--text-xs);
  color: var(--color-text-secondary);
  font-variant-numeric: tabular-nums;
}

.empty {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
}

.slide-enter-active {
  transition: all 0.3s ease;
}

.slide-enter-from {
  opacity: 0;
  transform: translateY(-8px);
}
</style>
