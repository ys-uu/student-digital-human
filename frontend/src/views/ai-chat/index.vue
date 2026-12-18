<template>
  <div class="ai-chat-page">
    <!-- ============ 左侧：会话列表 + 数字人形象 ============ -->
    <aside class="ai-sidebar">
      <!-- 数字人形象与欢迎语：对应 FR-01 统一入口 -->
      <div class="avatar-card">
        <!-- 有真实形象图时用图，没有则回退到 emoji + 渐变底 -->
        <div class="avatar-face" :class="[`emo-${emotion}`, { 'has-image': avatarImage, [`style-${avatar.avatarStyle || 1}`]: !avatarImage }]">
          <img v-if="avatarImage" :src="avatarImage" :alt="avatar.configName || '学习伙伴'" />
          <span v-else class="avatar-emoji">{{ avatarEmoji }}</span>
        </div>
        <div class="avatar-name">{{ avatar.configName || '学习伙伴' }}</div>
        <div class="avatar-greeting">{{ greetingText }}</div>
      </div>

      <el-button type="primary" class="new-session-btn" :loading="creating" @click="handleCreateSession">
        <el-icon><Plus /></el-icon>
        新建对话
      </el-button>

      <div class="session-list" v-loading="listLoading">
        <div
          v-for="item in sessions"
          :key="item.sessionId"
          class="session-item"
          :class="{ active: String(item.sessionId) === String(currentSessionId) }"
          @click="switchSession(item)"
        >
          <div class="session-title" :title="item.title">{{ item.title || '未命名会话' }}</div>
          <div class="session-meta">
            <span class="scene-tag">{{ sceneLabel(item.sceneType) }}</span>
            <span class="session-time">{{ formatTime(item.lastMessageAt || item.createdAt) }}</span>
          </div>
        </div>
        <el-empty v-if="!listLoading && !sessions.length" description="还没有对话，点上方新建" :image-size="60" />
      </div>
    </aside>

    <!-- ============ 右侧：对话区 ============ -->
    <section class="ai-main">
      <header class="ai-main-header">
        <div class="header-left">
          <h3 class="header-title">{{ currentSession ? currentSession.title : '数字人 AI 答疑' }}</h3>
          <el-tag v-if="currentSession" size="small" effect="plain">
            {{ sceneLabel(currentSession.sceneType) }}
          </el-tag>
          <el-tag v-if="isStreaming" size="small" type="warning" effect="dark">正在回答…</el-tag>
        </div>
        <div class="header-right">
          <el-button
            v-if="isStreaming"
            size="small"
            type="warning"
            plain
            @click="handleStop"
          >停止生成</el-button>
        </div>
      </header>

      <!-- 消息区 -->
      <div ref="scrollRef" class="message-area">
        <!-- 未选中会话时的引导 -->
        <div v-if="!currentSession" class="empty-hint">
          <div class="empty-emoji">🤖</div>
          <p class="empty-title">你好，我是你的学习伙伴</p>
          <p class="empty-desc">选择左侧已有对话，或点击「新建对话」开始提问</p>
          <div class="quick-asks">
            <div
              v-for="q in quickQuestions"
              :key="q"
              class="quick-item"
              @click="handleQuickAsk(q)"
            >{{ q }}</div>
          </div>
        </div>

        <template v-else>
          <!-- 历史与新增消息 -->
          <div
            v-for="(msg, idx) in messages"
            :key="msg.localId || msg.id || idx"
            class="msg-row"
            :class="msg.senderRole === 1 ? 'from-user' : 'from-ai'"
          >
            <div class="msg-bubble">
              <div class="msg-content" v-html="renderContent(msg)"></div>

              <!-- 引用来源：区分课程知识库与网络检索 -->
              <div v-if="msg.citedSources && msg.citedSources.length" class="msg-citations">
                <div class="citation-label">
                  参考资料
                  <span v-if="countBySource(msg.citedSources, 'kb')" class="cite-count kb">
                    知识库 {{ countBySource(msg.citedSources, 'kb') }}
                  </span>
                  <span v-if="countBySource(msg.citedSources, 'web')" class="cite-count web">
                    网络 {{ countBySource(msg.citedSources, 'web') }}
                  </span>
                </div>
                <div
                  v-for="(c, ci) in msg.citedSources"
                  :key="ci"
                  class="citation-item"
                  :class="c.source === 'web' ? 'is-web' : 'is-kb'"
                >
                  <!-- 网络来源可点击跳转 -->
                  <el-icon><component :is="c.source === 'web' ? 'Link' : 'Document'" /></el-icon>
                  <template v-if="c.source === 'web'">
                    <a
                      v-if="c.url"
                      :href="c.url"
                      target="_blank"
                      rel="noopener noreferrer"
                      class="cite-title"
                    >{{ c.title || c.url }}</a>
                    <span v-else class="cite-title">{{ c.title || '网络来源' }}</span>
                  </template>
                  <template v-else>
                    <span>文档 {{ c.docId }}<template v-if="c.page"> · 第 {{ c.page }} 页</template></span>
                  </template>
                  <span v-if="c.snippet" class="citation-snippet">{{ c.snippet }}</span>
                </div>
              </div>

              <!-- 失败提示：对应验收要求「另测模型失败提示」 -->
              <div v-if="msg.error" class="msg-error">
                <el-icon><WarningFilled /></el-icon>
                <span>{{ msg.error }}</span>
                <el-button link type="primary" size="small" @click="handleRetry(msg)">重试</el-button>
              </div>

              <!-- 反馈按钮：仅 AI 消息且已完成 -->
              <div v-if="msg.senderRole === 2 && !msg.streaming && !msg.error" class="msg-actions">
                <el-button
                  link
                  size="small"
                  :type="msg.feedback === 1 ? 'primary' : 'default'"
                  @click="handleFeedback(msg, 1)"
                >👍 有用</el-button>
                <el-button
                  link
                  size="small"
                  :type="msg.feedback === 2 ? 'danger' : 'default'"
                  @click="handleFeedback(msg, 2)"
                >👎 没用</el-button>
                <span v-if="msg.localId && msg.streaming" class="typing-dot">▍</span>
              </div>
              <div v-else-if="msg.streaming" class="msg-actions">
                <span class="typing-dot">▍</span>
              </div>
            </div>
          </div>
        </template>
      </div>

      <!-- 输入区 -->
      <footer class="input-area">
        <!-- 课程 / 知识库切换：对话不绑定课程，随时切换后下一条提问就按新知识库检索 -->
        <div v-if="currentSession" class="kb-switch-bar">
          <span class="kb-switch-label">知识库</span>
          <el-select
            :model-value="currentCourseKey"
            size="small"
            class="kb-switch-select"
            placeholder="不挂知识库（通用问答）"
            filterable
            clearable
            :loading="switchingKb"
            :disabled="isStreaming || switchingKb"
            @change="handleSwitchCourse"
          >
            <el-option
              v-for="c in courseOptions"
              :key="c.id"
              :label="courseLabel(c)"
              :value="String(c.id)"
            />
          </el-select>
          <el-tag
            v-if="currentSession.kbId"
            size="small"
            type="success"
            effect="plain"
          >已挂载 · 回答会带资料引用</el-tag>
          <el-tag v-else size="small" type="info" effect="plain">通用问答</el-tag>
          <span class="kb-switch-tip">切换只影响之后的提问，历史消息不受影响</span>
        </div>

        <el-input
          v-model="inputText"
          type="textarea"
          :rows="3"
          resize="none"
          placeholder="输入你的问题，Enter 发送，Shift + Enter 换行"
          :disabled="!currentSession || isStreaming"
          @keydown="handleKeydown"
        />
        <div class="input-actions">
          <span class="input-hint">
            <template v-if="!currentSession">请先选择或新建一个对话</template>
            <template v-else>{{ inputText.length }} / 4000</template>
          </span>
          <el-button
            type="primary"
            :loading="isStreaming"
            :disabled="!canSend"
            @click="handleSend"
          >发送</el-button>
        </div>
      </footer>
    </section>

    <!-- 新建会话弹窗 -->
    <el-dialog v-model="createDialogVisible" title="新建对话" width="440px">
      <el-form :model="createForm" label-width="90px">
        <el-form-item label="课程">
          <el-select
            v-model="createForm.courseId"
            placeholder="不选则通用问答"
            style="width: 100%"
            filterable
            clearable
          >
            <el-option
              v-for="c in courseOptions"
              :key="c.id"
              :label="courseLabel(c)"
              :value="c.id"
            />
          </el-select>
          <div class="form-tip">
            <template v-if="courseOptions.length">
              选课程可挂载该课程知识库，回答会带资料引用；不选则走通用问答。
            </template>
            <template v-else>
              暂无可选课程，将以通用问答方式对话（不影响提问）。
            </template>
          </div>
        </el-form-item>
        <el-form-item label="场景" required>
          <el-select v-model="createForm.sceneType" style="width: 100%">
            <el-option v-for="s in sceneOptions" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="createForm.title" placeholder="留空自动生成" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreateSession">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
