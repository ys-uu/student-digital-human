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
    · 审计：操作/登录日志支持时间范围、操作人、结果、IP 过滤
    · 运行日志：结构化条目 + 检索完整性提示 + 加载更早
  -----------------------------------------------------------------------------
-->
<template>
  <div class="es-page">
    <PageHeader
      title="日志管理"
      :breadcrumb="breadcrumb"
      back-to="/admin"
      />

    <section class="es-card es-card--flush">
      <el-tabs v-model="activeTab" class="log-tabs" @tab-change="onTabChange">
        <!-- ==================== 登录日志 ==================== -->
        <el-tab-pane label="登录日志" name="login">
          <FilterBar :loading="login.loading" @submit="searchLogin" @reset="resetLogin">
            <FilterField label="账号" for-id="filter-login-account">
              <el-input
                id="filter-login-account"
                v-model="loginQuery.account"
                placeholder="如 T20002"
                clearable
                class="w-180"
                @keyup.enter="searchLogin" />
            </FilterField>
            <FilterField label="登录结果" for-id="filter-login-result">
              <el-select id="filter-login-result" v-model="loginQuery.loginResult" placeholder="全部" clearable class="w-140">
                <el-option label="成功" :value="1" />
                <el-option label="失败" :value="0" />
              </el-select>
            </FilterField>
            <FilterField label="TraceId" for-id="filter-login-trace">
              <el-input
                id="filter-login-trace"
                v-model="loginQuery.traceId"
                placeholder="如 a1b2c3d4e5f60718"
                clearable
                class="w-200"
                @keyup.enter="searchLogin" />
            </FilterField>
            <FilterField label="IP" for-id="filter-login-ip">
              <el-input
                id="filter-login-ip"
                v-model="loginQuery.ip"
                placeholder="如 127.0.0.1"
                clearable
                class="w-160"
                @keyup.enter="searchLogin" />
            </FilterField>
            <FilterField label="时间范围" for-id="filter-login-range">
              <el-date-picker
                id="filter-login-range"
                v-model="loginRange"
                type="datetimerange"
                value-format="YYYY-MM-DD HH:mm:ss"
                range-separator="至"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                class="w-360" />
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
              description="当前筛选条件下没有登录日志。可以调整账号、结果或时间范围后重试。"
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
            <FilterField label="操作标题" for-id="filter-op-title">
              <el-input
                id="filter-op-title"
                v-model="opQuery.title"
                placeholder="如 发布学习计划"
                clearable
                class="w-200"
                @keyup.enter="searchOperation" />
            </FilterField>
            <FilterField label="业务类型" for-id="filter-op-type">
              <el-select id="filter-op-type" v-model="opQuery.businessType" placeholder="全部" clearable class="w-130">
                <el-option v-for="(label, value) in businessTypeMap" :key="value" :label="label" :value="Number(value)" />
              </el-select>
            </FilterField>
            <FilterField label="操作人账号" for-id="filter-op-operator">
              <el-input
                id="filter-op-operator"
                v-model="opQuery.operatorAccount"
                placeholder="学号/工号，如 S2024001"
                clearable
                class="w-180"
                @keyup.enter="searchOperation" />
            </FilterField>
            <FilterField label="结果" for-id="filter-op-status">
              <el-select id="filter-op-status" v-model="opQuery.status" placeholder="全部" clearable class="w-130">
                <el-option label="成功" :value="1" />
                <el-option label="异常" :value="0" />
              </el-select>
            </FilterField>
            <FilterField label="TraceId" for-id="filter-op-trace">
              <el-input
                id="filter-op-trace"
                v-model="opQuery.traceId"
                placeholder="如 a1b2c3d4e5f60718"
                clearable
                class="w-200"
                @keyup.enter="searchOperation" />
            </FilterField>
            <FilterField label="时间范围" for-id="filter-op-range">
              <el-date-picker
                id="filter-op-range"
                v-model="opRange"
                type="datetimerange"
                value-format="YYYY-MM-DD HH:mm:ss"
                range-separator="至"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                class="w-360" />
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
              description="只有标注了 @OperationLog 且成功调用的写接口会产生操作日志。可调整标题、操作人或时间范围后重试。"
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
              <el-table-column label="操作人" min-width="130">
                <!-- 账号可读：登录态显示学号/工号，鼠标悬停可看用户 ID；匿名接口（如账号激活）也记账号 -->
                <template #default="{ row }">
                  <span
                    v-if="row.operatorAccount"
                    :title="row.userId ? `用户 ID ${row.userId}` : '登录前接口，无用户 ID'">{{ row.operatorAccount }}</span>
                  <span v-else-if="row.userId" class="cell-empty">{{ row.userId }}</span>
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
          <FilterBar :loading="errorState.loading" @submit="searchErrors" @reset="resetErrors">
            <!-- 首屏只留「不知道问题在哪也能用」的模糊入口 -->
            <FilterField label="关键字 / traceId" for-id="filter-error-keyword">
              <el-input
                id="filter-error-keyword"
                v-model="errorKeyword"
                placeholder="关键字或 X-Trace-Id"
                clearable
                class="w-240"
                @keyup.enter="searchErrors" />
            </FilterField>
            <FilterField label="日期" for-id="filter-error-date">
              <el-date-picker
                id="filter-error-date"
                v-model="errorDate"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="全部日期"
                clearable
                class="w-160"
                @change="fetchErrors()" />
            </FilterField>
            <FilterField label="级别下限" for-id="filter-error-level">
              <el-select id="filter-error-level" v-model="errorLevel" class="w-140" @change="fetchErrors()">
                <el-option label="警告及以上" value="WARN" />
                <el-option label="仅错误" value="ERROR" />
                <el-option label="全部级别" value="INFO" />
              </el-select>
            </FilterField>
            <FilterField label="时间范围" for-id="filter-error-range">
              <el-date-picker
                id="filter-error-range"
                v-model="errorRange"
                type="datetimerange"
                value-format="YYYY-MM-DD HH:mm:ss"
                range-separator="至"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                class="w-360" />
            </FilterField>

            <!-- 二次收敛：定位到可疑日志后按字段扩散，默认收起 -->
            <div v-show="advancedOpen" class="advanced-filter">
              <FilterField label="日志文件" for-id="filter-error-file">
                <el-select
                  id="filter-error-file"
                  v-model="errorFile"
                  filterable
                  placeholder="当前日志"
                  class="w-240"
                  @change="fetchErrors()">
                  <el-option v-for="f in logFiles" :key="f.name" :label="fileLabel(f)" :value="f.name" />
                </el-select>
              </FilterField>
              <FilterField label="日志组件" for-id="filter-error-logger">
                <el-select
                  id="filter-error-logger"
                  v-model="errorLogger"
                  filterable
                  allow-create
                  default-first-option
                  clearable
                  :placeholder="facetPlaceholder"
                  class="w-240"
                  @change="fetchErrors()">
                  <el-option
                    v-for="o in loggerOptions"
                    :key="o.value"
                    :label="loggerLabel(o)"
                    :value="o.value" />
                </el-select>
              </FilterField>
              <FilterField label="线程" for-id="filter-error-thread">
                <el-select
                  id="filter-error-thread"
                  v-model="errorThread"
                  filterable
                  allow-create
                  default-first-option
                  clearable
                  :placeholder="facetPlaceholder"
                  class="w-200"
                  @change="fetchErrors()">
                  <el-option
                    v-for="o in threadOptions"
                    :key="o.value"
                    :label="facetLabel(o)"
                    :value="o.value" />
                </el-select>
              </FilterField>
              <FilterField label="异常类型" for-id="filter-error-exception">
                <el-select
                  id="filter-error-exception"
                  v-model="errorExceptionType"
                  filterable
                  allow-create
                  default-first-option
                  clearable
                  :placeholder="facetPlaceholder"
                  class="w-200"
                  @change="fetchErrors()">
                  <el-option
                    v-for="o in exceptionOptions"
                    :key="o.value"
                    :label="exceptionLabel(o)"
                    :value="o.value" />
                </el-select>
              </FilterField>
              <FilterField label="只看异常" for-id="filter-error-only-exception">
                <el-switch
                  id="filter-error-only-exception"
                  v-model="errorOnlyException"
                  aria-label="只看异常"
                  @change="fetchErrors()" />
              </FilterField>
              <FilterField label="读取条数" for-id="filter-error-limit">
                <el-select id="filter-error-limit" v-model="errorLimit" class="w-140" @change="fetchErrors()">
                  <el-option label="100 条" :value="100" />
                  <el-option label="200 条" :value="200" />
                  <el-option label="500 条" :value="500" />
                </el-select>
              </FilterField>
            </div>

            <template #extra>
              <el-button :disabled="errorState.loading" @click="advancedOpen = !advancedOpen">
                {{ advancedLabel }}
              </el-button>
            </template>
          </FilterBar>

          <!-- 折叠后仍能看到当前生效的高级条件，点一下即可清除 -->
          <div v-if="activeChips.length" class="filter-chips">
            <span class="filter-chips__label">已生效：</span>
            <button
              v-for="chip in activeChips"
              :key="chip.key"
              type="button"
              class="filter-chip"
              :aria-label="`清除筛选：${chip.label}${chip.value ? ' ' + chip.value : ''}`"
              @click="clearChip(chip.key)">
              {{ chip.label }}<template v-if="chip.value">：{{ chip.value }}</template>
              <span class="filter-chip__close" aria-hidden="true">✕</span>
            </button>
          </div>

          <LoadingSkeleton v-if="errorState.loading && !hasResult" variant="text" :rows="8" />

          <ErrorState
            v-else-if="errorState.error && !hasResult"
            :message="errorState.error"
            @retry="fetchErrors()" />

          <EmptyState
            v-else-if="!hasResult"
            :title="emptyTitle"
            :description="emptyDesc"
            :action-text="emptyActionText"
            @action="onEmptyAction" />

          <div v-else class="log-panel">
            <div class="log-panel__bar">
              <span class="es-hint">
                <template v-if="locateLines.length">
                  定位结果 {{ locateLines.length }} 行 · 文件 {{ errorFile || '当前' }}
                </template>
                <template v-else>
                  命中 {{ errorResult?.totalMatched ?? 0 }} 条 · 已显示 {{ errorEntries.length }} 条
                  · 扫描 {{ scannedCount }} 个文件<template v-if="errorResult?.skippedFiles"> · 跳过 {{ errorResult.skippedFiles }} 个</template>
                </template>
              </span>
              <span class="log-panel__actions">
                <button
                  v-if="errorResult?.truncated && !locateLines.length"
                  class="copy-btn es-hit"
                  type="button"
                  :disabled="errorState.loading"
                  @click="loadEarlier">
                  加载更早
                </button>
                <button class="copy-btn es-hit" type="button" @click="copyLogs">
                  {{ copied ? '已复制' : '复制' }}
                </button>
              </span>
            </div>

            <!-- 定位结果沿用整块文本：一次链路的所有行放在一起更好读，异常行同样高亮 -->
            <div v-if="locateLines.length" class="log-panel__body" tabindex="0" aria-label="运行日志内容">
              <div
                v-for="(line, lineIdx) in locateLines"
                :key="lineIdx"
                class="stack-line"
                :class="stackLineClass(line)">{{ line }}</div>
            </div>

            <!-- 常规检索按条目渲染：堆栈可折叠，不会被分页切断 -->
            <ul v-else class="log-list" aria-label="运行日志列表">
              <li
                v-for="(entry, idx) in errorEntries"
                :key="logKey(entry, idx)"
                class="log-item"
                :class="`log-item--${(entry.level || '').toLowerCase()}`">
                <div class="log-item__head">
                  <span class="log-level" :class="`log-level--${(entry.level || '').toLowerCase()}`">{{ entry.level }}</span>
                  <span class="log-time">{{ entry.time }}</span>
                  <span class="log-meta">[{{ entry.thread }}] [{{ entry.traceId || '-' }}]</span>
                  <span class="log-logger" :title="entry.logger">{{ entry.logger }}</span>
                </div>
                <div class="log-item__msg">{{ entry.message }}</div>
                <!-- 单条快捷筛选：排障时不用手敲线程名或 36 个字符的 logger -->
                <div class="log-item__ops">
                  <button
                    v-if="entry.traceId"
                    class="copy-btn"
                    type="button"
                    @click="filterByTraceId(entry.traceId)">
                    只看此 TraceId
                  </button>
                  <button
                    v-if="entry.thread"
                    class="copy-btn"
                    type="button"
                    @click="filterByThread(entry.thread)">
                    只看此线程
                  </button>
                  <button
                    v-if="entry.logger"
                    class="copy-btn"
                    type="button"
                    @click="filterByLogger(entry.logger)">
                    只看此 Logger
                  </button>
                  <button
                    v-if="exceptionClassOf(entry)"
                    class="copy-btn"
                    type="button"
                    @click="copyExceptionClass(entry)">
                    复制异常类
                  </button>
                </div>
                <button
                  v-if="entry.stack && entry.stack.length"
                  class="copy-btn log-item__toggle es-hit"
                  type="button"
                  @click="toggleStack(idx)">
                  {{ expanded[idx] ? '收起堆栈' : `展开堆栈${stackHint(entry)}` }}
                </button>
                <!-- 堆栈逐行着色：异常声明行红色加粗，业务栈帧加亮，框架栈帧保持弱化 -->
                <div v-if="expanded[idx]" class="log-item__stack">
                  <div
                    v-for="(line, lineIdx) in entry.stack"
                    :key="lineIdx"
                    class="stack-line"
                    :class="stackLineClass(line)">{{ line }}</div>
                </div>
              </li>
            </ul>

            <p v-for="(note, i) in errorResult?.notes || []" :key="`note-${i}`" class="log-note">{{ note }}</p>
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

