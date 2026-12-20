<template>
  <main class="rank-demo">
    <BackLink page-title="千万级关键词结果任意跳页" />
    <header class="demo-header">
      <div>
        <p class="eyebrow">独立演示数据 · 不影响课程搜索</p>
        <h1>千万级关键词结果任意跳页</h1>
      </div>
      <el-tag type="warning" effect="plain">固定演示查询</el-tag>
    </header>

    <el-alert type="info" :closable="false" show-icon>
      <template #title>
        关键词固定为 <code>fulltext search</code>；结果按 <code>ordinal asc, id asc</code> 排名。
        仅演示该固定结果集，不支持任意关键词排名跳转。
      </template>
    </el-alert>
    <p class="isolation-note">
      数据来自专用 Elasticsearch 演示索引和离线排名快照；不会读写 MySQL 或现有课程索引，且不替换课程搜索 API。
    </p>

    <section class="search-panel" aria-label="排名演示搜索">
      <el-input v-model="keyword" maxlength="80" aria-label="演示关键词"
        placeholder="输入固定演示关键词：fulltext search" @keyup.enter="searchPage(1)" />
      <el-button type="primary" :loading="loading" @click="searchPage(1)">搜索</el-button>
    </section>

    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" />

    <template v-if="pageData">
      <section class="result-summary" aria-live="polite">
        <div><strong>{{ pageData.total.toLocaleString() }}</strong><span>条固定关键词结果</span></div>
        <div><strong>{{ pageData.totalPages.toLocaleString() }}</strong><span>页 · 每页 {{ pageData.size }} 条</span></div>
        <div><strong>第 {{ pageData.page.toLocaleString() }} 页</strong><span>排名 {{ firstRank.toLocaleString() }}–{{ lastRank.toLocaleString() }}</span></div>
      </section>

      <section class="jump-panel" aria-label="跳转到页码">
        <label for="rank-demo-page">跳转到页码</label>
        <el-input id="rank-demo-page" v-model="pageInput" type="number" min="1"
          :max="Math.max(pageData.totalPages, 1)" aria-label="目标页码" @keyup.enter="searchPage()" />
        <el-button :loading="loading" :disabled="pageData.totalPages === 0" @click="searchPage()">跳转</el-button>
        <span>共 {{ pageData.totalPages.toLocaleString() }} 页</span>
      </section>

      <el-table v-if="pageData.records.length" :data="pageData.records" row-key="rank" stripe>
        <el-table-column prop="rank" label="结果排名" width="145">
          <template #default="scope">{{ scope.row.rank.toLocaleString() }}</template>
        </el-table-column>
        <el-table-column prop="sourceId" label="演示记录 ID" width="180" />
        <el-table-column prop="ordinal" label="源序号" width="150">
          <template #default="scope">{{ scope.row.ordinal.toLocaleString() }}</template>
        </el-table-column>
        <el-table-column prop="content" label="匹配内容" min-width="300" />
      </el-table>
      <el-empty v-else description="固定关键词结果集为空" />
    </template>
  </main>
</template>

<script setup>
import BackLink from '@/components/BackLink.vue'
import { computed, ref } from 'vue'
import { searchKeywordRankDemo } from '@/api/v1/courses'

const keyword = ref('fulltext search')
const pageInput = ref('1')
const pageData = ref(null)
const loading = ref(false)
const error = ref('')
const firstRank = computed(() => pageData.value?.records[0]?.rank ?? 0)
const lastRank = computed(() => pageData.value?.records.at(-1)?.rank ?? 0)

async function searchPage(target = Number(pageInput.value)) {
  if (!Number.isSafeInteger(target) || target < 1) {
    error.value = '请输入大于 0 的有效页码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    pageData.value = await searchKeywordRankDemo(keyword.value, target, 10)
    pageInput.value = String(pageData.value.page)
  } catch (requestError) {
    pageData.value = null
    error.value = requestError.response?.data?.msg || requestError.message || '演示搜索失败'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.rank-demo {
  display: grid;
  gap: var(--space-4);
  max-width: 1180px;
  margin: 32px auto;
  padding: 0 24px var(--space-6);
}

.demo-header,
.search-panel,
.jump-panel,
.result-summary {
  display: flex;
  align-items: center;
  gap: 16px;
}

.demo-header,
.result-summary {
  justify-content: space-between;
}

.eyebrow {
  margin: 0 0 var(--space-2);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
}

h1 {
  margin: 0;
  color: #172554;
  font-size: clamp(24px, 4vw, 34px);
}

.isolation-note {
  margin: calc(-1 * var(--space-2)) 0 0;
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
}

.search-panel .el-input {
  max-width: 480px;
}

.result-summary {
  justify-content: flex-start;
  flex-wrap: wrap;
  padding: var(--space-4) var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: 8px;
  background: var(--color-surface-2);
}

.result-summary div {
  display: grid;
  gap: 4px;
  min-width: 190px;
}

.result-summary strong {
  color: #1d4ed8;
  font-size: 20px;
}

.result-summary span,
.jump-panel > span {
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
}

.jump-panel .el-input {
  width: 180px;
}

@media (max-width: 640px) {
  .rank-demo {
    margin-top: var(--space-4);
    padding: 0 var(--space-3) var(--space-5);
  }

  .demo-header,
  .search-panel,
  .jump-panel {
    align-items: stretch;
    flex-wrap: wrap;
  }

  .jump-panel .el-input {
    width: 100%;
  }
}
</style>