import { ElMessage } from 'element-plus'
import { Plus, Document, WarningFilled, Link } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { withAction } from '@/utils/trace'
import { renderMarkdown } from '@/utils/renderMarkdown'
// 内置数字人 Q 版形象（由 scripts/draw_avatar.py 生成）
import qAvatarDefault from '@/assets/avatar/digital-human-q.png'
// 形象与情绪：3 风格 × 6 表情资源 + 情绪规则（见 utils/persona.js）
import { EMOTION_RULES, holdMsOf, personaEmotionImage, resolveStyle } from '@/utils/persona'
import { streamChat, newClientMsgId } from '@/api/aiChat'
import {
  getAvatarConfig,
  getGreeting,
  createSession,
  listSessions,
  getSessionDetail,
  submitFeedback,
  listCourses,
  getCourseKb,
  switchSessionCourseKb
} from '@/api/aiChatApi'

const userStore = useUserStore()

// ---------- 场景字典（对齐接口文档 6.1 scene_type） ----------
const sceneOptions = [
  { value: 1, label: '课前预习' },
  { value: 2, label: '课中伴学' },
  { value: 3, label: '作业辅导' },
  { value: 4, label: '课后复习' },
  { value: 5, label: '日常陪伴' }
]
const sceneLabel = (v) => sceneOptions.find((s) => s.value === Number(v))?.label || '答疑'

