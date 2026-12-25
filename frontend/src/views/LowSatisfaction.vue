<template>
  <!-- CR-5A (mid-term change): review queue for not-helpful answers with prefilled FAQ conversion. -->
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">Low-satisfaction questions</h1>
        <p class="page-subtitle">
          Questions students marked as not helpful. Turn recurring ones into an official FAQ so the
          next student gets a reviewed answer before any passage retrieval.
        </p>
      </div>
      <el-button :loading="loading" @click="fetchList">
        <el-icon><Refresh /></el-icon>
        Refresh
      </el-button>
    </div>

    <div class="surface panel">
      <div class="filter-row">
        <el-select
          v-model="filters.courseId"
          placeholder="All accessible courses"
          clearable
          @change="applyFilters"
        >
          <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
        </el-select>
        <span v-if="total" class="muted result-count">
          {{ total }} question{{ total === 1 ? '' : 's' }} marked not helpful
        </span>
      </div>

      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="list-error" />

      <el-table v-loading="loading" :data="rows" row-key="id" style="width: 100%">
        <el-table-column label="Question" min-width="250">
          <template #default="{ row }">
            <div class="low-question">{{ row.question }}</div>
            <div class="course-line">
              <span>{{ row.courseName || 'All courses (no course scope)' }}</span>
              <el-tag type="danger" effect="plain" size="small">Not helpful</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="Answer given" min-width="320">
          <template #default="{ row }">
            <div
              class="low-answer"
              :class="{ 'low-answer-none': row.answerSource === 'NONE' }"
              :title="row.answerSource === 'NONE' ? '' : row.answer"
            >
              {{ answerPreview(row) }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="Source" width="150">
          <template #default="{ row }">
            <el-tag :type="sourceTagType(row.answerSource)" effect="plain" size="small">
              {{ sourceLabel(row.answerSource) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Asked at" width="170" prop="createdAt" />
        <el-table-column label="Actions" width="170" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" size="small" @click="openConvert(row)">
              Convert to FAQ
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty
        v-if="!rows.length && !loading && !error"
        description="No low-satisfaction questions yet. Student 'Not helpful' ratings will appear here."
      />
      <div v-if="total > 0" class="pagination-row">
        <el-pagination
          background
          layout="total, prev, pager, next"
          :total="total"
          :page-size="size"
          :current-page="page"
          @current-change="onPageChange"
        />
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      title="Convert to official FAQ"
      width="680px"
      @closed="resetForm"
    >
      <el-alert
        type="info"
        :closable="false"
        show-icon
        class="dialog-note"
        title="The question and the previous answer are prefilled. Review and edit them before publishing."
      />
      <el-alert
        v-if="convertingRow && convertingRow.answerSource === 'NONE'"
        type="warning"
        :closable="false"
        show-icon
        class="dialog-note"
        title="No answer was found for this question, so the answer field is empty. Write the official FAQ answer."
      />
      <el-form label-position="top">
        <el-form-item label="Course" required>
          <el-select v-model="form.courseId" placeholder="Select a course" style="width: 100%">
            <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="Question" required>
          <el-input
            v-model="form.question"
            maxlength="255"
            show-word-limit
            placeholder="The question as students ask it"
          />
        </el-form-item>
        <el-form-item label="Answer" required>
          <el-input
            v-model="form.answer"
            type="textarea"
            :rows="6"
            placeholder="The standard answer returned verbatim"
          />
        </el-form-item>
        <el-form-item label="Keywords">
          <el-input
            v-model="form.keywords"
            placeholder="Comma separated, e.g. process, thread, 进程, 线程"
          />
        </el-form-item>
        <el-form-item label="Status">
          <el-radio-group v-model="form.status">
            <el-radio-button value="ACTIVE">Active</el-radio-button>
            <el-radio-button value="DISABLED">Disabled</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">Cancel</el-button>
        <el-button type="primary" :loading="saving" @click="saveFaq">
          Create FAQ
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { adminCourses, myCourses } from '../api/course'
import { createFaq } from '../api/faq'
import { getLowSatisfaction } from '../api/qa'
import { useUserStore } from '../store/user'
import { sourceLabel } from '../utils/format'

const store = useUserStore()

const courses = ref([])
const filters = reactive({ courseId: null })
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const error = ref('')

async function loadCourses() {
  try {
    courses.value = store.isAdmin ? await adminCourses({}) : await myCourses()
  } catch (e) {
    courses.value = []
  }
}

async function fetchList() {
  loading.value = true
  error.value = ''
  try {
    const data = await getLowSatisfaction({
      page: page.value,
      size,
      courseId: filters.courseId || undefined
    })
    rows.value = data.list || []
    total.value = data.total || 0
  } catch (e) {
    error.value = e.message || 'Low-satisfaction questions could not be loaded.'
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  page.value = 1
  fetchList()
}

function onPageChange(next) {
  page.value = next
  fetchList()
}

function answerPreview(row) {
  if (row.answerSource === 'NONE') {
    return 'No answer was found. A reviewed FAQ answer is needed.'
  }
  const text = row.answer || ''
  return text.length > 260 ? `${text.slice(0, 260)}…` : text
}

function sourceTagType(source) {
  switch (source) {
    case 'FAQ':
      return 'success'
    case 'EXTRACTIVE':
      return 'primary'
    case 'LLM':
      return 'primary'
    case 'NONE':
      return 'danger'
    default:
      return 'info'
  }
}

const dialogVisible = ref(false)
const saving = ref(false)
const convertingRow = ref(null)
const form = reactive({ courseId: null, question: '', answer: '', keywords: '', status: 'ACTIVE' })

function resetForm() {
  form.courseId = null
  form.question = ''
  form.answer = ''
  form.keywords = ''
  form.status = 'ACTIVE'
  convertingRow.value = null
}

function openConvert(row) {
  convertingRow.value = row
  form.courseId = row.courseId || filters.courseId || (courses.value.length === 1 ? courses.value[0].id : null)
  form.question = row.question || ''
  form.answer = row.answerSource === 'NONE' ? '' : (row.answer || '')
  form.keywords = ''
  form.status = 'ACTIVE'
  dialogVisible.value = true
}

async function saveFaq() {
  if (!form.courseId) {
    ElMessage.warning('Please choose a course.')
    return
  }
  if (!form.question.trim()) {
    ElMessage.warning('Please enter the FAQ question.')
    return
  }
  if (!form.answer.trim()) {
    ElMessage.warning('Please enter the FAQ answer.')
    return
  }
  saving.value = true
  try {
    await createFaq({
      courseId: form.courseId,
      question: form.question.trim(),
      answer: form.answer.trim(),
      keywords: form.keywords.trim(),
      status: form.status
    })
    ElMessage.success('Official FAQ created from the low-satisfaction question.')
    dialogVisible.value = false
  } catch (e) {
    // The interceptor reports the error.
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  await loadCourses()
  await fetchList()
})
</script>

<style scoped>
.result-count {
  align-self: center;
  margin-left: 4px;
  font-size: 13px;
}

.low-question {
  font-weight: 600;
  color: #1f2d3d;
  line-height: 1.45;
  word-break: break-word;
}

.course-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 6px;
  color: #7a869a;
  font-size: 12px;
}

.low-answer {
  color: #3d4b5f;
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  word-break: break-word;
}

.low-answer-none {
  color: #a0a8b5;
  font-style: italic;
}

.dialog-note {
  margin-bottom: 16px;
}
</style>
