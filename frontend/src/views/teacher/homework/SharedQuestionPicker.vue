<template>
  <el-dialog v-model="visible" title="全科题库" width="min(900px, 94vw)" @open="open">
    <p class="hw-muted">已选课程：{{ courseName }}</p>
    <form class="hw-toolbar" @submit.prevent="search">
      <el-select v-model="category" aria-label="题目分类" style="width: 180px" @change="search">
        <el-option label="全部分类" value="" />
        <el-option v-for="item in categories" :key="item.category_key" :label="item.label" :value="item.category_key" />
      </el-select>
      <el-select v-model="type" aria-label="题型" style="width: 130px" @change="search">
        <el-option label="全部题型" value="" />
        <el-option v-for="(label, index) in questionTypes" :key="label" :label="label" :value="index + 1" />
      </el-select>
      <el-input v-model="keyword" aria-label="题干关键字" placeholder="搜索题干" maxlength="100" clearable style="width: 220px"
                @clear="search" />
      <el-button native-type="submit">搜索</el-button>
    </form>
    <el-alert v-if="error" class="hw-error" type="error" :title="error" :closable="false" />
    <el-table v-loading="loading" :data="rows" row-key="question_id" empty-text="暂无符合条件的题目">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="question-preview">
            <p class="hw-copy">{{ row.content }}</p>
            <ul v-if="questionChoices(row.options).length">
              <li v-for="choice in questionChoices(row.options)" :key="choice.key">{{ choice.key }}. {{ choice.text }}</li>
            </ul>
            <p v-if="row.answer" class="hw-copy">参考答案 · {{ row.answer }}</p>
            <p v-if="row.analysis" class="hw-copy">解析 · {{ row.analysis }}</p>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="content" label="题干" min-width="200" show-overflow-tooltip />
      <el-table-column prop="category_label" label="分类" width="135" show-overflow-tooltip />
      <el-table-column label="题型" width="70"><template #default="{ row }">{{ questionTypes[row.question_type - 1] }}</template></el-table-column>
      <el-table-column label="操作" width="150">
        <template #default="{ row }">
          <el-button size="small" :disabled="row.in_course || Boolean(copying)" :loading="copying === row.question_id"
                     @click="copy(row)">{{ row.in_course ? '已在课程题库' : '加入课程题库' }}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination v-if="total > pageSize" class="hw-pagination" v-model:current-page="page"
                   :page-size="pageSize" :total="total" layout="prev, pager, next" @current-change="load" />
  </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { copySharedQuestions, listSharedQuestionCategories, listSharedQuestions } from '@/api/v1/homework'
import { homeworkData, questionChoices, questionTypes } from '@/views/homework/shared'

const props = defineProps({
  courseId: { type: String, required: true }, courseName: { type: String, required: true }, customCourse: Boolean
})
const emit = defineEmits(['copied'])
const visible = defineModel({ type: Boolean, required: true })
const category = ref('')
const categories = ref([])
const type = ref('')
const keyword = ref('')
const page = ref(1)
const pageSize = 12
const total = ref(0)
const rows = ref([])
const error = ref('')
const loading = ref(false)
const copying = ref('')
let requestVersion = 0

async function open() {
  category.value = ''
  type.value = ''
  keyword.value = ''
  rows.value = []
  total.value = 0
  try {
    categories.value = await homeworkData(listSharedQuestionCategories())
    await search()
  } catch (cause) {
    error.value = cause.message
  }
}

function search() {
  page.value = 1
  return load()
}

async function load() {
  const request = ++requestVersion
  loading.value = true
  error.value = ''
  try {
    const data = await homeworkData(listSharedQuestions({
      course_id: props.courseId, custom_course: props.customCourse,
      category: category.value || undefined, question_type: type.value || undefined,
      keyword: keyword.value.trim() || undefined, page: page.value, page_size: pageSize
    }))
    if (request !== requestVersion) return
    rows.value = data.list
    total.value = data.total
  } catch (cause) {
    if (request === requestVersion) error.value = cause.message
  } finally {
    if (request === requestVersion) loading.value = false
  }
}

async function copy(row) {
  copying.value = row.question_id
  error.value = ''
  try {
    const result = await homeworkData(copySharedQuestions({
      course_id: props.courseId, custom_course: props.customCourse, question_ids: [row.question_id]
    }))
    ElMessage.success(result.copied ? '已加入课程题库' : '这道题已在课程题库')
    emit('copied')
    await load()
  } catch (cause) {
    error.value = cause.message
  } finally {
    copying.value = ''
  }
}
</script>

<style scoped>
.question-preview { padding: 0 20px 12px; }
</style>
