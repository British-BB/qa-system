<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">Ask the course materials</h1>
        <p class="page-subtitle">
          Type a natural-language question in English or Chinese. Every answer is grounded in cited
          passages from the indexed materials.
        </p>
      </div>
    </div>

    <div class="surface panel ask-panel">
      <el-input
        v-model="question"
        type="textarea"
        :autosize="{ minRows: 2, maxRows: 5 }"
        maxlength="200"
        show-word-limit
        resize="none"
        placeholder="e.g. What is the difference between a process and a thread?"
        @keydown.enter="onEnter"
      />
      <div class="ask-row">
        <!-- CR-5B (mid-term change): optional course scope; the selected id is sent as courseId. -->
        <el-select v-model="courseId" placeholder="All courses (whole repository)" clearable class="course-select">
          <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
        </el-select>
        <span class="ask-hint">Enter to ask · Shift + Enter for a new line</span>
        <el-button type="primary" :loading="loading" class="ask-button" @click="submit">
          {{ loading ? 'Searching…' : 'Ask' }}
        </el-button>
      </div>
      <div class="scope-note" :class="{ 'scope-note-active': selectedCourse }">
        <el-icon><Filter /></el-icon>
        <span v-if="selectedCourse">
          Searching only in <strong>{{ selectedCourse.name }}</strong> — documents and FAQs from other
          courses are excluded.
        </span>
        <span v-else>Searching all active courses and their FAQs.</span>
      </div>

      <div class="suggestions">
        <span class="suggestion-label">Try:</span>
        <el-button
          v-for="suggestion in suggestions"
          :key="suggestion"
          size="small"
          round
          @click="askSuggestion(suggestion)"
        >
          {{ suggestion }}
        </el-button>
      </div>
    </div>

    <div class="result-area">
      <div v-if="loading" class="surface loading-box">
        <el-skeleton :rows="6" animated />
      </div>
      <el-alert
        v-else-if="error"
        :title="error"
        type="error"
        show-icon
        :closable="false"
        class="error-box"
      />
      <AnswerResult v-else-if="result" :result="result" />
      <div v-else class="surface empty-box">
        <el-icon class="empty-icon"><ChatDotRound /></el-icon>
        <div class="empty-title">Ask your first question</div>
        <div class="empty-text">
          The assistant looks for the most relevant passages in the course materials, shows them with
          their document and page, and answers from those passages. Instructors can also maintain
          FAQs that are answered first.
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import AnswerResult from '../components/AnswerResult.vue'
import { courseOptions } from '../api/course'
import { askQuestion } from '../api/qa'

const route = useRoute()

const question = ref('')
const courseId = ref(null)
const courses = ref([])
const loading = ref(false)
const result = ref(null)
const error = ref('')
const selectedCourse = computed(() => courses.value.find((course) => course.id === courseId.value) || null)

const suggestions = [
  'What is the difference between a process and a thread?',
  'Explain round robin scheduling',
  'What is the difference between 2NF and 3NF?',
  'What is a stack?',
  '进程调度有哪些算法？'
]

onMounted(async () => {
  try {
    courses.value = await courseOptions()
  } catch (e) {
    // The interceptor reports the error; the selector simply stays empty.
  }
  if (route.query.courseId) {
    const id = Number(route.query.courseId)
    if (courses.value.some((course) => course.id === id)) {
      courseId.value = id
    }
  }
})

function onEnter(event) {
  // Never submit while a Chinese/Japanese IME is still composing.
  if (event.isComposing || event.shiftKey) {
    return
  }
  event.preventDefault()
  submit()
}

function askSuggestion(text) {
  question.value = text
  submit()
}

async function submit() {
  if (loading.value) {
    return
  }
  const text = question.value.trim()
  if (text.length < 2 || text.length > 200) {
    ElMessage.warning('Question must be between 2 and 200 characters.')
    return
  }
  loading.value = true
  error.value = ''
  result.value = null
  try {
    result.value = await askQuestion({
      question: text,
      courseId: courseId.value || null
    })
  } catch (e) {
    error.value = e.message || 'The question could not be answered. Please try again.'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.ask-panel {
  padding: 18px 20px;
}

.ask-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  flex-wrap: wrap;
}

.course-select {
  width: 280px;
}

.ask-hint {
  font-size: 12px;
  color: var(--qa-muted);
  flex: 1;
}

.scope-note {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 10px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--qa-muted);
}

.scope-note-active {
  color: #7a5a12;
}

.ask-button {
  min-width: 96px;
}

.suggestions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px dashed var(--qa-border);
}

.suggestion-label {
  font-size: 12px;
  color: var(--qa-muted);
}

.result-area {
  margin-top: 18px;
  min-height: 420px;
}

.loading-box {
  padding: 24px;
}

.error-box {
  margin-bottom: 12px;
}

.empty-box {
  padding: 56px 28px;
  text-align: center;
}

.empty-icon {
  font-size: 44px;
  color: #9db7dd;
}

.empty-title {
  margin-top: 10px;
  font-size: 17px;
  font-weight: 650;
}

.empty-text {
  margin: 8px auto 0;
  max-width: 560px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--qa-muted);
}
</style>
