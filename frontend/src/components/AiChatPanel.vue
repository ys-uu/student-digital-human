<!--
  AiChatPanel —— 数字人陪伴对话面板（FR-01）
  ---------------------------------------------------------------
  从 views/ai-chat/index.vue 抽出来的，目的是让「数字人陪伴」分组
  直接在工作台的 main 区里渲染，侧栏保持不动，用户可随时切分组。

  两种用法：
    · 工作台：RoleConsole 在 activeKey === 'companion' 时渲染本组件；
    · 独立页：/ai-chat 路由仍挂载本组件（教师/管理员从各自入口进入）。
--><template>
  <div class="es-page ai-chat-page">
    <!-- ============ 左侧：会话列表 + 数字人形象 ============ -->
    <aside class="ai-sidebar">
      <!-- 数字人形象与欢迎语：对应 FR-01 统一入口 -->
      <div class="avatar-card">
        <!-- 头部行：内嵌在工作台时侧栏可直接切分组，返回按钮只在独立页显示 -->
        <div v-if="showBack" class="avatar-card__head">
          <BackLink page-title="数字人陪伴" :to="backTarget" size="sm" />
        </div>

        <!-- 形象主体：可点进入「形象与情绪」 -->
        <div class="avatar-card__body">
          <RouterLink
            class="avatar-face-link"
            :to="personaEntry"
            :title="personaLinkTitle"
            :aria-label="personaLinkTitle"
          >
            <div class="avatar-face" :class="[`emo-${emotion}`, { 'has-image': avatarImage, [`style-${avatar.avatarStyle || 1}`]: !avatarImage }]">
              <img v-if="avatarImage" :src="avatarImage" :alt="avatar.configName || '学习伙伴'" />
              <span v-else class="avatar-emoji">{{ avatarEmoji }}</span>
            </div>
          </RouterLink>

          <RouterLink class="avatar-name avatar-name-link" :to="personaEntry" :title="personaLinkTitle">
            {{ avatar.configName || '学习伙伴' }}
          </RouterLink>
          <p class="avatar-greeting">{{ greetingText }}</p>
        </div>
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
          <!-- 删除按钮：默认隐藏，悬停或键盘聚焦时显示，避免误触；
               .stop 阻止冒泡，否则会同时触发外层的「切换会话」 -->
          <button
            class="session-del"
            type="button"
            title="删除该对话"
            :disabled="deletingId === item.sessionId"
            @click.stop="handleDeleteSession(item)"
          >
            <el-icon><Delete /></el-icon>
          </button>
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
            :loading="switchingKb || loadingCourses"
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
            v-if="kbAttached"
            size="small"
            type="success"
            effect="plain"
          >{{ currentCourse.hasChunks ? '已挂载课程知识库' : '已挂载 · 暂无已入库资料' }}</el-tag>
          <el-tag v-else-if="courseError" type="warning" size="small">课程加载失败，请刷新</el-tag>
          <el-tag v-else-if="currentSession.courseId && !currentCourse && !loadingCourses" type="warning" size="small">原课程不可用，请重新选择</el-tag>
          <el-button v-else-if="currentCourse?.kbId" size="small" :disabled="isStreaming || switchingKb"
            @click="handleSwitchCourse(currentCourseKey)">挂载当前课程知识库</el-button>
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
        <!-- 图片搜题：选中的图片先作为「待发送附件」挂在输入框上方，
             可以继续打字补充提问（如「这题选什么」），点发送时一起提交 -->
        <div v-if="pendingImage" class="pending-image">
          <img :src="pendingImage.previewUrl" alt="待发送的题目图片" />
          <div class="pending-image-meta">
            <span class="pending-image-name">{{ pendingImage.file.name }}</span>
            <span class="pending-image-tip">发送后自动识别图中的题目</span>
          </div>
          <el-button
            text
            :icon="Close"
            class="pending-image-del"
            title="移除图片"
            aria-label="移除图片"
            @click="clearPendingImage"
          />
        </div>

        <div class="input-actions">
          <span class="input-hint">
            <template v-if="!currentSession">请先选择或新建一个对话</template>
            <template v-else>{{ inputText.length }} / 4000</template>
          </span>
          <!-- 图片搜题：选图后不立即发送，等用户点发送 -->
          <input
            ref="imageInputRef"
            type="file"
            accept="image/jpeg,image/png,image/gif,image/webp"
            class="visually-hidden-input"
            @change="handleImageSelected"
          />
          <el-button
            class="image-btn"
            :icon="Camera"
            :disabled="!currentSession || isStreaming || uploadingImage"
            :loading="uploadingImage"
            title="图片搜题：选一张题目截图，发送时自动识别"
            aria-label="图片搜题"
            @click="imageInputRef?.click()"
          />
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
            <template v-if="loadingCourses">正在加载课程…</template>
            <template v-else-if="courseError">课程加载失败，<el-button link type="primary" @click="loadCourses">重试</el-button></template>
            <template v-else-if="courseOptions.length">
              选择课程后自动关联可用知识库。未选课程或暂无资料时使用通用问答。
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

