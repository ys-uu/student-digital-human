<template>
  <div class="log-page">
    <div class="page-header">
      <h2>日志管理</h2>
    </div>

    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <!-- ==================== 登录日志 ==================== -->
      <el-tab-pane label="登录日志" name="login">
        <div class="search-bar">
          <el-input v-model="loginQuery.account" placeholder="按账号搜索" clearable
            style="width: 200px" @keyup.enter="searchLogin" />
          <el-select v-model="loginQuery.loginResult" placeholder="登录结果" clearable style="width: 140px">
            <el-option label="成功" :value="1" />
            <el-option label="失败" :value="0" />
          </el-select>
          <el-button type="primary" @click="searchLogin">查询</el-button>
          <el-button @click="resetLogin">重置</el-button>
        </div>

        <el-table v-loading="loginLoading" :data="loginList" border>
          <el-table-column prop="account" label="账号" min-width="120" />
          <el-table-column label="登录方式" min-width="110">
            <template #default="{ row }">{{ loginTypeMap[row.loginType] || '未知' }}</template>
          </el-table-column>
          <el-table-column label="结果" width="90">
            <template #default="{ row }">
              <el-tag :type="row.loginResult === 1 ? 'success' : 'danger'">
                {{ row.loginResult === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="failReason" label="失败原因" min-width="140" show-overflow-tooltip />
          <el-table-column prop="ip" label="IP" min-width="130" />
          <el-table-column label="时间" min-width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
        </el-table>

        <el-pagination class="pager" :total="loginTotal"
          :current-page="loginQuery.page" :page-size="loginQuery.size"
          :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
          @current-change="onLoginPage" @size-change="onLoginSize" />
      </el-tab-pane>

      <!-- ==================== 操作日志 ==================== -->
      <el-tab-pane label="操作日志" name="operation">
        <div class="search-bar">
          <el-input v-model="opQuery.title" placeholder="按操作标题搜索" clearable
            style="width: 200px" @keyup.enter="searchOperation" />
          <el-select v-model="opQuery.businessType" placeholder="业务类型" clearable style="width: 140px">
            <el-option v-for="(label, value) in businessTypeMap" :key="value"
              :label="label" :value="Number(value)" />
          </el-select>
          <el-button type="primary" @click="searchOperation">查询</el-button>
          <el-button @click="resetOperation">重置</el-button>
        </div>

        <el-table v-loading="opLoading" :data="opList" border>
          <el-table-column prop="title" label="操作标题" min-width="120" />
          <el-table-column label="类型" width="90">
            <template #default="{ row }">{{ businessTypeMap[row.businessType] || '其他' }}</template>
          </el-table-column>
          <el-table-column prop="requestMethod" label="方法" width="80" />
          <el-table-column prop="requestUrl" label="请求地址" min-width="160" show-overflow-tooltip />
          <el-table-column prop="userId" label="操作人ID" min-width="90" />
          <el-table-column prop="ip" label="IP" min-width="130" />
          <el-table-column label="结果" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'">
                {{ row.status === 1 ? '正常' : '异常' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="耗时" width="100">
            <template #default="{ row }">{{ row.costTime }} ms</template>
          </el-table-column>
          <el-table-column label="时间" min-width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="参数" width="80" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="showParam(row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination class="pager" :total="opTotal"
          :current-page="opQuery.page" :page-size="opQuery.size"
          :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
          @current-change="onOpPage" @size-change="onOpSize" />
      </el-tab-pane>

      <!-- ==================== 异常日志 ==================== -->
      <el-tab-pane label="异常日志" name="error">
        <div class="search-bar">
          <el-input v-model="errorKeyword" placeholder="按关键字 / traceId 过滤" clearable
            style="width: 240px" @keyup.enter="fetchErrors" />
          <el-select v-model="errorLevel" style="width: 150px" @change="fetchErrors">
            <el-option label="警告及以上" value="WARN" />
            <el-option label="仅错误" value="ERROR" />
            <el-option label="全部级别" value="INFO" />
          </el-select>
          <el-select v-model="errorLimit" style="width: 150px" @change="fetchErrors">
            <el-option label="最后 200 行" :value="200" />
            <el-option label="最后 500 行" :value="500" />
            <el-option label="最后 1000 行" :value="1000" />
          </el-select>
          <el-button type="primary" @click="fetchErrors">刷新</el-button>
        </div>
        <pre v-loading="errorLoading" class="error-box">{{ errorLines || '暂无异常日志' }}</pre>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="paramVisible" title="请求参数" width="640px">
      <pre class="param-dialog">{{ currentParam }}</pre>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { pageLoginLog, pageOperationLog, listErrorLines } from '@/api/v1/log'

const loginTypeMap = { 1: '学号密码', 2: '工号密码', 3: '短信验证码' }
const businessTypeMap = { 1: '新增', 2: '修改', 3: '删除', 4: '导出', 5: '其他' }

const activeTab = ref('login')
const loaded = reactive({ login: false, operation: false, error: false })

// ---------- 登录日志 ----------
const loginLoading = ref(false)
const loginList = ref([])
const loginTotal = ref(0)
const loginQuery = reactive({ account: '', loginResult: null, page: 1, size: 10 })

async function fetchLogin() {
  loginLoading.value = true
  try {
    const res = await pageLoginLog(loginQuery)
    if (res.code === 200) {
      loginList.value = res.data.list
      loginTotal.value = res.data.total
    }
  } finally {
    loginLoading.value = false
  }
}
function searchLogin() { loginQuery.page = 1; fetchLogin() }
function resetLogin() {
  loginQuery.account = ''; loginQuery.loginResult = null
  loginQuery.page = 1; fetchLogin()
}
function onLoginPage(page) { loginQuery.page = page; fetchLogin() }
function onLoginSize(size) { loginQuery.size = size; loginQuery.page = 1; fetchLogin() }

// ---------- 操作日志 ----------
const opLoading = ref(false)
const opList = ref([])
const opTotal = ref(0)
const opQuery = reactive({ title: '', businessType: null, page: 1, size: 10 })

async function fetchOperation() {
  opLoading.value = true
  try {
    const res = await pageOperationLog(opQuery)
    if (res.code === 200) {
      opList.value = res.data.list
      opTotal.value = res.data.total
    }
  } finally {
    opLoading.value = false
  }
}
function searchOperation() { opQuery.page = 1; fetchOperation() }
function resetOperation() {
  opQuery.title = ''; opQuery.businessType = null
  opQuery.page = 1; fetchOperation()
}
function onOpPage(page) { opQuery.page = page; fetchOperation() }
function onOpSize(size) { opQuery.size = size; opQuery.page = 1; fetchOperation() }

// ---------- 异常日志 ----------
const errorLoading = ref(false)
const errorLines = ref('')
const errorKeyword = ref('')
const errorLevel = ref('WARN')
const errorLimit = ref(500)

async function fetchErrors() {
  errorLoading.value = true
  try {
    const res = await listErrorLines({ keyword: errorKeyword.value, minLevel: errorLevel.value, limit: errorLimit.value })
    if (res.code === 200) {
      errorLines.value = res.data.length ? res.data.join('\n') : ''
    }
  } finally {
    errorLoading.value = false
  }
}

// ---------- 参数弹窗 ----------
const paramVisible = ref(false)
const currentParam = ref('')
function showParam(row) {
  currentParam.value = row.requestParam || '无参数记录'
  paramVisible.value = true
}

// ---------- Tab 懒加载 ----------
function handleTabChange(name) {
  if (!loaded[name]) {
    loaded[name] = true
    if (name === 'login') fetchLogin()
    if (name === 'operation') fetchOperation()
    if (name === 'error') fetchErrors()
  }
}

// 兼容后端 LocalDateTime 的 ISO 字符串
function formatTime(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').replace(/\.\d+$/, '')
}

// 首屏加载默认 Tab
fetchLogin()
</script>

<style scoped>
.log-page { padding: 4px; }
.search-bar {
  display: flex; gap: 10px; margin-bottom: 14px; flex-wrap: wrap;
}
.pager { margin-top: 14px; justify-content: flex-end; }
.error-box {
  background: #1e1e1e; color: #d4d4d4;
  padding: 14px; border-radius: 6px;
  max-height: 62vh; overflow: auto;
  font-size: 12px; line-height: 1.7;
  white-space: pre-wrap; word-break: break-all;
}
.param-dialog {
  background: #f5f7fa; padding: 12px; border-radius: 6px;
  max-height: 50vh; overflow: auto;
  font-size: 12px; white-space: pre-wrap; word-break: break-all;
  margin: 0;
}
</style>
