<!--
  日志管理 —— 页面规范示范页（PPT 全量落地）
  -----------------------------------------------------------------------------
  本页作为后续所有管理类页面的样板，覆盖：
    · 原则一 一致性：标题/表单/表格/分页 全部复用全局组件与 token
    · 原则二 层级：28px 页面标题 → 20px Tab → 16px 区块 → 14px 正文 → 12px 辅助
    · 原则三 栅格：es-page 统一内边距，筛选栏用 flex 对齐，不用绝对定位
    · 原则四 对比度：状态标签用 es-tag（文字 + 颜色双通道），正文深灰
    · 原则五 反馈：查询按钮 loading、表格 loading 骨架、成功/失败有文案
    · 坑 3 四态：每个 Tab 都覆盖 加载 / 空 / 错误 / 正常 四态
    · 坑 4 无障碍：label 绑定、alt、Tab 可达、可点区域 ≥44px、aria-live
    · 日志规范：操作日志列与 docs 字段表一一对应；运行日志支持 traceId 检索
  -----------------------------------------------------------------------------
-->
<template>
  <div class="es-page">
    <PageHeader
      title="日志管理"
      description="查询登录日志、操作日志与运行日志。运行日志支持用响应头 X-Trace-Id 串联同一次请求。"
      :breadcrumb="breadcrumb"
      back-to="/admin"
      back-text="返回工作台" />

    <section class="es-card es-card--flush">
      <el-tabs v-model="activeTab" class="log-tabs" @tab-change="onTabChange">
        <!-- ==================== 登录日志 ==================== -->
        <el-tab-pane label="登录日志" name="login">
          <FilterBar :loading="login.loading" @submit="searchLogin" @reset="resetLogin">
            <FilterField label="账号" for-id="filter-login-account" hint="支持工号或学号前缀匹配">
              <el-input
                id="filter-login-account"
                v-model="loginQuery.account"
                placeholder="如 T20002"
                clearable
                class="w-200"
                @keyup.enter="searchLogin" />
            </FilterField>
            <FilterField label="登录结果" for-id="filter-login-result">
              <el-select id="filter-login-result" v-model="loginQuery.loginResult" placeholder="全部" clearable class="w-160">
                <el-option label="成功" :value="1" />
                <el-option label="失败" :value="0" />
              </el-select>
            </FilterField>
            <FilterField label="TraceId" for-id="filter-login-trace" hint="按链路ID精确匹配，也可直接点击表格中的值">
              <el-input
                id="filter-login-trace"
                v-model="loginQuery.traceId"
                placeholder="如 a1b2c3d4e5f60718"
                clearable
                class="w-220"
                @keyup.enter="searchLogin" />
            </FilterField>
          </FilterBar>

          <div class="table-wrap">
            <LoadingSkeleton v-if="login.loading && !login.list.length" variant="table" :rows="6" :columns="6" />

            <ErrorState
              v-else-if="login.error && !login.list.length"
              :message="login.error"
              @retry="fetchLogin" />

            <EmptyState
              v-else-if="!login.list.length"
              title="暂无登录记录"
              description="当前筛选条件下没有登录日志。可以调整账号或结果筛选后重试。"
              action-text="重置筛选"
              @action="resetLogin" />

            <el-table v-else :data="login.list" :row-key="(r) => r.id" stripe>
              <el-table-column prop="account" label="账号" min-width="130" />
              <el-table-column label="登录方式" min-width="120">
                <template #default="{ row }">{{ loginTypeMap[row.loginType] || '未知方式' }}</template>
              </el-table-column>
              <el-table-column label="结果" width="110">
                <template #default="{ row }">
                  <!-- 状态 = 颜色 + 文字（坑 2：不只靠红绿传达） -->
                  <span class="es-tag" :class="row.loginResult === 1 ? 'es-tag--success' : 'es-tag--danger'">
                    {{ row.loginResult === 1 ? '成功' : '失败' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="失败原因" min-width="180">
                <template #default="{ row }">
                  <span v-if="row.failReason" class="cell-ellipsis" :title="row.failReason">{{ row.failReason }}</span>
                  <span v-else class="cell-empty">—</span>
                </template>
              </el-table-column>
              <el-table-column label="TraceId" min-width="160">
                <!-- 与「操作日志」同一套交互：有值可点，历史数据为空显示 — -->
                <template #default="{ row }">
                  <el-button
                    v-if="row.traceId"
                    link
                    type="primary"
                    class="trace-link mono"
                    @click="jumpToRuntime(row.traceId, row.createTime)">
                    <span class="cell-ellipsis" :title="row.traceId">{{ row.traceId }}</span>
                  </el-button>
                  <span v-else class="cell-empty">—</span>
                </template>
              </el-table-column>
              <el-table-column prop="ip" label="IP" min-width="140" />
              <el-table-column label="时间" min-width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
            </el-table>
          </div>

          <div v-if="login.list.length" class="pager">
            <el-pagination
              v-model:current-page="loginQuery.page"
              v-model:page-size="loginQuery.size"
              :total="login.total"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next"
              background
              @current-change="fetchLogin"
              @size-change="onLoginSize" />
          </div>
        </el-tab-pane>

        <!-- ==================== 操作日志 ==================== -->
        <el-tab-pane label="操作日志" name="operation">
          <FilterBar :loading="op.loading" @submit="searchOperation" @reset="resetOperation">
            <FilterField label="操作标题" for-id="filter-op-title" hint="按标题模糊匹配，如「发布学习计划」">
              <el-input
                id="filter-op-title"
                v-model="opQuery.title"
                placeholder="如 发布学习计划"
                clearable
                class="w-240"
                @keyup.enter="searchOperation" />
            </FilterField>
            <FilterField label="业务类型" for-id="filter-op-type">
              <el-select id="filter-op-type" v-model="opQuery.businessType" placeholder="全部" clearable class="w-160">
                <el-option v-for="(label, value) in businessTypeMap" :key="value" :label="label" :value="Number(value)" />
              </el-select>
            </FilterField>
            <FilterField label="TraceId" for-id="filter-op-trace" hint="按链路ID精确匹配，也可直接点击表格中的值">
              <el-input
                id="filter-op-trace"
                v-model="opQuery.traceId"
                placeholder="如 a1b2c3d4e5f60718"
                clearable
                class="w-220"
                @keyup.enter="searchOperation" />
            </FilterField>
          </FilterBar>

          <div class="table-wrap">
            <LoadingSkeleton v-if="op.loading && !op.list.length" variant="table" :rows="6" :columns="8" />

            <ErrorState
              v-else-if="op.error && !op.list.length"
              :message="op.error"
              @retry="fetchOperation" />

            <EmptyState
              v-else-if="!op.list.length"
              title="暂无操作记录"
              description="只有标注了 @OperationLog 且成功调用的写接口会产生操作日志。可调整标题或类型后重试。"
              action-text="重置筛选"
              @action="resetOperation" />

            <el-table v-else :data="op.list" :row-key="(r) => r.id" stripe>
              <el-table-column prop="title" label="操作标题" min-width="150" />
              <el-table-column label="类型" width="100">
                <template #default="{ row }">
                  <span class="es-tag es-tag--neutral">{{ businessTypeMap[row.businessType] || '其他' }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="requestMethod" label="方法" width="100" />
              <el-table-column label="TraceId" min-width="160">
                <template #default="{ row }">
                  <el-button
                    v-if="row.traceId"
                    link
                    type="primary"
                    class="trace-link mono"
                    @click="jumpToRuntime(row.traceId, row.createTime)">
                    <span class="cell-ellipsis" :title="row.traceId">{{ row.traceId }}</span>
                  </el-button>
                  <span v-else class="cell-empty">—</span>
                </template>
              </el-table-column>
              <el-table-column label="请求地址" min-width="200">
                <template #default="{ row }">
                  <span class="cell-ellipsis mono" :title="row.requestUrl">{{ row.requestUrl }}</span>
                </template>
              </el-table-column>
              <el-table-column label="操作人" min-width="100">
                <template #default="{ row }">
                  <span v-if="row.userId">{{ row.userId }}</span>
                  <span v-else class="cell-empty">匿名</span>
                </template>
              </el-table-column>
              <el-table-column prop="ip" label="IP" min-width="140" />
              <el-table-column label="结果" width="100">
                <template #default="{ row }">
                  <span class="es-tag" :class="row.status === 1 ? 'es-tag--success' : 'es-tag--danger'">
                    {{ row.status === 1 ? '成功' : '异常' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="耗时" width="100" align="right">
                <template #default="{ row }">
                  <!-- 慢请求用语义色提示，但保留数值与单位文本 -->
                  <span :class="{ 'text-warning': Number(row.costTime) > 1000 }">{{ row.costTime }} ms</span>
                </template>
              </el-table-column>
              <el-table-column label="时间" min-width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="参数" width="90" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="openParam(row)">查看</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div v-if="op.list.length" class="pager">
            <el-pagination
              v-model:current-page="opQuery.page"
              v-model:page-size="opQuery.size"
              :total="op.total"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next"
              background
              @current-change="fetchOperation"
              @size-change="onOpSize" />
          </div>
        </el-tab-pane>

        <!-- ==================== 运行日志 ==================== -->
        <el-tab-pane label="运行日志" name="error">
          <FilterBar :loading="errorState.loading" @submit="fetchErrors" @reset="resetErrors">
            <FilterField label="日志文件" for-id="filter-error-file" hint="默认当前文件；历史文件按天滚动，保留期见提示">
              <el-select
                id="filter-error-file"
                v-model="errorFile"
                filterable
                placeholder="当前日志"
                class="w-280"
                @change="fetchErrors">
                <el-option v-for="f in logFiles" :key="f.name" :label="fileLabel(f)" :value="f.name" />
              </el-select>
            </FilterField>
            <FilterField
              label="关键字 / traceId"
              for-id="filter-error-keyword"
              hint="浏览器响应头 X-Trace-Id 的 16 位值可直接粘贴搜索">
              <el-input
                id="filter-error-keyword"
                v-model="errorKeyword"
                placeholder="关键字或 X-Trace-Id"
                clearable
                class="w-280"
                @keyup.enter="fetchErrors" />
            </FilterField>
            <FilterField label="级别下限" for-id="filter-error-level">
              <el-select id="filter-error-level" v-model="errorLevel" class="w-160" @change="fetchErrors">
                <el-option label="警告及以上" value="WARN" />
                <el-option label="仅错误" value="ERROR" />
                <el-option label="全部级别" value="INFO" />
              </el-select>
            </FilterField>
            <FilterField label="读取行数" for-id="filter-error-limit">
              <el-select id="filter-error-limit" v-model="errorLimit" class="w-160" @change="fetchErrors">
                <el-option label="最后 200 行" :value="200" />
                <el-option label="最后 500 行" :value="500" />
                <el-option label="最后 1000 行" :value="1000" />
              </el-select>
            </FilterField>
          </FilterBar>

          <LoadingSkeleton v-if="errorState.loading && !errorLines" variant="text" :rows="8" />

          <ErrorState
            v-else-if="errorState.error && !errorLines"
            :message="errorState.error"
            @retry="fetchErrors" />

          <EmptyState
            v-else-if="!errorLines"
            :title="emptyTitle"
            :description="emptyDesc"
            :action-text="emptyActionText"
            @action="onEmptyAction" />

          <div v-else class="log-panel">
            <div class="log-panel__bar">
              <span class="es-hint">已读取 {{ lineCount }} 行 · 级别下限 {{ errorLevel }} · 文件 {{ errorFile || '当前' }}</span>
              <button class="copy-btn es-hit" type="button" @click="copyLogs">
                {{ copied ? '已复制' : '复制' }}
              </button>
            </div>
            <pre class="log-panel__body" tabindex="0" aria-label="运行日志内容">{{ errorLines }}</pre>
          </div>
        </el-tab-pane>
      </el-tabs>
    </section>

    <!-- 参数弹窗：可键盘操作，关闭按钮有 aria-label -->
    <el-dialog
      v-model="paramVisible"
      title="请求参数"
      width="min(640px, 92vw)"
      append-to-body
      align-center>
      <p class="es-hint dialog-hint">
        超过 5000 字符会被后端截断；敏感接口（如含密码）已设 saveParam = false，此处为空属正常。
      </p>
      <pre class="dialog-code">{{ currentParam }}</pre>
      <template #footer>
        <el-button @click="paramVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listErrorLines, listLogFiles, locateTrace, pageLoginLog, pageOperationLog } from '@/api/v1/log'
import PageHeader from '@/components/PageHeader.vue'
import FilterBar from '@/components/FilterBar.vue'
import FilterField from '@/components/FilterField.vue'
import EmptyState from '@/components/states/EmptyState.vue'
import ErrorState from '@/components/states/ErrorState.vue'
import LoadingSkeleton from '@/components/states/LoadingSkeleton.vue'

const route = useRoute()
const router = useRouter()

/* 原则一：术语与页面标题、导航项保持一致 */
const loginTypeMap = { 1: '学号密码', 2: '工号密码', 3: '短信验证码' }
const businessTypeMap = { 1: '新增', 2: '修改', 3: '删除', 4: '导出', 5: '其他' }
const TAB_NAMES = ['login', 'operation', 'error']

/* 面包屑：Nav 规范要求「面包屑告诉用户层级路径」 */
const breadcrumb = [
  { text: '工作台', to: '/admin' },
  { text: '权限与系统' },
  { text: '日志管理' }
]

/* Tab 深链：刷新 / 分享链接后仍停留在同一个 Tab（原则五：操作后界面状态不丢） */
const activeTab = ref(TAB_NAMES.includes(route.query.tab) ? route.query.tab : 'login')

/* 统一的三态容器：every tab 都必须有 loading / error / list */
function createSection() {
  return reactive({ loading: false, error: '', list: [], total: 0 })
}

const login = createSection()
const op = createSection()
const errorState = reactive({ loading: false, error: '' })

const loginQuery = reactive({ account: '', loginResult: null, traceId: '', page: 1, size: 10 })
const opQuery = reactive({ title: '', businessType: null, traceId: '', page: 1, size: 10 })

/**
 * 统一把后端返回翻译成 { list, total } 或抛出可读错误。
 * 坑 3：不把 500 原样抛给页面，交给 ErrorState 兜底成「服务暂时不可用」。
 */
function unwrap(res) {
  if (!res || res.code !== 200) {
    throw new Error(res?.msg || `接口返回异常（code=${res?.code ?? 'unknown'}）`)
  }
  return { list: res.data?.list ?? [], total: res.data?.total ?? 0 }
}

async function fetchLogin() {
  login.loading = true
  login.error = ''
  try {
    const data = unwrap(await pageLoginLog(loginQuery))
    login.list = data.list
    login.total = data.total
  } catch (e) {
    login.list = []
    login.total = 0
    login.error = e?.message || String(e)
  } finally {
    login.loading = false
  }
}

async function fetchOperation() {
  op.loading = true
  op.error = ''
  try {
    const data = unwrap(await pageOperationLog(opQuery))
    op.list = data.list
    op.total = data.total
  } catch (e) {
    op.list = []
    op.total = 0
    op.error = e?.message || String(e)
  } finally {
    op.loading = false
  }
}

async function fetchErrors() {
  errorState.loading = true
  errorState.error = ''
  locateState.value = ''
  locateMessage.value = ''
  try {
    const res = await listErrorLines({
      keyword: errorKeyword.value,
      minLevel: errorLevel.value,
      limit: errorLimit.value,
      file: errorFile.value || undefined
    })
    if (res?.code !== 200) throw new Error(res?.msg || '运行日志读取失败')
    errorLines.value = (res.data || []).join('\n')
  } catch (e) {
    errorLines.value = ''
    errorState.error = e?.message || String(e)
  } finally {
    errorState.loading = false
  }
}

/* ---------- 筛选与分页 ---------- */
function searchLogin() { loginQuery.page = 1; fetchLogin() }
function resetLogin() {
  loginQuery.account = ''
  loginQuery.loginResult = null
  loginQuery.traceId = ''
  loginQuery.page = 1
  fetchLogin()
}
function onLoginSize(size) { loginQuery.size = size; loginQuery.page = 1; fetchLogin() }

function searchOperation() { opQuery.page = 1; fetchOperation() }
function resetOperation() {
  opQuery.title = ''
  opQuery.businessType = null
  opQuery.traceId = ''
  opQuery.page = 1
  fetchOperation()
}
function onOpSize(size) { opQuery.size = size; opQuery.page = 1; fetchOperation() }

const errorLines = ref('')
const errorKeyword = ref('')
const errorLevel = ref('WARN')
const errorLimit = ref(500)
const errorFile = ref('')
const logFiles = ref([])
const copied = ref(false)

/* 跳转定位状态：EXPIRED 表示文件已过保留期，和「没打日志」要区分开 */
const locateState = ref('')
const locateMessage = ref('')

const emptyTitle = computed(() => {
  if (locateState.value === 'EXPIRED') return '该日期的日志已不存在'
  if (locateState.value === 'NOT_FOUND') return '未找到该链路'
  return '暂无运行日志'
})

const emptyDesc = computed(() => locateMessage.value
  || '当前级别与关键字下没有匹配记录。可切换「全部级别」或清空关键字后重试。')

const emptyActionText = computed(() => (locateState.value ? '查看当前日志' : '查看全部级别'))

function onEmptyAction() {
  if (locateState.value) {
    showCurrentLog()
  } else {
    showAllLevels()
  }
}

/* 当前日志文件名：优先 aitutor.log，其次第一个主文件 */
function currentFileName() {
  return logFiles.value.find((f) => f.name === 'aitutor.log')?.name
    || logFiles.value.find((f) => f.current)?.name
    || ''
}

async function loadFiles() {
  try {
    const res = await listLogFiles()
    if (res?.code !== 200) return
    logFiles.value = res.data || []
    if (!errorFile.value) errorFile.value = currentFileName()
  } catch {
    // 文件列表失败时退回后端默认文件，不阻断日志读取
  }
}

function fileLabel(f) {
  const suffix = f.current ? ' · 当前' : ''
  return `${f.name}${suffix}（${formatSize(f.size)}）`
}

function formatSize(bytes) {
  if (bytes == null) return '—'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

/* 后台 LocalDateTime 是 ISO 字符串，取前 10 位即 yyyy-MM-dd */
function dayOf(time) {
  if (!time) return ''
  return String(time).slice(0, 10)
}

function resetErrors() {
  errorKeyword.value = ''
  errorLevel.value = 'WARN'
  errorLimit.value = 500
  errorFile.value = currentFileName()
  locateState.value = ''
  locateMessage.value = ''
  fetchErrors()
}

function showAllLevels() {
  errorLevel.value = 'INFO'
  fetchErrors()
}

/* 从「已过期 / 未命中」的空态回到当前日志，避免用户卡在历史文件上 */
function showCurrentLog() {
  errorKeyword.value = ''
  errorLevel.value = 'INFO'
  errorFile.value = currentFileName()
  locateState.value = ''
  locateMessage.value = ''
  fetchErrors()
}

/**
 * 从登录/操作日志的 TraceId 跳到运行日志。
 * 日志按天分片，只带关键字跨天会查空，所以把记录时间一起传给后端做定位：
 * FOUND 直接切到命中文件并展示，EXPIRED / NOT_FOUND 给出明确原因。
 */
async function jumpToRuntime(traceId, time) {
  errorKeyword.value = traceId
  // 运行日志默认 WARN 会过滤掉 INFO 业务日志，跳转时切到全部级别
  errorLevel.value = 'INFO'
  activeTab.value = 'error'
  loaded.error = true
  router.replace({ query: { ...route.query, tab: 'error' } })

  if (!logFiles.value.length) await loadFiles()

  errorState.loading = true
  errorState.error = ''
  locateState.value = ''
  locateMessage.value = ''
  try {
    const res = await locateTrace({ traceId, date: dayOf(time) })
    const data = res?.data
    if (res?.code !== 200 || !data) throw new Error(res?.msg || '定位运行日志失败')
    if (data.state === 'FOUND') {
      errorFile.value = data.file
      errorLines.value = (data.lines || []).join('\n')
      ElMessage.success(`已定位到 ${data.file}，共 ${data.lines?.length || 0} 行`)
    } else {
      errorLines.value = ''
      locateState.value = data.state
      locateMessage.value = data.message
      if (data.state === 'EXPIRED') {
        ElMessage.warning(data.message)
      } else {
        ElMessage.info(data.message)
      }
    }
  } catch (e) {
    errorLines.value = ''
    locateState.value = 'NOT_FOUND'
    locateMessage.value = e?.message || String(e)
  } finally {
    errorState.loading = false
  }
}

const lineCount = computed(() => (errorLines.value ? errorLines.value.split('\n').length : 0))

async function copyLogs() {
  try {
    await navigator.clipboard.writeText(errorLines.value)
    copied.value = true
    ElMessage.success('运行日志已复制到剪贴板')
    setTimeout(() => { copied.value = false }, 1500)
  } catch {
    ElMessage.warning('浏览器拒绝了复制请求，请手动选中日志内容复制')
  }
}

/* ---------- 参数弹窗 ---------- */
const paramVisible = ref(false)
const currentParam = ref('')

function openParam(row) {
  currentParam.value = row.requestParam || '该接口未记录参数（可能设置了 saveParam = false，或参数无法序列化）'
  paramVisible.value = true
}

/* ---------- Tab 懒加载 + 深链同步 ---------- */
const loaded = reactive({ login: false, operation: false, error: false })

function ensureLoaded(name) {
  if (loaded[name]) return
  loaded[name] = true
  if (name === 'login') fetchLogin()
  if (name === 'operation') fetchOperation()
  if (name === 'error') {
    loadFiles()
    fetchErrors()
  }
}

function onTabChange(name) {
  // 同步到 URL：刷新不丢 Tab，也方便直接分享「操作日志」链接
  router.replace({ query: { ...route.query, tab: name } })
  ensureLoaded(name)
}

/* 兼容后端 LocalDateTime 的 ISO 字符串 */
function formatTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').replace(/\.\d+$/, '')
}

onMounted(() => ensureLoaded(activeTab.value))
</script>

<style scoped>
/* 宽度按内容语义给，不写 800px 这种明显过大的值（坑：输入框宽度贴合预期内容） */
.w-160 { width: 160px; }
.w-200 { width: 200px; }
.w-220 { width: 220px; }
.w-240 { width: 240px; }
.w-280 { width: 280px; }

.trace-link {
  max-width: 100%;
  padding: 0;
  height: auto;
}

.trace-link .cell-ellipsis {
  max-width: 150px;
}

.log-tabs {
  padding: 0 var(--space-4) var(--space-4);
}

.log-tabs :deep(.el-tabs__header) {
  margin-bottom: var(--space-3);
}

.table-wrap {
  min-height: 160px;
}

.cell-ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
}

.mono {
  font-family: var(--font-mono);
  font-size: var(--text-xs);
}

.cell-empty {
  color: var(--color-placeholder);
}

.text-warning {
  color: var(--color-warning);
  font-weight: var(--weight-medium);
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--space-3);
}

/* 运行日志面板：深色底是为了区分类似终端的只读文本区，仍保证对比度 ≥ 4.5:1 */
.log-panel {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  overflow: hidden;
}

.log-panel__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-3);
  background: var(--color-surface-2);
  border-bottom: 1px solid var(--color-border);
}

.copy-btn {
  border: 1px solid var(--color-border-strong);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  border-radius: var(--radius-md);
  padding: 0 var(--space-3);
  font-size: var(--text-xs);
  font-family: inherit;
  cursor: pointer;
}

.copy-btn:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.log-panel__body {
  margin: 0;
  padding: var(--space-4);
  max-height: 62vh;
  overflow: auto;
  background: var(--color-code-bg);
  color: var(--color-code-text);
  font-size: var(--text-xs);
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-all;
}

.log-panel__body:focus-visible {
  outline: 2px solid var(--color-focus-ring);
  outline-offset: -2px;
}

.dialog-hint {
  margin-bottom: var(--space-2);
}

.dialog-code {
  margin: 0;
  padding: var(--space-3);
  max-height: 50vh;
  overflow: auto;
  background: var(--color-surface-2);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  font-size: var(--text-xs);
  line-height: var(--leading-normal);
  white-space: pre-wrap;
  word-break: break-all;
}

/* 手机：筛选区纵向堆叠，输入框占满宽度不横向滚动 */
@media (max-width: 639px) {
  .log-tabs {
    padding: 0 var(--space-3) var(--space-3);
  }

  .w-160,
  .w-200,
  .w-220,
  .w-240,
  .w-280 {
    width: 100%;
  }

  .pager {
    justify-content: center;
  }
}
</style>