// ---------- 页面标题与返回 ----------
// 按《前端页面规范》§7：内页必须能回到上级，且带回来源分组（?group=），刷新/分享不丢位置。
// 「数字人对话」属于学生工作台的「数字人陪伴」分组（FR-01）。
const homePath = computed(() => {
  const role = userStore.roleName
  if (role === 'teacher') return '/teacher'
  if (role === 'admin') return '/admin'
  return '/student'
})

const backTarget = computed(() =>
  backToConsole({ role: userStore.roleName, home: homePath.value, route })
)

// 内嵌在工作台（/student、/teacher、/admin）时不需要「返回」——侧栏可切分组；
// 只有作为独立页 /ai-chat 打开时才显示，避免出现两条重复的返回路径。
const showBack = computed(() => route.path === '/ai-chat')

// 点数字人形象 → 「形象与情绪」页。
// 带上 from=ai-chat，让形象页知道自己是「从对话页进来的」，
// 返回时回到本页并保留当前会话与来源分组，而不是回工作台。
const personaEntry = computed(() => {
  const query = { from: 'ai-chat' }
  if (route.query.group) query.group = route.query.group
  if (currentSessionId.value) query.sessionId = currentSessionId.value
  return { path: '/digital-human', query }
})

const personaLinkTitle = computed(
  () => `修改数字人形象与情绪（当前：${avatar.configName || '学习伙伴'}）`
)
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Document, WarningFilled, Link, Delete, Camera, Close } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import BackLink from '@/components/BackLink.vue'
import { withAction } from '@/utils/trace'
import { renderMarkdown } from '@/utils/renderMarkdown'
import { backToConsole } from '@/utils/consoleNav'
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
  switchSessionCourseKb,
  deleteSession
} from '@/api/aiChatApi'
// 图片搜题复用私信的预签名上传通道（已支持 jpeg/png/gif/webp，上限 10MB）
import { getUploadUrl, putFileToMinio } from '@/api/v1/private'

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
// 图片搜题：图片上传中（区别于流式回答中的 isStreaming）
const uploadingImage = ref(false)
const imageInputRef = ref(null)
// 待发送的图片附件：{ file, previewUrl }（objectKey 在上传后才知道，不存这里）
const pendingImage = ref(null)

const createDialogVisible = ref(false)
const creating = ref(false)
const createForm = ref({ courseId: '', sceneType: 3, title: '' })
const courseOptions = ref([])
const courseError = ref(false)
const loadingCourses = ref(false)

const currentSession = computed(() =>
  sessions.value.find((s) => String(s.sessionId) === String(currentSessionId.value))
)

// ---------- 删除历史对话 ----------
// 正在删除的会话 id：用于按钮 loading/禁用，避免连点
const deletingId = ref('')

/**
 * 删除一条历史对话。
 * 二次确认后才真正调接口，防止误触；删除的是当前打开的会话时，
 * 顺便清空右侧对话区并回落到通用问答状态，不留下已删除会话的残影。
 */
