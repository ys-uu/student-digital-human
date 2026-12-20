<template>
  <div class="guide-page">
    <header class="page-header">
      <div>
        <h2>{{ detail.courseName || '课程详情' }}</h2>
        <p class="hint" v-if="detail.courseId">
          {{ detail.academicTerm || '—' }} · 任课教师 {{ detail.teacherName || '—' }}
          <template v-if="detail.className">· 班级 {{ detail.className }}</template>
        </p>
      </div>
      <div class="header-actions">
        <el-button @click="router.push(backTarget)">返回</el-button>
        <el-button
          type="primary"
          :disabled="!detail.courseId"
          @click="router.push(`/student/plans/create?courseId=${detail.courseId}`)"
        >
          为此课创建学习计划
        </el-button>
      </div>
    </header>

    <el-alert
      v-if="membership.classId !== undefined"
      :title="membership.joined ? '你已在该课程的开课班级中' : '你尚未加入该课程的开课班级'"
      :type="membership.joined ? 'success' : 'info'"
      :closable="false"
      class="membership-banner"
      show-icon
    />

    <el-row :gutter="16" class="stats-row">
      <el-col :span="6" v-for="s in stats" :key="s.label">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value">{{ s.value }}</div>
          <div class="stat-label">{{ s.label }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :span="10">
        <el-card shadow="never">
          <template #header><b>章节树</b></template>
          <el-empty v-if="!tree.length" description="暂无章节" :image-size="80" />
          <el-tree
            v-else
            :data="tree"
            node-key="id"
            :props="{ label: 'chapterName', children: 'children' }"
            default-expand-all
            highlight-current
            @node-click="onChapterClick"
          >
            <template #default="{ data }">
              <span>{{ data.chapterName }}</span>
              <el-tag v-if="data.suggestMinutes" size="small" type="info" class="chapter-minutes">
                建议 {{ data.suggestMinutes }} 分钟
              </el-tag>
            </template>
          </el-tree>
        </el-card>
      </el-col>

      <el-col :span="14">
        <el-card shadow="never">
          <template #header>
            <div class="kp-header">
              <b>{{ activeChapterId ? '该章节知识点' : '全部知识点' }}</b>
              <el-button v-if="activeChapterId" link size="small" @click="activeChapterId = null; loadKnowledgePoints()">
                查看全部
              </el-button>
            </div>
          </template>
          <el-empty v-if="!knowledgePoints.length" description="暂无知识点" :image-size="80" />
          <div v-else class="kp-list">
            <div v-for="kp in knowledgePoints" :key="kp.id" class="kp-item">
              <div class="kp-name">{{ kp.kpName }}</div>
              <div class="kp-tags">
                <el-tag v-if="kp.isKey" size="small" type="danger">重点</el-tag>
                <el-tag v-if="kp.isHard" size="small" type="warning">难点</el-tag>
                <el-tag v-if="kp.isExamPoint" size="small" type="success">考点</el-tag>
                <el-tag v-if="kp.isErrorProne" size="small" type="info">易错</el-tag>
                <el-tag v-if="kp.importance != null" size="small" effect="plain">重要度 {{ kp.importance }}</el-tag>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCourseDetail, listChapters, listKnowledgePoints, getCourseMembership } from '@/api/v1/courseGuide'
import { backToConsole } from '@/utils/consoleNav'

const route = useRoute()
const router = useRouter()
// 「返回」回到来源工作台分组（课程智能导学），没有 group 时回工作台首页
const backTarget = computed(() => backToConsole({ role: 'student', route }))
const courseId = Number(route.params.courseId)

const detail = reactive({})
const tree = ref([])
const knowledgePoints = ref([])
const activeChapterId = ref(null)
const membership = reactive({})

const stats = computed(() => [
  { label: '章节数', value: detail.chapterCount ?? 0 },
  { label: '知识点数', value: detail.knowledgePointCount ?? 0 },
  { label: '重点数', value: detail.keyPointCount ?? 0 },
  { label: '考点数', value: detail.examPointCount ?? 0 }
])

async function loadDetail() {
  try {
    const res = await getCourseDetail(courseId)
    if (res.code === 200) {
      Object.assign(detail, res.data || {})
    } else {
      ElMessage.error(res.msg || '加载课程详情失败')
    }
  } catch (e) {
    ElMessage.error('加载课程详情失败：' + (e.response?.data?.msg || e.message))
  }
}

async function loadChapters() {
  try {
    const res = await listChapters(courseId)
    if (res.code === 200) {
      tree.value = res.data || []
    }
  } catch (e) {
    ElMessage.error('加载章节失败：' + (e.response?.data?.msg || e.message))
  }
}

async function loadKnowledgePoints() {
  try {
    const res = await listKnowledgePoints(courseId, activeChapterId.value)
    if (res.code === 200) {
      knowledgePoints.value = res.data || []
    }
  } catch (e) {
    ElMessage.error('加载知识点失败：' + (e.response?.data?.msg || e.message))
  }
}

async function loadMembership() {
  try {
    const res = await getCourseMembership(courseId)
    if (res.code === 200) {
      Object.assign(membership, res.data || {})
    }
  } catch (e) {
    // 归属查询失败不阻塞详情展示
  }
}

function onChapterClick(data) {
  activeChapterId.value = data.id
  loadKnowledgePoints()
}

onMounted(() => {
  loadDetail()
  loadChapters()
  loadKnowledgePoints()
  loadMembership()
})
</script>

<style scoped>
.guide-page {
  padding: var(--space-4) 24px 32px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}
.page-header h2 {
  margin: 0 0 var(--space-2);
  font-size: 20px;
}
.hint {
  margin: 0;
  color: var(--color-muted);
  font-size: var(--text-sm);
}
.header-actions {
  display: flex;
  gap: 8px;
}
.membership-banner {
  margin-bottom: 16px;
}
.stats-row {
  margin-bottom: 16px;
}
.stat-card {
  text-align: center;
}
.stat-value {
  font-size: 26px;
  font-weight: 600;
  color: var(--color-primary);
}
.stat-label {
  margin-top: 4px;
  font-size: var(--text-sm);
  color: var(--color-muted);
}
.kp-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.kp-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.kp-item {
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-surface-3);
  border-radius: 6px;
  background: var(--color-surface-2);
}
.kp-name {
  font-size: 14px;
  font-weight: 500;
  margin-bottom: var(--space-2);
}
.kp-tags {
  display: flex;
  gap: var(--space-2);
  flex-wrap: wrap;
}
.chapter-minutes {
  margin-left: 8px;
}
</style>