const loginQuery = reactive({ account: '', loginResult: null, traceId: '', ip: '', page: 1, size: 10 })
const opQuery = reactive({ title: '', businessType: null, operatorAccount: '', status: null, traceId: '', page: 1, size: 10 })

/* 时间范围由日期选择器维护，提交前拆成 from / to，避免把数组直接传给后端 */
const loginRange = ref([])
const opRange = ref([])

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

function rangeParams(range) {
  if (!range || range.length !== 2) return { from: undefined, to: undefined }
  return { from: range[0], to: range[1] }
}

async function fetchLogin() {
  login.loading = true
  login.error = ''
  try {
    const { from, to } = rangeParams(loginRange.value)
    const data = unwrap(await pageLoginLog({
      account: loginQuery.account,
      loginResult: loginQuery.loginResult,
      traceId: loginQuery.traceId,
      ip: loginQuery.ip,
      from,
      to,
      page: loginQuery.page,
      size: loginQuery.size
    }))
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
    const { from, to } = rangeParams(opRange.value)
    const data = unwrap(await pageOperationLog({
      title: opQuery.title,
      businessType: opQuery.businessType,
      traceId: opQuery.traceId,
      operatorAccount: opQuery.operatorAccount || undefined,
      status: opQuery.status,
      from,
      to,
      page: opQuery.page,
      size: opQuery.size
    }))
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

/* ---------- 筛选与分页 ---------- */
function searchLogin() { loginQuery.page = 1; fetchLogin() }
function resetLogin() {
  loginQuery.account = ''
  loginQuery.loginResult = null
  loginQuery.traceId = ''
  loginQuery.ip = ''
  loginQuery.page = 1
  loginRange.value = []
  fetchLogin()
}
function onLoginSize(size) { loginQuery.size = size; loginQuery.page = 1; fetchLogin() }

function searchOperation() { opQuery.page = 1; fetchOperation() }
function resetOperation() {
  opQuery.title = ''
  opQuery.businessType = null
  opQuery.userId = ''
  opQuery.operatorAccount = ''
  opQuery.status = null
  opQuery.traceId = ''
  opQuery.page = 1
  opRange.value = []
  fetchOperation()
}
function onOpSize(size) { opQuery.size = size; opQuery.page = 1; fetchOperation() }

/* ---------- 运行日志 ---------- */
const errorEntries = ref([])
const errorResult = ref(null)
const errorKeyword = ref('')
const errorLevel = ref('WARN')
const errorLimit = ref(200)
const errorFile = ref('')
const errorDate = ref('')
const errorLogger = ref('')
const errorThread = ref('')
const errorExceptionType = ref('')
const errorOnlyException = ref(false)
const errorRange = ref([])
const logFiles = ref([])
const copied = ref(false)
const expanded = reactive({})
const locateLines = ref([])

/* 「更多筛选」折叠区：默认收起，首屏只留模糊入口；
   读取条数默认 200，偏离默认值才作为「已生效条件」提示 */
const advancedOpen = ref(false)
const DEFAULT_LIMIT = 200

/* 跳转定位状态：EXPIRED / UNSCANNED 要和「没打日志」区分开 */
const locateState = ref('')
const locateMessage = ref('')

const hasResult = computed(() => locateLines.value.length > 0 || errorEntries.value.length > 0)
const scannedCount = computed(() => (errorResult.value?.files || []).filter((f) => f.scanned).length)

const emptyTitle = computed(() => {
  if (locateState.value === 'EXPIRED') return '该日期的日志已不存在'
  if (locateState.value === 'UNSCANNED') return '日志文件过大，未检索'
  if (locateState.value === 'NOT_FOUND') return '未找到该链路'
  return '暂无运行日志'
})

const emptyDesc = computed(() => locateMessage.value
  || '当前筛选条件下没有匹配记录。可切换「全部级别」、关闭「只看异常」或清空关键字后重试。')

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
  errorLimit.value = 200
  errorFile.value = currentFileName()
  errorDate.value = ''
  errorLogger.value = ''
  errorThread.value = ''
  errorExceptionType.value = ''
  errorOnlyException.value = false
  errorRange.value = []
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
  errorDate.value = ''
  errorLogger.value = ''
  errorThread.value = ''
  errorExceptionType.value = ''
  errorOnlyException.value = false
  errorRange.value = []
  locateState.value = ''
  locateMessage.value = ''
  fetchErrors()
}

function searchErrors() {
  fetchErrors()
}

/* 单条快捷筛选：与筛选栏共用同一组 ref，点完立刻查询 */
function filterByTraceId(traceId) {
  errorKeyword.value = traceId
  // 链路里既有 INFO 也有 ERROR，切到全部级别才看得到完整过程
  errorLevel.value = 'INFO'
  // traceId 是最精确的定位，先把上一轮的收敛条件清干净，否则可能出现「定位到了却一条不显示」
  errorLogger.value = ''
  errorThread.value = ''
  errorExceptionType.value = ''
  errorOnlyException.value = false
  fetchErrors()
}

function filterByThread(thread) {
  errorKeyword.value = ''
  errorLevel.value = 'INFO'
  errorThread.value = thread
  fetchErrors()
}

function filterByLogger(logger) {
  errorKeyword.value = ''
  errorLevel.value = 'INFO'
  errorLogger.value = logger
  fetchErrors()
}

/** 前端版异常类提取：规则与后端 LogFileScanner.EXCEPTION_CLASS_LINE 保持一致 */
const EXCEPTION_CLASS_LINE = /^(?:Caused by: |Suppressed: )?([\w.$]+(?:Exception|Error|Throwable))(?:$|:.*)/

function exceptionClassOf(entry) {
  for (const line of entry.stack || []) {
    const matched = EXCEPTION_CLASS_LINE.exec(String(line).trim())
    if (matched) return matched[1]
  }
  return ''
}

/** 业务代码栈帧：com.edu.aitutor 开头，排障时最该先看 */
const PROJECT_FRAME = /^\s*at com\.edu\.aitutor/

/**
 * 堆栈逐行着色（按优先级）：
 * - 异常声明行（含 Caused by / Suppressed）红色加粗，一眼看到「是什么错」；
 * - 本项目栈帧亮蓝，框架栈帧压暗，扫读时先落在自己的代码上；
 * - ... N more 最暗，不抢注意力。
 * 普通日志正文（定位结果里的 INFO 行）不匹配任何规则，保持默认亮色。
 */
function stackLineClass(line) {
  const text = String(line ?? '')
  const trimmed = text.trim()
  if (!trimmed) return 'stack-line--blank'
  if (EXCEPTION_CLASS_LINE.test(trimmed)) return 'stack-line--exception'
  if (trimmed.startsWith('... ') && trimmed.endsWith(' more')) return 'stack-line--more'
  if (PROJECT_FRAME.test(text)) return 'stack-line--app'
  if (/^\s*at /.test(text)) return 'stack-line--frame'
  return ''
}

/** 折叠时就露出异常类，不用展开也能判断「是什么错」 */
function stackHint(entry) {
  const name = exceptionClassOf(entry)
  return name ? ` · ${shortException(name)}（${entry.stack.length} 行）` : `（${entry.stack.length} 行）`
}

/* ---------- 二次收敛：从当前结果聚合可选值 ----------
   用户不知道 logger / 线程 / 异常类的准确写法，先查出结果，
   再从「当前结果里出现过的值」中点选；仍保留手输（allow-create）。 */
const FACET_TOP = 30

function facetOf(pick) {
  const counts = new Map()
  for (const entry of errorEntries.value) {
    const value = pick(entry)
    if (!value) continue
    counts.set(value, (counts.get(value) || 0) + 1)
  }
  return [...counts.entries()]
    .sort((a, b) => b[1] - a[1])
    .slice(0, FACET_TOP)
    .map(([value, count]) => ({ value, count }))
}

/** 已选值不在当前结果里也保留，否则筛完就没法切回或清空 */
function withCurrent(options, current) {
  if (!current) return options
  if (options.some((o) => o.value === current)) return options
  return [{ value: current, count: 0 }, ...options]
}

/** logger 全限定名太长，下拉里只显示末两段，便于「认出来」 */
function shortLogger(name) {
  const parts = String(name || '').split('.').filter(Boolean)
  return parts.length <= 2 ? parts.join('.') : parts.slice(-2).join('.')
}

function shortException(name) {
  const parts = String(name || '').split('.')
  return parts[parts.length - 1] || name
}

/** count 为 0 表示「当前已选但不在结果里」，不展示次数 */
function facetLabel(option) {
  return option.count > 0 ? `${option.value}（${option.count}）` : option.value
}

function loggerLabel(option) {
  const name = shortLogger(option.value)
  return option.count > 0 ? `${name}（${option.count}）` : name
}

function exceptionLabel(option) {
  const name = shortException(option.value)
  return option.count > 0 ? `${name}（${option.count}）` : name
}

const loggerOptions = computed(() => withCurrent(facetOf((e) => e.logger), errorLogger.value))
const threadOptions = computed(() => withCurrent(facetOf((e) => e.thread), errorThread.value))
const exceptionOptions = computed(() => withCurrent(facetOf((e) => exceptionClassOf(e)), errorExceptionType.value))
const facetPlaceholder = computed(() => (errorEntries.value.length
  ? '从结果中选择，也可输入'
  : '先查询，再从结果中选择'))

/* ---------- 折叠后仍可见的生效条件 ---------- */
const activeChips = computed(() => {
  const chips = []
  // 日期优先于具体文件（后端有 date 时忽略 file），此时文件条件并未生效
  if (!errorDate.value && errorFile.value && errorFile.value !== currentFileName()) {
    chips.push({ key: 'file', label: '日志文件', value: errorFile.value })
  }
  if (errorLogger.value) chips.push({ key: 'logger', label: '日志组件', value: shortLogger(errorLogger.value) })
  if (errorThread.value) chips.push({ key: 'thread', label: '线程', value: errorThread.value })
  if (errorExceptionType.value) {
    chips.push({ key: 'exception', label: '异常类型', value: shortException(errorExceptionType.value) })
  }
  if (errorOnlyException.value) chips.push({ key: 'onlyException', label: '只看异常', value: '' })
  if (errorLimit.value !== DEFAULT_LIMIT) chips.push({ key: 'limit', label: '读取条数', value: `${errorLimit.value} 条` })
  return chips
})

const advancedCount = computed(() => activeChips.value.length)
const advancedLabel = computed(() => {
  const suffix = advancedCount.value ? `（${advancedCount.value}）` : ''
  return advancedOpen.value ? `收起筛选${suffix}` : `更多筛选${suffix}`
})

function clearChip(key) {
  if (key === 'file') errorFile.value = currentFileName()
  else if (key === 'logger') errorLogger.value = ''
  else if (key === 'thread') errorThread.value = ''
  else if (key === 'exception') errorExceptionType.value = ''
  else if (key === 'onlyException') errorOnlyException.value = false
  else if (key === 'limit') errorLimit.value = DEFAULT_LIMIT
  fetchErrors()
}

async function copyExceptionClass(entry) {
  const name = exceptionClassOf(entry)
  if (!name) return
  try {
    await navigator.clipboard.writeText(name)
    ElMessage.success(`已复制异常类：${name}`)
  } catch {
    ElMessage.warning(`浏览器拒绝复制，异常类为：${name}`)
  }
}

/**
 * 查询运行日志。
 * append=true 时按 offset 取更早的一页并前置拼接，实现「加载更早」。
 */
async function fetchErrors({ append = false } = {}) {
  const offset = append ? errorEntries.value.length : 0
  errorState.loading = true
  errorState.error = ''
  locateState.value = ''
  locateMessage.value = ''
  if (!append) locateLines.value = []
  try {
    const { from, to } = rangeParams(errorRange.value)
    const res = await listErrorLines({
      keyword: errorKeyword.value || undefined,
      minLevel: errorLevel.value,
      limit: errorLimit.value,
      offset,
      file: errorDate.value ? undefined : (errorFile.value || undefined),
      date: errorDate.value || undefined,
      logger: errorLogger.value || undefined,
      thread: errorThread.value || undefined,
      exceptionType: errorExceptionType.value || undefined,
      onlyException: errorOnlyException.value || undefined,
      from,
      to
    })
    if (res?.code !== 200) throw new Error(res?.msg || '运行日志读取失败')
    const data = res.data || {}
    const entries = data.entries || []
    errorEntries.value = append ? [...entries, ...errorEntries.value] : entries
    errorResult.value = data
    if (!append) {
      // 新查询重置折叠状态，避免旧的展开下标作用到新条目上
      Object.keys(expanded).forEach((key) => delete expanded[key])
    }
  } catch (e) {
    if (!append) {
      errorEntries.value = []
      errorResult.value = null
    }
    errorState.error = e?.message || String(e)
  } finally {
    errorState.loading = false
  }
}

function loadEarlier() {
  fetchErrors({ append: true })
}

/**
 * 从登录/操作日志的 TraceId 跳到运行日志。
 * 日志按天分片，只带关键字跨天会查空，所以把记录时间一起传给后端做定位：
 * FOUND 直接切到命中文件并展示，EXPIRED / UNSCANNED / NOT_FOUND 给出明确原因。
 */
async function jumpToRuntime(traceId, time) {
  errorKeyword.value = traceId
  // 运行日志默认 WARN 会过滤掉 INFO 业务日志，跳转时切到全部级别
  errorLevel.value = 'INFO'
  // 从其他 Tab 跳来时清掉上一轮的收敛条件，否则可能「定位到了却一条都不显示」
  errorLogger.value = ''
  errorThread.value = ''
  errorExceptionType.value = ''
  errorOnlyException.value = false
  errorRange.value = []
  activeTab.value = 'error'
  loaded.error = true
  router.replace({ query: { ...route.query, tab: 'error' } })

  if (!logFiles.value.length) await loadFiles()

  errorState.loading = true
  errorState.error = ''
  locateState.value = ''
  locateMessage.value = ''
  locateLines.value = []
  errorEntries.value = []
  errorResult.value = null
  try {
    const res = await locateTrace({ traceId, date: dayOf(time) })
    const data = res?.data
    if (res?.code !== 200 || !data) throw new Error(res?.msg || '定位运行日志失败')
    if (data.state === 'FOUND') {
      errorFile.value = data.file
      errorDate.value = ''
      locateLines.value = data.lines || []
      errorResult.value = {
        totalMatched: (data.lines || []).length,
        skippedFiles: data.skippedFiles || 0,
        truncated: !!data.truncated,
        notes: [data.message]
      }
      ElMessage.success(`已定位到 ${data.file}，共 ${data.lines?.length || 0} 行`)
    } else {
      locateState.value = data.state
      locateMessage.value = data.message
      if (data.state === 'EXPIRED' || data.state === 'UNSCANNED') {
        ElMessage.warning(data.message)
      } else {
        ElMessage.info(data.message)
      }
    }
  } catch (e) {
    locateState.value = 'NOT_FOUND'
    locateMessage.value = e?.message || String(e)
  } finally {
    errorState.loading = false
  }
}

function logKey(entry, idx) {
  return `${entry.time}-${entry.thread}-${idx}`
}

function toggleStack(idx) {
  expanded[idx] = !expanded[idx]
}

function entryToText(entry) {
  let text = `${entry.time} [${entry.thread}] [${entry.traceId || ''}] ${entry.level} ${entry.logger} - ${entry.message}`
  if (entry.stack && entry.stack.length) {
    text += `\n${entry.stack.join('\n')}`
  }
  return text
}

async function copyLogs() {
  const text = locateLines.value.length
    ? locateLines.value.join('\n')
    : errorEntries.value.map(entryToText).join('\n')
  try {
    await navigator.clipboard.writeText(text)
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
/* 日志页信息密度最高（TraceId、正文、堆栈都要横着看得全），
   单页放宽最大宽度；其他管理页仍按 --page-max-width 保持一致 */
.es-page {
  max-width: var(--page-max-width-wide);
}

/* 宽度按内容语义给，不写 800px 这种明显过大的值（坑：输入框宽度贴合预期内容） */
.w-130 { width: 130px; }
.w-140 { width: 140px; }
.w-150 { width: 150px; }
.w-160 { width: 160px; }
.w-180 { width: 180px; }
.w-200 { width: 200px; }
.w-240 { width: 240px; }
.w-360 { width: 360px; }

/* 更多筛选：展开后单独占一行，与首屏字段用虚线分隔 */
.advanced-filter {
  flex: 0 0 100%;
  display: flex;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding-top: var(--space-3);
  border-top: 1px dashed var(--color-border);
}

/* 已生效的高级条件：折叠后仍能看见结果是在什么条件下查出来的 */
.filter-chips {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
  margin: calc(-1 * var(--space-2)) 0 var(--space-3);
}

.filter-chips__label {
  font-size: var(--text-xs);
  color: var(--color-text-secondary);
}

.filter-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px var(--space-2);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  background: var(--color-surface);
  color: var(--color-text-secondary);
  font-size: var(--text-xs);
  font-family: inherit;
  cursor: pointer;
}

.filter-chip:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.filter-chip:focus-visible {
  outline: 2px solid var(--color-focus-ring);
  outline-offset: 1px;
}

.filter-chip__close {
  font-size: var(--text-2xs);
  line-height: 1;
}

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
  flex-wrap: wrap;
}

.log-panel__actions {
  display: flex;
  gap: var(--space-2);
  align-items: center;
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
  font-family: var(--font-mono);
  font-size: var(--text-xs);
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-all;
}

.log-panel__body:focus-visible {
  outline: 2px solid var(--color-focus-ring);
  outline-offset: -2px;
}

/* 结构化日志列表 */
.log-list {
  margin: 0;
  padding: 0;
  list-style: none;
  max-height: 62vh;
  overflow: auto;
  background: var(--color-code-bg);
  color: var(--color-code-text);
}

.log-item {
  padding: var(--space-2) var(--space-4);
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  border-left: 3px solid transparent;
}

/* 级别色条：扫一眼列表就能定位 ERROR / WARN，不用逐条读标签 */
.log-item--error { border-left-color: var(--color-danger); }
.log-item--warn { border-left-color: var(--color-warning); }

.log-item:last-child {
  border-bottom: none;
}

.log-item__head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
  font-size: var(--text-xs);
  font-family: var(--font-mono);
}