async function handleDeleteSession(item) {
  const title = item.title || '未命名会话'
  try {
    await ElMessageBox.confirm(
      `确定删除「${title}」吗？删除后该对话不再出现在列表中。`,
      '删除对话',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger'
      }
    )
  } catch (e) {
    // 取消 / 关闭弹窗：什么都不做
    return
  }

  deletingId.value = item.sessionId
  try {
    const res = await deleteSession(item.sessionId)
    if (res.code !== 200) {
      ElMessage.error(res.msg || '删除失败')
      return
    }
    ElMessage.success('对话已删除')
    // 本地先移除，避免等列表接口回来才有反馈
    sessions.value = sessions.value.filter((s) => String(s.sessionId) !== String(item.sessionId))
    if (String(item.sessionId) === String(currentSessionId.value)) {
      currentSessionId.value = ''
      messages.value = []
    }
    await loadSessions()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  } finally {
    deletingId.value = ''
  }
}

// ---------- 对话中切换课程知识库 ----------
const switchingKb = ref(false)

const currentCourse = computed(() => {
  const session = currentSession.value
  if (!session?.courseId) return null
  return courseOptions.value.find(c => c.id === String(session.courseId))
})
const currentCourseKey = computed(() => currentCourse.value?.id ?? '')
const kbAttached = computed(() => !!currentCourse.value?.kbId &&
  currentCourse.value.kbId === String(currentSession.value?.kbId))

/**
 * 切换课程：只传 courseId，知识库由后端按课程反查（前端传 kbId 会被忽略）。
 * 清空下拉 = 取消挂载，回到通用问答。
 */