const quickQuestions = [
  '帮我讲讲这道题的解题思路',
  '这个知识点有什么常见误区？',
  '帮我制定一个复习计划'
]

// ---------- 状态 ----------
const avatar = ref({})
const greetingText = ref('你好，我是你的学习伙伴，今天想学点什么？')
const sessions = ref([])
const listLoading = ref(false)
const currentSessionId = ref('')
const messages = ref([])
const inputText = ref('')
const isStreaming = ref(false)
const scrollRef = ref(null)
const abortController = ref(null)

const createDialogVisible = ref(false)
const creating = ref(false)
const createForm = ref({ courseId: '', sceneType: 3, title: '' })
const courseOptions = ref([])

const currentSession = computed(() =>
  sessions.value.find((s) => String(s.sessionId) === String(currentSessionId.value))
)

// ---------- 对话中切换课程知识库 ----------
const switchingKb = ref(false)

/**
 * 下拉框当前值：取会话上的 courseId。
 * 会话只挂了知识库但没记课程（历史数据）时，用 kbId 反查课程，保证下拉能显示出来。
 */
const currentCourseKey = computed(() => {
  const s = currentSession.value
  if (!s) return ''
  if (s.courseId) return String(s.courseId)
  if (s.kbId) {
    const hit = courseOptions.value.find((c) => String(c.kbId) === String(s.kbId))
    if (hit) return String(hit.id)
  }
  return ''
})

/**
 * 切换课程：只传 courseId，知识库由后端按课程反查（前端传 kbId 会被忽略）。
 * 清空下拉 = 取消挂载，回到通用问答。
 */
async function handleSwitchCourse(value) {
  const sessionId = currentSessionId.value
  if (!sessionId) return
  const courseId = value ? Number(value) : null
  if (courseId === Number(currentCourseKey.value || 0)) return

  switchingKb.value = true
  try {
    const res = await switchSessionCourseKb(sessionId, courseId)
    if (res.code !== 200) throw new Error(res.msg || '切换失败')
    const data = res.data || {}
    // 用后端返回的真实值回填会话摘要，避免本地推算的 kbId 与服务端不一致
    const idx = sessions.value.findIndex((s) => String(s.sessionId) === String(sessionId))
    if (idx >= 0) {
      sessions.value[idx] = {
        ...sessions.value[idx],
        courseId: data.courseId ?? null,
        kbId: data.kbId ?? null
      }
    }
    if (data.kbId) {
      ElMessage.success('已切换到该课程知识库，接下来的提问会引用课程资料')
    } else if (courseId == null) {
      ElMessage.info('已取消知识库挂载，接下来走通用问答')
    } else {
      ElMessage.warning('该课程还没有知识库，接下来走通用问答')
    }
  } catch (e) {
    ElMessage.error(e.message || '切换知识库失败')
  } finally {
    switchingKb.value = false
  }
}
const canSend = computed(
  () => !!currentSessionId.value && !isStreaming.value && inputText.value.trim().length > 0
)

const avatarEmoji = computed(() => {
  const map = { 1: '🎓', 2: '😊', 3: '🧘' }
  return map[avatar.value.avatarStyle] || '🎓'
})

/**
 * 数字人形象图。
 * 优先用后端 avatar_config.avatar_image_url；没有配置时用内置的 Q 版形象。
 * 两者都没有才回退到 emoji 占位。
 */
const avatarImage = computed(() => {
  // 表情图优先：按当前情绪取对应风格的表情立绘
  const expr = personaEmotionImage(resolveStyle(avatar.value.avatarStyle), emotion.value)
  if (expr) return expr
  const url = avatar.value.avatarImageUrl
  if (url && String(url).trim()) {
    return String(url).trim()
  }
  return qAvatarDefault
})

// ---------- 情绪表情（FR-01 形象与情绪） ----------
// 规则：不检测用户真实情绪，只消费系统已有的事实信号——
//   发出问题 → thinking；回答带知识库引用 → happy；点「有用」→ happy /「没用」→ concerned。
const emotion = ref('idle')
let emotionTimer = null

function playEmotion(key) {
  emotion.value = key
  if (emotionTimer) clearTimeout(emotionTimer)
  const hold = holdMsOf(avatar.value.actionConfig, key)
  // hold=0 表示保持到下一个状态（如思考），否则到时自动回到平静
  if (hold > 0) {
    emotionTimer = setTimeout(() => {
      emotion.value = 'idle'
    }, hold)
  }
}