.log-level {
  display: inline-block;
  min-width: 52px;
  text-align: center;
  border-radius: var(--radius-sm);
  padding: 0 4px;
  font-weight: var(--weight-medium);
  color: var(--color-surface);
  background: var(--color-text-secondary);
}

.log-level--info { background: #2563eb; }
.log-level--warn { background: #b45309; }
.log-level--error { background: #b91c1c; }
.log-level--debug, .log-level--trace { background: #475569; }

.log-time { color: var(--color-border-strong); }
.log-meta { color: var(--color-muted); }
.log-logger {
  color: #93c5fd;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 100%;
}

.log-item__msg {
  margin-top: var(--space-1);
  font-size: var(--text-xs);
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-all;
}

.log-item__ops {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-1);
  margin-top: var(--space-1);
}

.log-item__toggle {
  margin-top: var(--space-1);
  background: transparent;
  color: var(--color-muted);
}

.log-item__stack {
  margin: var(--space-1) 0 0;
  padding: var(--space-2);
  border-radius: var(--radius-sm);
  background: rgba(0, 0, 0, 0.25);
  font-family: var(--font-mono);
  font-size: var(--text-xs);
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
}

/* 堆栈逐行着色：异常行红色加粗，业务栈帧加亮，延续栈帧压暗 */
.stack-line {
  padding-left: var(--space-2);
  border-left: 2px solid transparent;
}

.stack-line--blank {
  min-height: 1em;
}

/* 异常声明行（含 Caused by / Suppressed）：颜色 + 行底色 + 左侧红条三重强调 */
.stack-line--exception {
  color: #fca5a5;
  font-weight: 700;
  background: rgba(185, 28, 28, 0.22);
  border-left-color: var(--color-danger);
}

/* 本项目 com.edu.aitutor 栈帧：亮蓝，和框架栈帧区分开 */
.stack-line--app {
  color: #bfdbfe;
}

/* 框架栈帧：压暗，让异常行和业务栈帧跳出来 */
.stack-line--frame {
  color: var(--color-muted);
}

/* ... N more：延续的框架栈帧，压暗处理 */
.stack-line--more {
  color: var(--color-text-secondary);
}

.log-note {
  margin: 0;
  padding: var(--space-1) var(--space-4);
  border-top: 1px solid rgba(255, 255, 255, 0.06);
  background: var(--color-surface-2);
  color: var(--color-text-secondary);
  font-size: var(--text-xs);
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

  .w-130,
  .w-140,
  .w-150,
  .w-160,
  .w-180,
  .w-200,
  .w-240,
  .w-360 {
    width: 100%;
  }

  .pager {
    justify-content: center;
  }

  /* 手机：折叠区跟随首屏字段纵向堆叠 */
  .advanced-filter {
    flex: none;
    width: 100%;
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