async function handleSwitchCourse(value) {
  const sessionId = currentSessionId.value
  if (!sessionId) return
  const courseId = value ? String(value) : null
  if (courseId && courseId === currentCourseKey.value && kbAttached.value) return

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
      ElMessage.success('已切换到该课程知识库')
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
  () =>
    !!currentSessionId.value &&
    !isStreaming.value &&
    !uploadingImage.value &&
    (inputText.value.trim().length > 0 || !!pendingImage.value)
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

function courseLabel(c) {
  const status = !c.kbId ? '暂无知识库' : c.hasChunks ? '已有资料' : '暂无已入库资料'
  return [c.courseName || '课程 ' + c.id, c.className, c.teacherName, status].filter(Boolean).join(' · ')
}

async function loadCourses() {
  loadingCourses.value = true
  courseError.value = false
  try {
    // 一次调用拿到「可入班/任课课程 + 挂载的知识库 + 是否已有入库资料」，
    // 归属与知识库绑定都由服务端校验，前端不再按 kbId 反查课程。
    courseOptions.value = await listCourses()
  } catch (e) {
    console.warn('[ai-chat] 课程列表加载失败', e)
    courseError.value = true
    courseOptions.value = []
  } finally {
    loadingCourses.value = false
  }
}

// ---------- 会话操作 ----------
function handleCreateSession() {
  createForm.value = {
    courseId: '',
    sceneType: 3,
    title: ''
  }
  createDialogVisible.value = true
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

  // 有待发送图片：走图片搜题链路（图片 + 可选文字一起提交）
  if (pendingImage.value) {
    if (!currentSessionId.value || isStreaming.value || uploadingImage.value) return
    if (content.length > 4000) {
      ElMessage.warning('问题过长，请控制在 4000 字以内')
      return
    }
    const { file, previewUrl } = pendingImage.value
    const extraText = content
    uploadingImage.value = true
    const tip = ElMessage({ message: '正在上传图片并识别题目…', duration: 0 })
    try {
      const { objectKey, accessUrl } = await uploadPendingImage(file)
      tip.close()
      // 附件已消费：清空输入区再进入发送流程
      pendingImage.value = null
      inputText.value = ''
      await sendImageQuestion(objectKey, accessUrl, previewUrl, extraText)
    } catch (e) {
      tip.close()
      ElMessage.error(e?.message || '图片上传失败，请重试')
    } finally {
      uploadingImage.value = false
    }
    return
  }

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

/* ---------------------------------------------------------------------------
   图片搜题（FR-03）
   三步：① 申请预签名上传地址 ② 浏览器直传 MinIO ③ 带 msgType=3 发起提问。
   识别在 ai-service 侧完成（百度 OCR），识别出的题目文字就是本轮提问内容，
   后续检索与流式回答与文本提问完全一致。
   --------------------------------------------------------------------------- */
const IMAGE_MAX_BYTES = 10 * 1024 * 1024

async function handleImageSelected(event) {
  const file = event.target.files?.[0]
  // 清空 input，保证同一张图片可以再次选择触发 change
  event.target.value = ''
  if (!file) return

  if (!currentSessionId.value) {
    ElMessage.warning('请先选择或新建一个对话')
    return
  }
  if (isStreaming.value) {
    ElMessage.warning('正在回答中，请稍后再试')
    return
  }
  if (file.size > IMAGE_MAX_BYTES) {
    ElMessage.error('图片不能超过 10MB')
    return
  }

  // 选图不立即发送：先挂在输入框上方，用户可以继续打字补充提问，
  // 点「发送」时再上传并识别（图片 + 文字一起提交）
  clearPendingImage()
  pendingImage.value = {
    file,
    previewUrl: URL.createObjectURL(file)
  }
}

/** 移除待发送图片，顺手释放对象 URL */
function clearPendingImage() {
  if (pendingImage.value?.previewUrl) {
    URL.revokeObjectURL(pendingImage.value.previewUrl)
  }
  pendingImage.value = null
}

/** 把待发送图片传到 MinIO，返回 { objectKey, accessUrl }。
 *  - objectKey：服务端据此直读 MinIO 交给视觉模型（不依赖签名）
 *  - accessUrl：持久可显示的地址（7 天有效），存进消息，刷新后气泡还能显示图
 */
async function uploadPendingImage(file) {
  const resp = await getUploadUrl({
    fileName: file.name,
    contentType: file.type,
    size: file.size
  })
  if (resp.code !== 200 || !resp.data) {
    throw new Error(resp.message || '获取上传地址失败')
  }
  const { uploadUrl, objectKey, accessUrl, contentType } = resp.data
  if (!objectKey) {
    throw new Error('上传地址未返回 objectKey，请检查后端版本')
  }
  // Content-Type 必须与申请时一致，否则 MinIO 验签失败
  await putFileToMinio(uploadUrl, file, contentType || file.type)
  return { objectKey, accessUrl }
}

/**
 * 图片搜题的发送流程。
 * @param {string} objectKey MinIO 上的对象键（服务端据此直读交给视觉模型）
 * @param {string} accessUrl 持久可显示的图片地址（7 天有效，存进消息供气泡展示）
 * @param {string} previewUrl 本地预览地址（发送瞬间先显示，避免白屏）
 * @param {string} extraText 用户在输入框补充的提问，可为空
 */
async function sendImageQuestion(objectKey, accessUrl, previewUrl, extraText) {
  isStreaming.value = true
  playEmotion(EMOTION_RULES.thinking())

  const userMsg = {
    localId: 'u-' + Date.now(),
    senderRole: 1,
    content: extraText, // 有补充文字就一并显示在气泡里
    msgType: 3,
    // 优先用 blob 预览（立即可见）；刷新后由服务端返回的 accessUrl 接管
    mediaUrl: previewUrl || accessUrl,
    createTime: new Date().toISOString()
  }
  const aiMsg = {
    localId: 'a-' + Date.now(),
    senderRole: 2,
    content: '',
    streaming: true,
    citedSources: [],
    feedback: 0,
    question: extraText || '图片搜题'
  }
  messages.value.push(userMsg, aiMsg)
  await scrollToBottom()

  abortController.value = new AbortController()
  try {
    await streamChat(
      currentSessionId.value,
      // content 可为空：为空时按「请讲解图片中的题目」作答；
      // 有内容时把用户的话作为问题一起交给模型
      {
        content: extraText,
        msgType: 3,
        objectKey,
        // 同时存一份可显示的地址：刷新后历史消息里的图片气泡靠它渲染
        mediaUrl: accessUrl,
        clientMsgId: newClientMsgId()
      },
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
          if (aiMsg.citedSources.length === 1) {
            playEmotion(EMOTION_RULES.citation())
          }
        },
        onError: (err) => {
          aiMsg.error = err?.msg || '图片识别失败，请换一张更清晰的截图'
          playEmotion('concerned')
        },
        onDone: (d) => {
          aiMsg.replyDurationMs = d?.replyDurationMs
          aiMsg.modelName = d?.modelName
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
    if (!aiMsg.error) {
      await refreshCurrentMessages()
    }
    // previewUrl 由 clearPendingImage 统一释放（发送时附件已清空，这里不再重复处理）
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
  // 用 allSettled 而不是 all：课程下拉、会话列表、形象配置三者互不依赖，
  // 任何一个失败都不该把另外两个一起拖死（曾经 loadAvatar 抛错导致课程下拉恒为空）。
  const settled = await Promise.allSettled([loadAvatar(), loadSessions(), loadCourses()])
  settled.forEach((r, i) => {
    if (r.status === 'rejected') {
      const name = ['loadAvatar', 'loadSessions', 'loadCourses'][i]
      console.warn(`[ai-chat] ${name} 初始化失败`, r.reason)
    }
  })
  // 课程列表兜底重试：首次可能因为 token 未就绪或后端重启而失败，静默补一次
  if (!courseOptions.value.length) {
    try {
      await loadCourses()
    } catch (e) {
      console.warn('[ai-chat] 课程列表重试仍失败', e)
    }
  }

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
    // 消费掉 query，避免刷新页面重复发送；但保留 group，返回工作台时才回得到原分组。
    // 注意用 route.path 而不是写死 '/ai-chat'：本组件既可能挂在 /ai-chat，
    // 也可能作为「数字人陪伴」分组直接渲染在 /student 里，写死会把用户踢出工作台。
    router.replace({
      path: route.path,
      query: route.query.group ? { group: String(route.query.group) } : {}
    })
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
  /* 独立页（/ai-chat）与工作台内嵌（/student?group=companion）共用：
     由父容器决定高度，自己不撑开——内嵌时父级是固定的 100vh 主区 */
  flex: 1;
  height: 100%;
  min-height: 0;
  gap: var(--space-3);
  padding: var(--space-3);
  box-sizing: border-box;
  overflow: hidden;
}

/* 返回按钮：胶囊形轻量按钮，占卡片头部行，不再绝对定位压住头像 */
.avatar-back {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  min-height: 28px;
  padding: 0 var(--space-2);
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--color-text-secondary);
  font-size: var(--text-xs);
  line-height: 1;
  text-decoration: none;
  transition: color 0.15s, background 0.15s, border-color 0.15s, box-shadow 0.15s;
}
.avatar-back:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary-border);
}
.avatar-back:active {
  color: var(--color-primary-active);
  background: var(--color-primary-soft);
}
.avatar-back:focus-visible {
  outline: none;
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}
/* 箭头单独控制位移，悬浮时略微左移，强化「返回」的语义 */
.avatar-back > span[aria-hidden] {
  display: inline-block;
  transition: transform 0.15s;
}
.avatar-back:hover > span[aria-hidden] { transform: translateX(-2px); }

/* ---------- 左侧 ---------- */
.ai-sidebar {
  width: 260px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  background: var(--color-surface);
  border-radius: 10px;
  padding: var(--space-3);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
  /* 会话列表内部滚动，卡片本身不撑高整页 */
  min-height: 0;
  overflow: hidden;
}

.avatar-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  text-align: center;
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--color-border, var(--color-surface-3));
}

