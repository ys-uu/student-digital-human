<template>
  <span id="course-filter">科目</span>
  <el-select v-model="courseId" aria-labelledby="course-filter" filterable clearable :value-on-clear="allCourses"
             placeholder="全部科目" no-match-text="未找到匹配科目" no-data-text="暂无科目"
             style="width: min(100%, 180px)" :loading="coursesLoading" @change="selectCourse">
    <el-option label="全部科目" value="" />
    <el-option v-for="course in courses" :key="course.courseId"
               :label="course.courseName" :value="course.courseId" />
  </el-select>
  <el-button v-if="coursesFailed" @click="loadCourses">重新加载科目</el-button>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { listMyCourses } from '@/api/v1/myCourse'

const emit = defineEmits(['change'])
const allCourses = ''
const courseId = ref(allCourses)
const courses = ref([])
const coursesLoading = ref(false)
const coursesFailed = ref(false)

function selectCourse(id) {
  emit('change', id, courses.value.find(course => course.courseId === id)?.courseName)
}

async function loadCourses() {
  coursesLoading.value = true
  coursesFailed.value = false
  try {
    const response = await listMyCourses()
    if (response.code === 200) courses.value = response.data || []
    else coursesFailed.value = true
  } catch {
    coursesFailed.value = true
  } finally {
    coursesLoading.value = false
  }
}

onMounted(loadCourses)
</script>
