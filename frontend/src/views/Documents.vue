<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">Document repository</h1>
        <p class="page-subtitle">
          Every material uploaded across instructors. Filter the repository, inspect chunks, retry
          failed indexing and moderate visibility.
        </p>
      </div>
    </div>

    <div class="surface panel">
      <div class="filter-row">
        <el-select v-model="filters.courseId" placeholder="All courses" clearable filterable>
          <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
        </el-select>
        <el-select v-model="filters.uploaderId" placeholder="All uploaders" clearable filterable>
          <el-option
            v-for="user in instructors"
            :key="user.id"
            :label="`${user.realName} (${user.username})`"
            :value="user.id"
          />
        </el-select>
        <el-select v-model="filters.status" placeholder="Any status" clearable>
          <el-option v-for="s in statuses" :key="s" :label="statusLabel(s)" :value="s" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="Search title or file name"
          clearable
          @keyup.enter="applyFilters"
        />
        <el-button type="primary" @click="applyFilters">Search</el-button>
        <el-button @click="resetFilters">Reset</el-button>
      </div>

      <div class="table-toolbar">
        <span class="muted">{{ total }} document{{ total === 1 ? '' : 's' }}</span>
        <span v-if="hasParsing" class="poll-hint">
          <el-icon class="is-loading"><Loading /></el-icon>
          Indexing in progress — refreshing every 2 seconds
        </span>
      </div>

      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="list-error" />

      <el-table v-loading="loading" :data="rows" row-key="id" style="width: 100%">
        <el-table-column label="Title" min-width="220">
          <template #default="{ row }">
            <div class="doc-title">{{ row.title }}</div>
            <div class="doc-sub">{{ row.originalName }}</div>
            <div class="doc-sub">Updated {{ row.updatedAt }}</div>
            <div v-if="row.parseError" class="parse-error">{{ row.parseError }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Course" min-width="130" prop="courseName" />
        <el-table-column label="Uploader" min-width="100" prop="uploaderName" />
        <el-table-column label="File" width="96">
          <template #default="{ row }">
            <el-tag size="small" type="info">{{ (row.fileType || '').toUpperCase() }}</el-tag>
            <div class="doc-sub">{{ formatBytes(row.sizeBytes) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Content" width="106">
          <template #default="{ row }">
            <div>{{ row.pageCount }} page{{ row.pageCount === 1 ? '' : 's' }}</div>
            <div class="doc-sub">{{ row.chunkCount }} chunk{{ row.chunkCount === 1 ? '' : 's' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Status" width="86">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Visibility" width="110">
          <template #default="{ row }">
            <el-switch
              :model-value="row.visibility === 'PUBLIC'"
              inline-prompt
              active-text="Public"
              inactive-text="Private"
              @change="(val) => changeVisibility(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column label="Actions" width="260" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openChunks(row)">Chunks</el-button>
            <el-button size="small" link type="primary" @click="preview(row)">Preview</el-button>
            <el-button
              size="small"
              link
              type="primary"
              :disabled="row.status === 'PARSING'"
              @click="reindex(row)"
            >
              {{ row.status === 'FAILED' ? 'Retry' : 'Re-index' }}
            </el-button>
            <el-button size="small" link type="danger" @click="remove(row)">Delete</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!rows.length && !loading" description="No documents match these filters." />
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

    <el-drawer v-model="chunksVisible" :title="chunksTitle" size="52%">
      <div v-loading="chunksLoading" class="chunks-body">
        <el-alert v-if="chunksError" :title="chunksError" type="error" show-icon :closable="false" />
        <el-empty
          v-else-if="!chunksRows.length && !chunksLoading"
          description="No chunks are stored for this document yet."
        />
        <template v-else>
          <div v-for="chunk in chunksRows" :key="chunk.id" class="chunk-item">
            <div class="chunk-head">
              <span class="chunk-index">#{{ chunk.chunkIndex }}</span>
              <span v-if="chunk.pageNo" class="chunk-tag">Page {{ chunk.pageNo }}</span>
              <span v-if="chunk.heading" class="chunk-tag">{{ chunk.heading }}</span>
              <span class="chunk-chars">{{ chunk.charCount }} chars</span>
            </div>
            <div class="chunk-text">{{ chunk.content }}</div>
          </div>
          <div class="pagination-row">
            <el-pagination
              small
              layout="prev, pager, next"
              :total="chunksTotal"
              :page-size="chunkSize"
              :current-page="chunksPage"
              @current-change="onChunksPage"
            />
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminCourses } from '../api/course'
import {
  deleteDocument,
  documentChunks,
  documentFileUrl,
  pageDocuments,
  reindexDocument,
  updateDocumentVisibility
} from '../api/document'
import { instructorOptions } from '../api/user'
import { formatBytes, statusLabel, statusTagType } from '../utils/format'

const statuses = ['UPLOADED', 'PARSING', 'INDEXED', 'FAILED']
const size = 10
const chunkSize = 10

const courses = ref([])
const instructors = ref([])
const filters = reactive({ courseId: null, uploaderId: null, status: '', keyword: '' })
const rows = ref([])
const total = ref(0)
const page = ref(1)
const loading = ref(false)
const error = ref('')

const hasParsing = computed(() =>
  rows.value.some((row) => row.status === 'PARSING' || row.status === 'UPLOADED')
)

let pollTimer = null
let pollBusy = false

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function ensurePolling() {
  if (hasParsing.value && !pollTimer) {
    pollTimer = setInterval(async () => {
      if (pollBusy) {
        return
      }
      pollBusy = true
      try {
        await fetchList(true)
      } finally {
        pollBusy = false
      }
    }, 2000)
  } else if (!hasParsing.value) {
    stopPolling()
  }
}

async function fetchList(silent = false) {
  if (!silent) {
    loading.value = true
  }
  error.value = ''
  try {
    const data = await pageDocuments({
      page: page.value,
      size,
      courseId: filters.courseId || undefined,
      uploaderId: filters.uploaderId || undefined,
      status: filters.status || undefined,
      keyword: filters.keyword.trim() || undefined
    })
    rows.value = data.list || []
    total.value = data.total || 0
  } catch (e) {
    if (!silent) {
      error.value = e.message || 'The repository could not be loaded.'
    }
  } finally {
    if (!silent) {
      loading.value = false
    }
    ensurePolling()
  }
}

function applyFilters() {
  page.value = 1
  fetchList()
}

function resetFilters() {
  filters.courseId = null
  filters.uploaderId = null
  filters.status = ''
  filters.keyword = ''
  page.value = 1
  fetchList()
}

function onPageChange(next) {
  page.value = next
  fetchList()
}

function preview(row) {
  window.open(documentFileUrl(row.id), '_blank', 'noopener')
}

async function reindex(row) {
  try {
    await reindexDocument(row.id)
    ElMessage.success(
      row.status === 'FAILED' ? 'Retry started. Indexing will resume shortly.' : 'Re-indexing started.'
    )
    await fetchList(true)
    ensurePolling()
  } catch (e) {
    // The interceptor reports the error.
  }
}

async function changeVisibility(row, makePublic) {
  try {
    const updated = await updateDocumentVisibility(row.id, makePublic ? 'PUBLIC' : 'PRIVATE')
    row.visibility = updated.visibility
    ElMessage.success(makePublic ? 'The document is now public.' : 'The document is now private.')
  } catch (e) {
    // The switch keeps the previous state because it is bound to row.visibility.
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `Delete "${row.title}" (uploaded by ${row.uploaderName})? Its chunks, citations and stored file will be removed.`,
      'Delete document',
      { type: 'warning', confirmButtonText: 'Delete', cancelButtonText: 'Cancel' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteDocument(row.id)
    ElMessage.success('The document has been deleted.')
    await fetchList(true)
  } catch (e) {
    // The interceptor reports the error.
  }
}

const chunksVisible = ref(false)
const chunksTitle = ref('Chunks')
const chunksDocId = ref(null)
const chunksPage = ref(1)
const chunksTotal = ref(0)
const chunksRows = ref([])
const chunksLoading = ref(false)
const chunksError = ref('')

function openChunks(row) {
  chunksTitle.value = `Chunks — ${row.title}`
  chunksDocId.value = row.id
  chunksPage.value = 1
  chunksVisible.value = true
  loadChunks()
}

async function loadChunks() {
  chunksLoading.value = true
  chunksError.value = ''
  try {
    const data = await documentChunks(chunksDocId.value, { page: chunksPage.value, size: chunkSize })
    chunksRows.value = data.list || []
    chunksTotal.value = data.total || 0
  } catch (e) {
    chunksError.value = e.message || 'The chunks could not be loaded.'
    chunksRows.value = []
  } finally {
    chunksLoading.value = false
  }
}

function onChunksPage(next) {
  chunksPage.value = next
  loadChunks()
}

onMounted(async () => {
  try {
    courses.value = await adminCourses({})
  } catch (e) {
    courses.value = []
  }
  try {
    instructors.value = await instructorOptions()
  } catch (e) {
    instructors.value = []
  }
  fetchList()
})

onUnmounted(() => {
  stopPolling()
})
</script>

<style scoped>
.table-toolbar .poll-hint {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #a8670a;
  background: #fff5e6;
  border-radius: 999px;
  padding: 4px 12px;
}

.list-error {
  margin-bottom: 12px;
}

.doc-title {
  font-weight: 600;
  color: #253a52;
  line-height: 1.4;
  word-break: break-word;
}

.doc-sub {
  font-size: 12px;
  color: var(--qa-muted);
  margin-top: 2px;
  word-break: break-all;
}

.chunks-body {
  min-height: 200px;
}

.chunk-item {
  border: 1px solid var(--qa-border);
  border-radius: 9px;
  padding: 12px 14px;
  margin-bottom: 10px;
  background: #fff;
}

.chunk-head {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}

.chunk-index {
  font-weight: 700;
  color: #3b6fb6;
  font-size: 13px;
}

.chunk-tag {
  font-size: 11px;
  color: #4b5b70;
  background: #f2f6fb;
  border-radius: 4px;
  padding: 1px 6px;
}

.chunk-chars {
  margin-left: auto;
  font-size: 11px;
  color: var(--qa-muted);
}

.chunk-text {
  white-space: pre-wrap;
  font-size: 13px;
  line-height: 1.7;
  color: #33475e;
  word-break: break-word;
}
</style>