/* 头部行：返回按钮右对齐，独占一行，不与头像抢空间 */
.avatar-card__head {
  display: flex;
  justify-content: flex-end;
  align-items: center;
}

/* 形象主体：头像 + 名字 + 欢迎语，垂直居中排列 */
.avatar-card__body {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-1);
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
  border: 2px solid var(--color-border);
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
.avatar-name { font-weight: 600; font-size: var(--text-md); color: var(--color-text-strong); margin: 0; }

/* 形象可点：进入「形象与情绪」页修改。
   悬停时轻微放大 + 加一圈主色描边，给「这里能点」的视觉提示（§5.3）。 */
.avatar-face-link {
  display: inline-block;
  border-radius: 50%;
  transition: transform 0.15s, box-shadow 0.15s;
}
.avatar-face-link:hover { transform: scale(1.04); }
.avatar-face-link:focus-visible {
  outline: none;
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}
.avatar-face-link .avatar-face { margin-bottom: 8px; }
.avatar-name-link {
  display: inline-block;
  text-decoration: none;
  border-radius: var(--radius-sm);
  transition: color 0.15s;
}
.avatar-name-link:hover { color: var(--color-primary); text-decoration: underline; }
.avatar-name-link:focus-visible {
  outline: none;
  box-shadow: 0 0 0 2px var(--color-primary-soft);
}
.avatar-greeting {
  margin: 0;
  font-size: var(--text-xs);
  color: var(--color-muted);
  line-height: 1.6;
  padding: 0 var(--space-2);
}

