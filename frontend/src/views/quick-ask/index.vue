<template>
  <div class="quick-ask-page">
    <div class="qa-inner">
      <!-- 返回数字人陪伴：§7 内页必须能回到上级 -->
      <RouterLink class="es-back" :to="backTarget">
        <span aria-hidden="true">←</span>返回数字人陪伴
      </RouterLink>

      <!-- 头部：数字人问候 -->
      <header class="qa-hero">
        <div class="ava-wrap">
          <div class="ava">
            <img v-if="avatarImage" :src="avatarImage" alt="数字人" />
            <el-icon v-else :size="30"><Star /></el-icon>
          </div>
          <span class="ava-badge">{{ avatar.configName || '学习伙伴' }}</span>
        </div>
        <h1>今天想学点什么？</h1>
        <p class="qa-sub">{{ greeting }}</p>
      </header>

      <!-- 分类推荐问题 -->
      <section v-for="group in questionGroups" :key="group.key" class="qa-group">
        <div class="group-head">
          <span class="group-icon" :style="{ background: group.tint }">
            <el-icon :size="15"><component :is="group.icon" /></el-icon>
          </span>
          <span class="group-title">{{ group.title }}</span>
        </div>
        <div class="group-cards">
          <button
            v-for="q in group.items"
            :key="q"
            class="q-card"
            :disabled="launching"
            @click="launch(q)"
          >
            <span class="q-text">{{ q }}</span>
            <el-icon class="q-arrow" :size="14"><ArrowRight /></el-icon>
          </button>
        </div>
      </section>

      <!-- 自由输入 -->
      <section class="qa-free">
        <div class="free-head">或者直接输入你的问题</div>
        <div class="free-box">
          <el-input
            v-model="customQuestion"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            resize="none"
            placeholder="例如：although 和 but 能一起用吗？"
            @keydown.enter.exact.prevent="launch(customQuestion)"
          />
          <div class="free-actions">
            <span class="free-tip">Enter 发送，Shift + Enter 换行</span>
            <el-button
              type="primary"
              :loading="launching"
              :disabled="!customQuestion.trim()"
              @click="launch(customQuestion)"
            >开始提问</el-button>
          </div>
        </div>
      </section>

      <!-- 底部提示 -->
      <p class="qa-foot">
        <el-icon :size="13"><InfoFilled /></el-icon>
        点击任意问题会自动创建对话并立即作答，之后可在「数字人对话」里继续追问
      </p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Star, ArrowRight, InfoFilled,
  Reading, EditPen, Trophy, Compass
} from '@element-plus/icons-vue'
import { createSession, getAvatarConfig, listCourses, getCourseKb } from '@/api/aiChatApi'
import { withAction } from '@/utils/trace'
import { backToConsole } from '@/utils/consoleNav'
import qAvatarDefault from '@/assets/avatar/digital-human-q.png'

const router = useRouter()
const route = useRoute()

// 返回数字人陪伴：带回来源分组
const backTarget = computed(() => backToConsole({ role: 'student', route }))

const avatar = ref({})
const greeting = ref('我是你的学习伙伴，选一个问题我马上帮你解答。')
const courses = ref([])
const launching = ref(false)
const customQuestion = ref('')

/** 常用问题分组：覆盖预习、答疑、复习三类高频场景 */
const questionGroups = [
  {
    key: 'concept',
    title: '概念理解',
    icon: Reading,
    tint: '#eaf2ff',
    items: [
      '帮我解释一下这个概念的意思',
      '这个知识点有什么常见误区？',
      '能举一个具体的例子吗？'
    ]
  },
  {
    key: 'practice',
    title: '解题思路',
    icon: EditPen,
    tint: '#e6f7f1',
    items: [
      '帮我讲讲这道题的解题思路',
      '这类题有什么通用方法？',
      '我哪里做错了，怎么改？'
    ]
  },
  {
    key: 'review',
    title: '复习规划',
    icon: Trophy,
    tint: '#fff5e6',
    items: [
      '帮我制定一个复习计划',
      '这个考点一般怎么考？',
      '帮我梳理一下重点难点'
    ]
  }
]

const hasCourse = computed(() => courses.value.length > 0)

/** 数字人形象图：优先后端配置，否则用内置 Q 版形象 */
const avatarImage = computed(() => {
  const url = avatar.value.avatarImageUrl
  if (url && String(url).trim()) return String(url).trim()
  return qAvatarDefault
})

/**
 * 查询课程对应的知识库 ID。
 * 课程 id 与知识库 id 是两套独立编号，必须向服务端查询，不能假设二者相等。
 */
