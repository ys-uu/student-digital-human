<template>
  <el-select v-model="selection" :multiple="multiple" :multiple-limit="100" :max-collapse-tags="3"
    :collapse-tags="multiple" collapse-tags-tooltip filterable remote clearable :remote-method="search"
    :loading="loading" placeholder="输入姓名、工号或学号" style="width: 100%">
    <el-option v-for="account in options" :key="account.id" :value="account.id"
      :label="account.userNo ? `${account.realName}（${account.userNo}）` : account.realName" />
  </el-select>
  <p v-if="error" role="alert">{{ error }}</p>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { enrollmentError, findAccounts } from '@/api/v1/enrollment'

const props = defineProps({
  teachers: Boolean,
  multiple: Boolean,
  initialAccount: { type: Object, default: null }
})
const selection = defineModel()
const results = ref([])
const loading = ref(false)
const error = ref('')
let searchVersion = 0

const options = computed(() => {
  const initial = props.initialAccount
  if (initial && !results.value.some((account) => account.id === initial.id)) {
    return [initial, ...results.value]
  }
  return results.value
})

async function search(keyword) {
  const version = ++searchVersion
  loading.value = true
  error.value = ''
  try {
    const accounts = await findAccounts(props.teachers, keyword.slice(0, 100))
    if (version === searchVersion) results.value = accounts
  } catch (failure) {
    if (version === searchVersion) error.value = enrollmentError(failure)
  } finally {
    if (version === searchVersion) loading.value = false
  }
}

onMounted(() => search(''))
</script>