/* 图片搜题：隐藏原生 file input，用相机按钮触发 */
.visually-hidden-input {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: calc(-1 * var(--space-1));
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
  border: 0;
}
.image-btn { margin-left: auto; }

/* 待发送图片：贴在输入框上方，可移除 */
.pending-image {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-2);
  padding: var(--space-2);
  border: 1px solid var(--color-border, var(--color-border));
  border-radius: var(--radius-md, 10px);
  background: var(--color-surface-muted, var(--color-surface-2));
}
.pending-image img {
  width: 56px;
  height: 56px;
  flex: 0 0 56px;
  object-fit: cover;
  border-radius: var(--radius-sm, 6px);
  border: 1px solid var(--color-border, var(--color-border));
}
.pending-image-meta {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
}
.pending-image-name {
  font-size: var(--text-sm, 13px);
  color: var(--color-text-strong);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.pending-image-tip {
  font-size: var(--text-xs, 12px);
  color: var(--color-muted);
}
.pending-image-del { margin-left: auto; }

.new-session-btn { width: 100%; }

.session-list {
  flex: 1;
  overflow-y: auto;
  margin: 0 calc(-1 * var(--space-2));
}

.session-item {
  position: relative;
  padding: var(--space-2) var(--space-2);
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.15s;
  margin-bottom: 4px;
}
.session-item:hover { background: var(--color-surface-2); }
.session-item.active { background: var(--color-primary-soft); }

/* 删除按钮：默认隐藏，悬停或键盘聚焦时才出现，降低误触概率 */
.session-del {
  position: absolute;
  top: 8px;
  right: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  padding: 0;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--color-muted);
  font-size: var(--text-sm);
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.15s, color 0.15s, background 0.15s;
}
.session-item:hover .session-del,
.session-del:focus-visible { opacity: 1; }
.session-del:hover { color: var(--color-danger); background: var(--color-danger-soft); }
.session-del:disabled { cursor: not-allowed; color: var(--color-disabled); }
/* 删除按钮占据右侧空间，标题右移避免文字被按钮压住 */
.session-item .session-title { padding-right: 26px; }

.session-title {
  font-size: var(--text-heading-sm);
  color: var(--color-text-strong);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-bottom: var(--space-1);
}
.session-meta {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--color-muted);
}
.scene-tag { color: var(--color-primary); }

/* ---------- 右侧 ---------- */
.ai-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  background: var(--color-surface);
  border-radius: 10px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
  overflow: hidden;
  min-width: 0;
  /* 让 .message-area 的 flex:1 有参照高度，消息区内部滚动、
     输入框固定在底部，整页不随浏览器滚动 */
  min-height: 0;
}

.ai-main-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-3) var(--space-4);
  border-bottom: 1px solid var(--color-surface-3);
}
.header-left { display: flex; align-items: center; gap: 8px; }
.header-title { margin: 0; font-size: var(--text-md); color: var(--color-text-strong); }

.message-area {
  flex: 1;
  overflow-y: auto;
  padding: var(--space-4);
  background: var(--color-surface-2);
}

.empty-hint {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--color-muted);
}
.empty-emoji { font-size: 46px; margin-bottom: 10px; }
.empty-title { font-size: 16px; color: var(--color-text-strong); margin: 0 0 6px; }
.empty-desc { font-size: var(--text-xs); margin: 0 0 18px; }

.quick-asks { display: flex; flex-direction: column; gap: 8px; width: 320px; }
.quick-item {
  padding: var(--space-2) var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 8px;
  font-size: var(--text-sm);
  cursor: pointer;
  text-align: left;
}
.quick-item:hover { border-color: var(--color-primary); color: var(--color-primary); }

.msg-row { display: flex; margin-bottom: 14px; }
.msg-row.from-user { justify-content: flex-end; }
.msg-row.from-ai { justify-content: flex-start; }