async function resolveKbId(course) {
  if (!course) return undefined
  try {
    const res = await getCourseKb(course.id)
    if (res && res.code === 200) {
      return res.data?.kbId || undefined
    }
  } catch (e) {
    console.warn('[quick-ask] 课程知识库查询失败', e)
  }
  return undefined
}

async function loadMeta() {
  try {
    const data = await getAvatarConfig()
    if (data && typeof data === 'object') {
      avatar.value = data
      if (data.greeting) greeting.value = data.greeting
    }
  } catch (e) {
    console.warn('[quick-ask] 形象配置加载失败', e)
  }
  try {
    const list = await listCourses()
    courses.value = Array.isArray(list) ? list : list?.list || []
  } catch (e) {
    console.warn('[quick-ask] 课程列表加载失败', e)
    courses.value = []
  }
}

/**
 * 一键发起：建会话 → 跳转对话页并自动发送。
 * 通过 query 传递首问，避免在对话页额外维护"自动发送"状态。
 */
async function launch(question) {
  const q = String(question || '').trim()
  if (!q || launching.value) return

  launching.value = true
  try {
    const course = courses.value[0]
    // 先解析知识库 ID，再放进请求体（箭头函数内部不能用 await）
    const kbId = await resolveKbId(course)
    const res = await withAction(() =>
      createSession({
        courseId: course?.id,
        kbId,
        sceneType: 3,
        title: q.slice(0, 20)
      })
    )
    if (res.code !== 200) throw new Error(res.msg || '创建对话失败')

    const sessionId = res.data?.sessionId
    if (!sessionId) throw new Error('创建对话失败：未返回会话 ID')

    router.push({
      path: '/ai-chat',
      // 带上来源分组，AI 答疑页的「返回」才能回到「数字人陪伴 / 课程智能导学」而不是默认组
      query: { sessionId: String(sessionId), ask: q, ...(route.query.group ? { group: String(route.query.group) } : {}) }
    })
  } catch (e) {
    ElMessage.error(e.message || '发起提问失败')
  } finally {
    launching.value = false
  }
}

onMounted(loadMeta)
</script>

<style scoped>
.quick-ask-page {
  min-height: 100%;
  padding: 28px 20px 40px;
  background: linear-gradient(180deg, #f7f9ff 0%, #fbfcff 240px, #ffffff 100%);
}
.qa-inner {
  max-width: 880px;
  margin: 0 auto;
}

/* 头部 */
.qa-hero {
  text-align: center;
  margin-bottom: 30px;
}
.ava-wrap {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}
.ava {
  width: 66px;
  height: 66px;
  border-radius: 50%;
  background: linear-gradient(135deg, #eaefff, #f4f1ff);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #6a8dff;
  overflow: hidden;
  box-shadow: 0 6px 18px rgba(106, 141, 255, 0.16);
}
.ava img { width: 100%; height: 100%; object-fit: cover; }
.ava-badge {
  font-size: 12px;
  color: #8a90a2;
  background: #fff;
  padding: 2px 10px;
  border-radius: 10px;
  border: 1px solid #eef0f6;
}
.qa-hero h1 {
  font-size: 24px;
  font-weight: 650;
  color: #2b2f3a;
  margin: 0 0 8px;
}
.qa-sub {
  font-size: 13.5px;
  color: #8a90a2;
  margin: 0;
}

/* 分组 */
.qa-group { margin-bottom: 24px; }
.group-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.group-icon {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #5b6b8c;
}
.group-title {
  font-size: 14px;
  font-weight: 600;
  color: #3c4152;
}
.group-cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(248px, 1fr));
  gap: 10px;
}
.q-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 16px;
  background: #fff;
  border: 1px solid #eef0f6;
  border-radius: 12px;
  cursor: pointer;
  text-align: left;
  transition: all 0.18s ease;
  font-size: 13.5px;
  color: #3c4152;
  font-family: inherit;
}
.q-card:hover:not(:disabled) {
  border-color: #b9caf5;
  box-shadow: 0 6px 18px rgba(106, 141, 255, 0.12);
  transform: translateY(-1px);
}
.q-card:disabled { opacity: 0.6; cursor: not-allowed; }
.q-text { flex: 1; line-height: 1.5; }
.q-arrow { color: #b4bbcc; flex-shrink: 0; }
.q-card:hover:not(:disabled) .q-arrow { color: #6a8dff; }

/* 自由输入 */
.qa-free {
  margin-top: 8px;
  padding: 18px;
  background: #fff;
  border: 1px solid #eef0f6;
  border-radius: 14px;
}
.free-head {
  font-size: 13px;
  color: #8a90a2;
  margin-bottom: 10px;
}
.free-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
}
.free-tip { font-size: 12px; color: #b4bbcc; }

/* 底部 */
.qa-foot {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  margin-top: 20px;
  font-size: 12px;
  color: #b4bbcc;
}
</style>