// ---------- 渲染 ----------
/** 极简 Markdown：仅处理代码块与换行，避免引入额外依赖，同时防止 XSS */
function escapeHtml(text) {
  return String(text ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

/**
 * 渲染数字人回答：Markdown + LaTeX 公式。
 * 具体实现见 utils/renderMarkdown.js（marked + KaTeX）。
 */
function renderContent(msg) {
  return renderMarkdown(msg.content, msg.streaming)
}

/** 统计指定来源的引用条数（kb=课程知识库，web=联网检索） */
function countBySource(sources, source) {
  if (!Array.isArray(sources)) return 0
  return sources.filter((s) => (s.source || 'kb') === source).length
}

function formatTime(t) {
  if (!t) return ''
  const d = new Date(String(t).replace(' ', 'T'))
  if (Number.isNaN(d.getTime())) return String(t).slice(0, 16)
  const now = new Date()
  const sameDay = d.toDateString() === now.toDateString()
  const hh = String(d.getHours()).padStart(2, '0')
  const mm = String(d.getMinutes()).padStart(2, '0')
  return sameDay ? `${hh}:${mm}` : `${d.getMonth() + 1}/${d.getDate()} ${hh}:${mm}`
}

async function scrollToBottom() {
  await nextTick()
  const el = scrollRef.value
  if (el) el.scrollTop = el.scrollHeight
}

// ---------- 数据加载 ----------
async function loadAvatar() {
  try {
    const data = await getAvatarConfig()
    if (data && data.code === 200 && data.data) {
      avatar.value = data.data
    }
  } catch (e) {
    console.warn('[ai-chat] 获取数字人配置失败', e)
  }
  try {
    const g = await getGreeting(2)
    if (g && g.code === 200 && g.data?.text) {
      greetingText.value = g.data.text
    }
  } catch (e) {
    console.warn('[ai-chat] 获取欢迎语失败', e)
  }
}

async function loadSessions() {
  listLoading.value = true
  try {
    const res = await listSessions({ page: 1, pageSize: 50 })
    if (res.code === 200) {
      sessions.value = res.data?.list || []
    } else {
      ElMessage.error(res.msg || '会话列表加载失败')
    }
  } catch (e) {
    ElMessage.error('会话列表加载失败：' + (e.message || '网络异常'))
  } finally {
    listLoading.value = false
  }
}

/**
 * 课程显示名。
 * 后端 /student/custom-courses/selected 返回的字段是 courseName + teacherName，
 * 其余来源可能用 title / name，这里统一兜底，避免下拉框显示成「课程 2」。
 */
function courseLabel(c) {
  if (!c) return ''
  const name = c.courseName || c.title || c.name || `课程 ${c.id}`
  return c.teacherName ? `${name}（${c.teacherName}）` : name
}

async function loadCourses() {
  try {
    const data = await listCourses()
    const list = Array.isArray(data) ? data : data?.list || []
    // 并行补上每门课程的 kbId，供头部下拉按 kbId 反查课程；
    // 单门查询失败不影响其它课程，也不阻断页面。
    const enriched = await Promise.all(
      list.map(async (c) => {
        try {
          const res = await getCourseKb(c.id)
          return { ...c, kbId: res?.code === 200 ? res.data?.kbId || null : null }
        } catch (e) {
          return { ...c, kbId: null }
        }
      })
    )
    courseOptions.value = enriched
  } catch (e) {
    console.warn('[ai-chat] 课程列表加载失败', e)
    courseOptions.value = []
  }
}

// ---------- 会话操作 ----------
function handleCreateSession() {
  createForm.value = {
    // 有课程时默认预选第一个（方便挂载知识库），但不再是必填
    courseId: courseOptions.value[0]?.id ?? '',
    sceneType: 3,
    title: ''
  }
  createDialogVisible.value = true
}

/**
 * 把课程 ID 映射成课程知识库 ID。
 * 一期约定：每个课程对应一个 visibility=3 的课程库，kb_name 为「课程名 课程库」。
 * 这里按约定从课程 id 推导；若后端提供 kbId 字段则优先使用。
 */
/**
 * 查询课程对应的知识库 ID。
 *
 * 课程 id 与知识库 id 是两套独立编号（课程 2 对应知识库 3），
 * 不能假设二者相等，必须向服务端查询，否则建会话时会因 kbId 不存在报
 * 「关联的记录不存在或已被删除」。
 *
 * 返回 undefined 表示该课程没有知识库，会话走通用问答。
 */
async function resolveKbId(course) {
  if (!course) return undefined
  try {
    const res = await getCourseKb(course.id)
    if (res && res.code === 200) {
      const kbId = res.data?.kbId
      console.debug('[ai-chat] 课程知识库', { courseId: course.id, kbId })
      return kbId || undefined
    }
  } catch (e) {
    // 查不到就不挂知识库，不影响会话创建
    console.warn('[ai-chat] 课程知识库查询失败', e)
  }
  return undefined
}

async function createAndSwitch(payload) {
  creating.value = true
  try {
    const res = await withAction(() => createSession(payload))
    if (res.code !== 200) throw new Error(res.msg || '创建失败')
    await loadSessions()
    const created = res.data?.sessionId
    if (created) {
      // 新建后直接切过去（此时还没有消息）
      currentSessionId.value = String(created)
      messages.value = []
    }
    return res.data
  } finally {
    creating.value = false
  }
}

async function submitCreateSession() {
  const { courseId, sceneType, title } = createForm.value
  try {
    const course = courseOptions.value.find((c) => String(c.id) === String(courseId))
    await createAndSwitch({
      courseId: course ? course.id : undefined,
      kbId: await resolveKbId(course),
      sceneType,
      title: title || undefined
    })
    createDialogVisible.value = false
    ElMessage.success('会话已创建')
  } catch (e) {
    ElMessage.error(e.message || '创建会话失败')
  }
}

/**
 * 快速提问核心流程：自动建会话 → 自动发送。
 * 不需要用户先选课程、先进弹窗。
 */
async function quickAsk(question) {
  if (creating.value) return
  const q = String(question || '').trim()
  if (!q) return
  try {
    const course = courseOptions.value[0]
    const data = await createAndSwitch({
      courseId: course?.id,
      kbId: await resolveKbId(course),
      sceneType: 3,
      title: q.slice(0, 20)
    })
    if (!data?.sessionId) throw new Error('创建会话失败')
    // 会话已就绪，直接把问题放进输入框并发送
    inputText.value = q
    await nextTick()
    await handleSend()
    await loadSessions()
  } catch (e) {
    ElMessage.error(e.message || '快速提问失败')
  }
}

async function switchSession(item) {
  if (String(item.sessionId) === String(currentSessionId.value)) return
  currentSessionId.value = String(item.sessionId)
  messages.value = []
  try {
    const res = await getSessionDetail(currentSessionId.value)
    if (res.code === 200) {
      messages.value = (res.data?.messages || []).map((m) => ({
        ...m,
        localId: 'h-' + m.id
      }))
      await scrollToBottom()
    } else {
      ElMessage.error(res.msg || '会话详情加载失败')
    }
  } catch (e) {
    ElMessage.error('会话详情加载失败：' + (e.message || '网络异常'))
  }
}

/**
 * 快速提问：一键发起，无需先新建对话。
 * 没有会话时自动创建一个（优先挂最近课程的课程库），然后直接发送。
 */
async function handleQuickAsk(q) {
  const question = String(q || '').trim()
  if (!question) return

  // 已有会话：直接发
  if (currentSessionId.value) {
    inputText.value = question
    await handleSend()
    return
  }

  // 没有会话：自动建一个再发
  await quickAsk(question)
}

// ---------- 发送与流式接收 ----------
function handleKeydown(e) {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    if (canSend.value) handleSend()
  }
}

async function handleSend() {
  const content = inputText.value.trim()
  if (!content || !currentSessionId.value || isStreaming.value) return
  if (content.length > 4000) {
    ElMessage.warning('问题过长，请控制在 4000 字以内')
    return
  }

  inputText.value = ''
  isStreaming.value = true
  // 用户提问 → 数字人进入思考；提问里带困惑措辞则先关切一下
  playEmotion(EMOTION_RULES.confusedText(content) ? 'concerned' : EMOTION_RULES.thinking())

  // 1) 学生消息占位
  const userMsg = {
    localId: 'u-' + Date.now(),
    senderRole: 1,
    content,
    createTime: new Date().toISOString()
  }
  // 2) AI 消息占位，delta 逐块追加到这里
  const aiMsg = {
    localId: 'a-' + Date.now(),
    senderRole: 2,
    content: '',
    streaming: true,
    citedSources: [],
    feedback: 0,
    question: content
  }
  messages.value.push(userMsg, aiMsg)
  await scrollToBottom()

  abortController.value = new AbortController()

  try {
    await streamChat(
      currentSessionId.value,
      { content, msgType: 1, clientMsgId: newClientMsgId() },
      {
        token: userStore.token,
        signal: abortController.value.signal,
        onStart: (d) => {
          aiMsg.serverId = d?.messageId
        },
        onDelta: (text) => {
          aiMsg.content += text
          scrollToBottom()
        },
        onCitation: (c) => {
          aiMsg.citedSources.push(c)
          // 命中知识库 → 数字人开心（只播一次，避免连续引用时反复跳）
          if (aiMsg.citedSources.length === 1) {
            playEmotion(EMOTION_RULES.citation())
          }
        },
        onError: (err) => {
          aiMsg.error = err?.msg || 'AI 调用失败，请稍后重试'
          playEmotion('concerned')
        },
        onDone: (d) => {
          aiMsg.replyDurationMs = d?.replyDurationMs
          aiMsg.modelName = d?.modelName
          // 没有引用、也没报错时，回答结束回到平静，不要一直「思考」着
          if (!aiMsg.citedSources.length) {
            playEmotion('idle')
          }
        }
      }
    )
  } catch (e) {
    if (e.name === 'AbortError') {
      aiMsg.content = aiMsg.content || '（已停止生成）'
    } else {
      aiMsg.error = e.message || '请求失败'
    }
  } finally {
    aiMsg.streaming = false
    isStreaming.value = false
    abortController.value = null
    await scrollToBottom()
    // 后台已落库，刷新一次历史拿到真实 messageId 供反馈使用
    if (!aiMsg.error) {
      await refreshCurrentMessages()
    }
  }
}

/** 回答完成后重新拉一次历史：拿到服务端 messageId，反馈接口才有 id 可用 */
async function refreshCurrentMessages() {
  try {
    const res = await getSessionDetail(currentSessionId.value)
    if (res.code === 200) {
      const serverList = res.data?.messages || []
      messages.value = serverList.map((m) => ({ ...m, localId: 'h-' + m.id }))
      await scrollToBottom()
    }
  } catch (e) {
    console.warn('[ai-chat] 刷新消息失败', e)
  }
}

function handleStop() {
  abortController.value?.abort()
}

function handleRetry(msg) {
  if (!msg.question) return
  msg.error = null
  messages.value = messages.value.filter((m) => m.localId !== msg.localId)
  inputText.value = msg.question
  handleSend()
}

async function handleFeedback(msg, value) {
  if (!msg.id) {
    ElMessage.info('该消息尚未落库，暂不能反馈')
    return
  }
  try {
    const res = await submitFeedback(msg.id, { feedback: value })
    if (res.code === 200) {
      msg.feedback = value
      // 反馈驱动表情：有用 → 开心；没用 → 关切
      playEmotion(value === 1 ? EMOTION_RULES.liked() : EMOTION_RULES.disliked())
      ElMessage.success('感谢反馈')
    } else {
      ElMessage.error(res.msg || '反馈失败')
    }
  } catch (e) {
    ElMessage.error('反馈失败：' + (e.message || '网络异常'))
  }
}

// ---------- 生命周期 ----------
onMounted(async () => {
  await Promise.all([loadAvatar(), loadSessions(), loadCourses()])

  // 从「快捷提问」页跳转过来：带上 sessionId 与首个问题
  const routedSessionId = route.query.sessionId ? String(route.query.sessionId) : ''
  const routedAsk = route.query.ask ? String(route.query.ask) : ''

  if (routedSessionId) {
    currentSessionId.value = routedSessionId
    messages.value = []
    if (routedAsk) {
      // 新会话还没有消息，直接连续发送首问（此时跳过一次查历史）
      inputText.value = routedAsk
      await nextTick()
      await handleSend()
      await loadSessions()
    } else {
      await switchSession({ sessionId: routedSessionId })
    }
    // 消费掉 query，避免刷新页面重复发送；但保留 group，返回工作台时才回得到原分组
    router.replace({ path: '/ai-chat', query: route.query.group ? { group: String(route.query.group) } : {} })
    return
  }

  if (sessions.value.length) {
    await switchSession(sessions.value[0])
  }
})

onBeforeUnmount(() => {
  // 离开页面必须中断流，否则后台继续烧 token
  abortController.value?.abort()
})
</script>

<style scoped>
.ai-chat-page {
  display: flex;
  height: calc(100vh - 100px);
  min-height: 520px;
  gap: 16px;
  padding: 16px;
  box-sizing: border-box;
}

/* ---------- 左侧 ---------- */
.ai-sidebar {
  width: 260px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
  background: #fff;
  border-radius: 10px;
  padding: 14px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

.avatar-card {
  text-align: center;
  padding-bottom: 12px;
  border-bottom: 1px solid #f0f2f5;
}

.avatar-face {
  width: 72px;
  height: 72px;
  margin: 0 auto 8px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #6a8dff, #9d7bff);
  overflow: hidden;
}

/* 真实形象图：浅色底 + 细描边，突出人物 */
.avatar-face.has-image {
  background: linear-gradient(160deg, #eef2ff, #f7f4ff);
  border: 2px solid #e4e9f7;
  box-shadow: 0 4px 12px rgba(106, 141, 255, 0.15);
}
.avatar-face img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  /* Q 版形象头身比偏大，上移一点让脸居中 */
  object-position: center 22%;
}

.avatar-face.style-2 { background: linear-gradient(135deg, #ffb347, #ff7e5f); }
.avatar-face.style-3 { background: linear-gradient(135deg, #43cea2, #185a9d); }

.avatar-emoji { font-size: 30px; }

/* 表情切换：轻微位移 + 缩放，让情绪变化可感知但不喧宾夺主 */
.avatar-face img {
  transition: transform 0.35s ease, opacity 0.2s ease;
}
.avatar-face.emo-happy img { transform: translateY(-4px) scale(1.04); }
.avatar-face.emo-thinking img { transform: rotate(-4deg) scale(1.02); }
.avatar-face.emo-concerned img { transform: translateY(3px) scale(0.98); }
.avatar-face.emo-shy img { transform: scale(0.97); }
.avatar-face.emo-encouraging img { transform: scale(1.05); }
.avatar-face.emo-idle img { animation: persona-breathe 3.4s ease-in-out infinite; }
@keyframes persona-breathe {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-2.5px); }
}
.avatar-name { font-weight: 600; color: #303133; margin-bottom: 4px; }
.avatar-greeting {
  font-size: 12px;
  color: #909399;
  line-height: 1.5;
  padding: 0 4px;
}

.new-session-btn { width: 100%; }

.session-list {
  flex: 1;
  overflow-y: auto;
  margin: 0 -6px;
}

.session-item {
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.15s;
  margin-bottom: 4px;
}
.session-item:hover { background: #f5f7fa; }
.session-item.active { background: #ecf2ff; }

.session-title {
  font-size: 13px;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-bottom: 3px;
}
.session-meta {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: #a8abb2;
}
.scene-tag { color: #6a8dff; }

/* ---------- 右侧 ---------- */
.ai-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
  overflow: hidden;
  min-width: 0;
}

.ai-main-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 18px;
  border-bottom: 1px solid #f0f2f5;
}
.header-left { display: flex; align-items: center; gap: 8px; }
.header-title { margin: 0; font-size: 15px; color: #303133; }

.message-area {
  flex: 1;
  overflow-y: auto;
  padding: 18px;
  background: #fafbfc;
}

.empty-hint {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #909399;
}
.empty-emoji { font-size: 46px; margin-bottom: 10px; }
.empty-title { font-size: 16px; color: #303133; margin: 0 0 6px; }
.empty-desc { font-size: 13px; margin: 0 0 18px; }

.quick-asks { display: flex; flex-direction: column; gap: 8px; width: 320px; }
.quick-item {
  padding: 9px 12px;
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  font-size: 13px;
  cursor: pointer;
  text-align: left;
}
.quick-item:hover { border-color: #6a8dff; color: #6a8dff; }

.msg-row { display: flex; margin-bottom: 14px; }
.msg-row.from-user { justify-content: flex-end; }
.msg-row.from-ai { justify-content: flex-start; }

.msg-bubble {
  max-width: 76%;
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.7;
  word-break: break-word;
}
.from-user .msg-bubble { background: #6a8dff; color: #fff; }
.from-ai .msg-bubble { background: #fff; color: #303133; border: 1px solid #ebeef5; }

.msg-content :deep(.code-block) {
  background: #f5f7fa;
  border-radius: 6px;
  padding: 10px;
  margin: 8px 0;
  overflow-x: auto;
  font-size: 13px;
  font-family: Consolas, Monaco, monospace;
}
.from-user .msg-content :deep(.code-block) { background: rgba(255, 255, 255, 0.18); }

/* ---------- Markdown 渲染样式 ---------- */
.msg-content :deep(.md-p) {
  margin: 0 0 8px;
}
.msg-content :deep(.md-p:last-child) { margin-bottom: 0; }

.msg-content :deep(.md-h) {
  margin: 12px 0 6px;
  font-weight: 600;
  line-height: 1.4;
}
.msg-content :deep(.md-h:first-child) { margin-top: 0; }
.msg-content :deep(.md-h1) { font-size: 17px; }
.msg-content :deep(.md-h2) { font-size: 16px; }
.msg-content :deep(.md-h3) { font-size: 15px; }
.msg-content :deep(.md-h4) { font-size: 14px; }

.msg-content :deep(.md-list) {
  margin: 6px 0;
  padding-left: 20px;
}
.msg-content :deep(.md-list li) {
  margin: 3px 0;
  line-height: 1.65;
}

.msg-content :deep(.md-quote) {
  margin: 8px 0;
  padding: 6px 10px;
  border-left: 3px solid #d0d7e2;
  background: #f7f9fc;
  color: #5a6475;
  border-radius: 0 4px 4px 0;
}

.msg-content :deep(.md-hr) {
  border: none;
  border-top: 1px solid #ebeef5;
  margin: 12px 0;
}

/* ---------- marked 生成的标准标签样式 ---------- */
.msg-content :deep(p) {
  margin: 0 0 8px;
  line-height: 1.7;
}
.msg-content :deep(p:last-child) { margin-bottom: 0; }

.msg-content :deep(h1),
.msg-content :deep(h2),
.msg-content :deep(h3),
.msg-content :deep(h4),
.msg-content :deep(h5),
.msg-content :deep(h6) {
  margin: 14px 0 6px;
  font-weight: 600;
  line-height: 1.4;
  color: #2b2f3a;
}
.msg-content :deep(h1:first-child),
.msg-content :deep(h2:first-child),
.msg-content :deep(h3:first-child) { margin-top: 0; }
.msg-content :deep(h1) { font-size: 17px; }
.msg-content :deep(h2) { font-size: 16px; }
.msg-content :deep(h3) { font-size: 15px; }
.msg-content :deep(h4),
.msg-content :deep(h5),
.msg-content :deep(h6) { font-size: 14px; }

.msg-content :deep(ul),
.msg-content :deep(ol) {
  margin: 6px 0;
  padding-left: 22px;
}
.msg-content :deep(li) {
  margin: 3px 0;
  line-height: 1.7;
}
.msg-content :deep(li > p) { margin: 0 0 4px; }

.msg-content :deep(blockquote) {
  margin: 8px 0;
  padding: 6px 12px;
  border-left: 3px solid #d0d7e2;
  background: #f7f9fc;
  color: #5a6475;
  border-radius: 0 4px 4px 0;
}
.msg-content :deep(blockquote p) { margin: 0; }

/* 表格：AI 回答里常用于对比 */
.msg-content :deep(table) {
  border-collapse: collapse;
  margin: 10px 0;
  font-size: 13px;
  display: block;
  overflow-x: auto;
  max-width: 100%;
}
.msg-content :deep(th),
.msg-content :deep(td) {
  border: 1px solid #e4e7ed;
  padding: 6px 10px;
  text-align: left;
  line-height: 1.6;
}
.msg-content :deep(th) {
  background: #f5f7fa;
  font-weight: 600;
  color: #3c4152;
}
.msg-content :deep(tr:nth-child(even) td) { background: #fafbfc; }

.msg-content :deep(pre) {
  background: #f5f7fa;
  border-radius: 6px;
  padding: 10px 12px;
  margin: 8px 0;
  overflow-x: auto;
  font-size: 13px;
  line-height: 1.55;
  font-family: Consolas, Monaco, monospace;
}
.msg-content :deep(pre code) {
  background: none;
  padding: 0;
  color: inherit;
}
.msg-content :deep(code) {
  background: #f0f2f5;
  border-radius: 3px;
  padding: 1px 5px;
  font-size: 13px;
  font-family: Consolas, Monaco, monospace;
  color: #c7254e;
}

.msg-content :deep(strong) { font-weight: 600; }
.msg-content :deep(em) { font-style: italic; }
.msg-content :deep(del) { color: #909399; }

/* ---------- KaTeX 公式 ---------- */
.msg-content :deep(.katex) {
  font-size: 1.02em;
}
.msg-content :deep(.katex-display) {
  margin: 10px 0;
  overflow-x: auto;
  overflow-y: hidden;
  padding: 4px 0;
}

/* 公式渲染失败时的兜底样式 */
.msg-content :deep(.math-error) {
  color: #e6a23c;
  background: #fdf6ec;
}

.msg-content :deep(.inline-code) {
  background: #f0f2f5;
  border-radius: 3px;
  padding: 1px 5px;
  font-size: 13px;
  font-family: Consolas, Monaco, monospace;
  color: #c7254e;
}
.from-user .msg-content :deep(.inline-code) {
  background: rgba(255, 255, 255, 0.22);
  color: #fff;
}

.msg-content :deep(strong) { font-weight: 600; }
.msg-content :deep(em) { font-style: italic; }

.cursor {
  display: inline-block;
  animation: blink 1s steps(1) infinite;
  color: #6a8dff;
}
@keyframes blink { 50% { opacity: 0; } }

.msg-citations {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed #ebeef5;
}
.citation-label { font-size: 12px; color: #909399; margin-bottom: 6px; }

/* 来源计数徽标：区分知识库与网络 */
.cite-count {
  display: inline-block;
  margin-left: 6px;
  padding: 0 6px;
  border-radius: 8px;
  font-size: 11px;
  line-height: 16px;
}
.cite-count.kb { background: #eaf2ff; color: #5b8def; }
.cite-count.web { background: #fff1e6; color: #e08a3c; }

/* 网络来源的引用项：与知识库在视觉上区分 */
.citation-item.is-web {
  border-left: 2px solid #f0b37e;
  padding-left: 6px;
}
.citation-item.is-kb {
  border-left: 2px solid #a8c4f5;
  padding-left: 6px;
}
.cite-title {
  color: #5b8def;
  text-decoration: none;
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.cite-title:hover { text-decoration: underline; }
.citation-item {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: #606266;
  margin-bottom: 4px;
}
.citation-snippet {
  color: #a8abb2;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 260px;
}

.msg-error {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
  padding: 7px 10px;
  background: #fef0f0;
  border-radius: 6px;
  color: #f56c6c;
  font-size: 13px;
}

.msg-actions {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 4px;
}
.typing-dot { color: #6a8dff; animation: blink 1s steps(1) infinite; }

.input-area {
  border-top: 1px solid #f0f2f5;
  padding: 12px 18px 14px;
}
.input-area :deep(.el-textarea__inner) { font-size: 14px; }

/* 输入框上方的课程 / 知识库切换条 */
.kb-switch-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding-bottom: 10px;
  margin-bottom: 10px;
  border-bottom: 1px dashed #ebeef5;
}
.kb-switch-label { font-size: 12px; color: #909399; flex-shrink: 0; }
.kb-switch-select { width: 240px; }
.kb-switch-tip { font-size: 12px; color: #c0c4cc; }

.input-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 8px;
}
.input-hint { font-size: 12px; color: #a8abb2; }

.form-tip { font-size: 12px; color: #e6a23c; margin-top: 4px; line-height: 1.5; }
</style>