.msg-bubble {
  max-width: 76%;
  padding: var(--space-2) var(--space-3);
  border-radius: 10px;
  font-size: var(--text-sm);
  line-height: 1.7;
  word-break: break-word;
}
.from-user .msg-bubble { background: var(--color-primary); color: var(--color-surface); }
.from-ai .msg-bubble { background: var(--color-surface); color: var(--color-text-strong); border: 1px solid var(--color-surface-3); }

.msg-content :deep(.code-block) {
  background: var(--color-surface-2);
  border-radius: 6px;
  padding: var(--space-2);
  margin: 8px 0;
  overflow-x: auto;
  font-size: var(--text-sm);
  font-family: Consolas, Monaco, monospace;
}
.from-user .msg-content :deep(.code-block) { background: rgba(255, 255, 255, 0.18); }

/* ---------- Markdown 渲染样式 ---------- */
.msg-content :deep(.md-p) {
  margin: 0 0 8px;
}
.msg-content :deep(.md-p:last-child) { margin-bottom: 0; }

.msg-content :deep(.md-h) {
  margin: var(--space-3) 0 var(--space-2);
  font-weight: 600;
  line-height: 1.4;
}
.msg-content :deep(.md-h:first-child) { margin-top: 0; }
.msg-content :deep(.md-h1) { font-size: var(--text-md); }
.msg-content :deep(.md-h2) { font-size: 16px; }
.msg-content :deep(.md-h3) { font-size: var(--text-md); }
.msg-content :deep(.md-h4) { font-size: 14px; }

.msg-content :deep(.md-list) {
  margin: var(--space-2) 0;
  padding-left: var(--space-4);
}
.msg-content :deep(.md-list li) {
  margin: var(--space-1) 0;
  line-height: 1.65;
}

.msg-content :deep(.md-quote) {
  margin: 8px 0;
  padding: var(--space-2) var(--space-2);
  border-left: 3px solid var(--color-border-strong);
  background: var(--color-surface-2);
  color: var(--color-text-secondary);
  border-radius: 0 4px 4px 0;
}

.msg-content :deep(.md-hr) {
  border: none;
  border-top: 1px solid var(--color-surface-3);
  margin: var(--space-3) 0;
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
  margin: var(--space-3) 0 var(--space-2);
  font-weight: 600;
  line-height: 1.4;
  color: var(--color-text-strong);
}
.msg-content :deep(h1:first-child),
.msg-content :deep(h2:first-child),
.msg-content :deep(h3:first-child) { margin-top: 0; }
.msg-content :deep(h1) { font-size: var(--text-md); }
.msg-content :deep(h2) { font-size: 16px; }
.msg-content :deep(h3) { font-size: var(--text-md); }
.msg-content :deep(h4),
.msg-content :deep(h5),
.msg-content :deep(h6) { font-size: 14px; }

.msg-content :deep(ul),
.msg-content :deep(ol) {
  margin: var(--space-2) 0;
  padding-left: var(--space-4);
}
.msg-content :deep(li) {
  margin: var(--space-1) 0;
  line-height: 1.7;
}
.msg-content :deep(li > p) { margin: 0 0 4px; }

.msg-content :deep(blockquote) {
  margin: 8px 0;
  padding: var(--space-2) var(--space-3);
  border-left: 3px solid var(--color-border-strong);
  background: var(--color-surface-2);
  color: var(--color-text-secondary);
  border-radius: 0 4px 4px 0;
}
.msg-content :deep(blockquote p) { margin: 0; }

/* 表格：AI 回答里常用于对比 */
.msg-content :deep(table) {
  border-collapse: collapse;
  margin: var(--space-2) 0;
  font-size: var(--text-sm);
  display: block;
  overflow-x: auto;
  max-width: 100%;
}
.msg-content :deep(th),
.msg-content :deep(td) {
  border: 1px solid var(--color-border);
  padding: var(--space-2) var(--space-2);
  text-align: left;
  line-height: 1.6;
}
.msg-content :deep(th) {
  background: var(--color-surface-2);
  font-weight: 600;
  color: var(--color-text-strong);
}
.msg-content :deep(tr:nth-child(even) td) { background: var(--color-surface-2); }

