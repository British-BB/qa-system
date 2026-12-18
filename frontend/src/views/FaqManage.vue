<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">FAQs</h1>
        <p class="page-subtitle">
          Instructor-maintained answers are returned verbatim before any passage retrieval. Keywords
          enable fuzzy matching when a student's wording differs from the question.
        </p>
      </div>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        Add FAQ
      </el-button>
    </div>

    <div class="surface panel">
      <div class="filter-row">
        <el-select v-model="filters.courseId" placeholder="All accessible courses" clearable>
          <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
        </el-select>
        <el-select v-model="filters.status" placeholder="Any status" clearable>
          <el-option label="Active" value="ACTIVE" />
          <el-option label="Disabled" value="DISABLED" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="Search question, answer or keywords"
          clearable
          @keyup.enter="applyFilters"
        />
        <el-button type="primary" @click="applyFilters">Search</el-button>
        <el-button @click="resetFilters">Reset</el-button>
      </div>

      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="list-error" />

      <el-table v-loading="loading" :data="rows" row-key="id" style="width: 100%">
        <el-table-column label="Question" min-width="240">
          <template #default="{ row }">
            <div class="faq-question">{{ row.question }}</div>
            <div class="faq-course">{{ row.courseName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Answer" min-width="300">
          <template #default="{ row }">
            <div class="faq-answer">{{ row.answer }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Keywords" min-width="160">
          <template #default="{ row }">
            <span class="muted">{{ row.keywords || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="Hits" width="70" align="center" prop="hitCount" />
        <el-table-column label="Status" width="96">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Actions" width="210" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openEdit(row)">Edit</el-button>
            <el-button size="small" link type="primary" @click="toggleStatus(row)">
              {{ row.status === 'ACTIVE' ? 'Disable' : 'Enable' }}
            </el-button>
            <el-button size="small" link type="danger" @click="remove(row)">Delete</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty
        v-if="!rows.length && !loading"
        description="No FAQs yet. Add the first standard answer for a course."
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
      :title="editingId ? 'Edit FAQ' : 'Add FAQ'"
      width="640px"
      @closed="resetForm"
    >
      <el-form label-position="top">
        <el-form-item label="Course" required>
          <el-select v-model="form.courseId" placeholder="Select a course" style="width: 100%">
            <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="Question" required>
          <el-input v-model="form.question" maxlength="255" show-word-limit placeholder="The question as students ask it" />
        </el-form-item>
        <el-form-item label="Answer" required>
          <el-input
            v-model="form.answer"
            type="textarea"
            :rows="5"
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
        <el-button type="primary" :loading="saving" @click="save">
          {{ editingId ? 'Save changes' : 'Create FAQ' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminCourses, myCourses } from '../api/course'
import { createFaq, deleteFaq, pageFaqs, updateFaq } from '../api/faq'
import { useUserStore } from '../store/user'
import { statusLabel } from '../utils/format'

const store = useUserStore()

const courses = ref([])
const filters = reactive({ courseId: null, status: '', keyword: '' })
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
    const data = await pageFaqs({
      page: page.value,
      size,
      courseId: filters.courseId || undefined,
      status: filters.status || undefined,
      keyword: filters.keyword.trim() || undefined
    })
    rows.value = data.list || []
    total.value = data.total || 0
  } catch (e) {
    error.value = e.message || 'FAQs could not be loaded.'
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  page.value = 1
  fetchList()
}

function resetFilters() {
  filters.courseId = null
  filters.status = ''
  filters.keyword = ''
  page.value = 1
  fetchList()
}

function onPageChange(next) {
  page.value = next
  fetchList()
}

const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref(null)
const form = reactive({ courseId: null, question: '', answer: '', keywords: '', status: 'ACTIVE' })

function resetForm() {
  form.courseId = null
  form.question = ''
  form.answer = ''
  form.keywords = ''
  form.status = 'ACTIVE'
  editingId.value = null
}

function openCreate() {
  resetForm()
  if (filters.courseId) {
    form.courseId = filters.courseId
  } else if (courses.value.length === 1) {
    form.courseId = courses.value[0].id
  }
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.courseId = row.courseId
  form.question = row.question
  form.answer = row.answer
  form.keywords = row.keywords || ''
  form.status = row.status
  dialogVisible.value = true
}

async function save() {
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
  const payload = {
    courseId: form.courseId,
    question: form.question.trim(),
    answer: form.answer.trim(),
    keywords: form.keywords.trim(),
    status: form.status
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateFaq(editingId.value, payload)
      ElMessage.success('FAQ updated.')
    } else {
      await createFaq(payload)
      ElMessage.success('FAQ created.')
    }
    dialogVisible.value = false
    fetchList()
  } catch (e) {
    // The interceptor reports the error.
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const nextStatus = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  try {
    await updateFaq(row.id, {
      courseId: row.courseId,
      question: row.question,
      answer: row.answer,
      keywords: row.keywords || '',
      status: nextStatus
    })
    ElMessage.success(nextStatus === 'ACTIVE' ? 'FAQ enabled.' : 'FAQ disabled.')
    fetchList()
  } catch (e) {
    // The interceptor reports the error.
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `Delete the FAQ "${row.question}"? Students will no longer receive this standard answer.`,
      'Delete FAQ',
      { type: 'warning', confirmButtonText: 'Delete', cancelButtonText: 'Cancel' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteFaq(row.id)
    ElMessage.success('FAQ deleted.')
    fetchList()
  } catch (e) {
    // The interceptor reports the error.
  }
}

onMounted(async () => {
  await loadCourses()
  fetchList()
})
</script>

<style scoped>
.list-error {
  margin-bottom: 12px;
}

.faq-question {
  font-weight: 600;
  color: #253a52;
  line-height: 1.45;
  word-break: break-word;
}

.faq-course {
  margin-top: 3px;
  font-size: 12px;
  color: var(--qa-muted);
}

.faq-answer {
  font-size: 13px;
  line-height: 1.55;
  color: #33475e;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  word-break: break-word;
}
</style>