.msg-content :deep(pre) {
  background: var(--color-surface-2);
  border-radius: 6px;
  padding: var(--space-2) var(--space-3);
  margin: 8px 0;
  overflow-x: auto;
  font-size: var(--text-sm);
  line-height: 1.55;
  font-family: Consolas, Monaco, monospace;
}
.msg-content :deep(pre code) {
  background: none;
  padding: 0;
  color: inherit;
}
.msg-content :deep(code) {
  background: var(--color-surface-3);
  border-radius: 3px;
  padding: var(--space-1) var(--space-1);
  font-size: var(--text-sm);
  font-family: Consolas, Monaco, monospace;
  color: #c7254e;
}

.msg-content :deep(strong) { font-weight: 600; }
.msg-content :deep(em) { font-style: italic; }
.msg-content :deep(del) { color: var(--color-muted); }

/* ---------- KaTeX 公式 ---------- */
.msg-content :deep(.katex) {
  font-size: 1.02em;
}
.msg-content :deep(.katex-display) {
  margin: var(--space-2) 0;
  overflow-x: auto;
  overflow-y: hidden;
  padding: 4px 0;
}

/* 公式渲染失败时的兜底样式 */
.msg-content :deep(.math-error) {
  color: var(--color-warning);
  background: var(--color-warning-soft);
}

.msg-content :deep(.inline-code) {
  background: var(--color-surface-3);
  border-radius: 3px;
  padding: var(--space-1) var(--space-1);
  font-size: var(--text-sm);
  font-family: Consolas, Monaco, monospace;
  color: #c7254e;
}
.from-user .msg-content :deep(.inline-code) {
  background: rgba(255, 255, 255, 0.22);
  color: var(--color-surface);
}

.msg-content :deep(strong) { font-weight: 600; }
.msg-content :deep(em) { font-style: italic; }

.cursor {
  display: inline-block;
  animation: blink 1s steps(1) infinite;
  color: var(--color-primary);
}
@keyframes blink { 50% { opacity: 0; } }

.msg-citations {
  margin-top: var(--space-2);
  padding-top: 8px;
  border-top: 1px dashed var(--color-surface-3);
}
.citation-label { font-size: var(--text-xs); color: var(--color-muted); margin-bottom: 6px; }

/* 来源计数徽标：区分知识库与网络 */
.cite-count {
  display: inline-block;
  margin-left: var(--space-2);
  padding: 0 var(--space-2);
  border-radius: 8px;
  font-size: 11px;
  line-height: 16px;
}
.cite-count.kb { background: #eaf2ff; color: #5b8def; }
.cite-count.web { background: #fff1e6; color: #e08a3c; }

/* 网络来源的引用项：与知识库在视觉上区分 */
.citation-item.is-web {
  border-left: 2px solid #f0b37e;
  padding-left: var(--space-2);
}
.citation-item.is-kb {
  border-left: 2px solid #a8c4f5;
  padding-left: var(--space-2);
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
  gap: var(--space-1);
  font-size: var(--text-xs);
  color: var(--color-text-secondary);
  margin-bottom: 4px;
}
.citation-snippet {
  color: var(--color-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 260px;
}

.msg-error {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-top: 8px;
  padding: var(--space-2) var(--space-2);
  background: var(--color-danger-soft);
  border-radius: 6px;
  color: var(--color-danger);
  font-size: var(--text-sm);
}

.msg-actions {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 4px;
}
.typing-dot { color: var(--color-primary); animation: blink 1s steps(1) infinite; }

.input-area {
  border-top: 1px solid var(--color-surface-3);
  padding: var(--space-3) var(--space-4) var(--space-3);
}
.input-area :deep(.el-textarea__inner) { font-size: var(--text-sm); }

/* 输入框上方的课程 / 知识库切换条 */
.kb-switch-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding-bottom: var(--space-2);
  margin-bottom: var(--space-2);
  border-bottom: 1px dashed var(--color-surface-3);
}
.kb-switch-label { font-size: var(--text-xs); color: var(--color-muted); flex-shrink: 0; }
.kb-switch-select { width: 240px; }
.kb-switch-tip { font-size: var(--text-xs); color: var(--color-disabled); }

.input-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 8px;
}
.input-hint { font-size: var(--text-xs); color: var(--color-muted); }

.form-tip { font-size: var(--text-xs); color: var(--color-warning); margin-top: 4px; line-height: 1.5; }
</style>
