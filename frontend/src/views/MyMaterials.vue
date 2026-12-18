<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">My materials</h1>
        <p class="page-subtitle">
          Upload course materials, watch the indexer, re-index when needed and inspect the extracted
          chunks that students will be cited to.
        </p>
      </div>
      <el-button type="primary" @click="openUpload">
        <el-icon><Upload /></el-icon>
        Upload material
      </el-button>
    </div>

    <div class="surface panel">
      <div class="filter-row">
        <el-select v-model="filters.courseId" placeholder="All my courses" clearable>
          <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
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
        <el-table-column label="Title" min-width="240">
          <template #default="{ row }">
            <div class="doc-title">{{ row.title }}</div>
            <div class="doc-sub">{{ row.originalName }}</div>
            <div class="doc-sub">Updated {{ row.updatedAt }}</div>
            <div v-if="row.parseError" class="parse-error">{{ row.parseError }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Course" min-width="140" prop="courseName" />
        <el-table-column label="Type" width="70">
          <template #default="{ row }">
            <el-tag size="small" type="info">{{ (row.fileType || '').toUpperCase() }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Size" width="80">
          <template #default="{ row }">{{ formatBytes(row.sizeBytes) }}</template>
        </el-table-column>
        <el-table-column label="Pages" width="64" align="center" prop="pageCount" />
        <el-table-column label="Chunks" width="82" align="center" prop="chunkCount" />
        <el-table-column label="Status" width="90">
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
        <el-table-column label="Actions" width="250" fixed="right">
          <template #default="{ row }">
            <el-button
              size="small"
              link
              type="primary"
              :disabled="row.status === 'PARSING'"
              @click="reindex(row)"
            >
              {{ row.status === 'FAILED' ? 'Retry' : 'Re-index' }}
            </el-button>
            <el-button size="small" link type="primary" @click="openChunks(row)">Chunks</el-button>
            <el-button size="small" link type="primary" @click="download(row)">Download</el-button>
            <el-button size="small" link type="danger" @click="remove(row)">Delete</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty
        v-if="!rows.length && !loading"
        description="No materials yet. Upload a PDF, DOCX, TXT or Markdown file to get started."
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

    <el-dialog v-model="uploadVisible" title="Upload course material" width="560px" @closed="resetUpload">
      <el-form label-position="top">
        <el-form-item label="Course" required>
          <el-select v-model="uploadForm.courseId" placeholder="Select a course you own" style="width: 100%">
            <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="Title (optional)">
          <el-input v-model="uploadForm.title" maxlength="200" placeholder="Defaults to the file name" />
        </el-form-item>
        <el-form-item label="Visibility">
          <el-radio-group v-model="uploadForm.visibility">
            <el-radio-button value="PUBLIC">Public</el-radio-button>
            <el-radio-button value="PRIVATE">Private</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="File" required>
          <el-upload
            ref="uploadRef"
            v-model:file-list="fileList"
            drag
            :auto-upload="false"
            :limit="1"
            accept=".pdf,.docx,.txt,.md"
            :on-change="handleFileChange"
            :on-remove="handleFileRemove"
            :on-exceed="handleExceed"
          >
            <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
            <div class="el-upload__text">Drop a file here or <em>click to select</em></div>
            <template #tip>
              <div class="el-upload__tip">
                PDF, DOCX, TXT or MD · up to 20 MB · private materials are still searchable for you and
                administrators
              </div>
            </template>
          </el-upload>
        </el-form-item>
        <el-progress v-if="uploading" :percentage="uploadPercent" :stroke-width="10" />
      </el-form>
      <template #footer>
        <el-button :disabled="uploading" @click="uploadVisible = false">Cancel</el-button>
        <el-button type="primary" :loading="uploading" @click="submitUpload">Upload</el-button>
      </template>
    </el-dialog>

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
import { myCourses } from '../api/course'
import {
  deleteDocument,
  documentChunks,
  documentFileUrl,
  pageDocuments,
  reindexDocument,
  updateDocumentVisibility,
  uploadDocument
} from '../api/document'
import { formatBytes, statusLabel, statusTagType } from '../utils/format'

const statuses = ['UPLOADED', 'PARSING', 'INDEXED', 'FAILED']
const size = 10
const chunkSize = 10

const courses = ref([])
const filters = reactive({ courseId: null, status: '', keyword: '' })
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
      status: filters.status || undefined,
      keyword: filters.keyword.trim() || undefined
    })
    rows.value = data.list || []
    total.value = data.total || 0
  } catch (e) {
    if (!silent) {
      error.value = e.message || 'The materials could not be loaded.'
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
  filters.status = ''
  filters.keyword = ''
  page.value = 1
  fetchList()
}

function onPageChange(next) {
  page.value = next
  fetchList()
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
    ElMessage.success(
      makePublic ? 'The document is now public.' : 'The document is now private for students.'
    )
  } catch (e) {
    // The switch is bound to row.visibility, so it stays in the previous state.
  }
}

function download(row) {
  window.open(documentFileUrl(row.id, { download: true }), '_blank', 'noopener')
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `Delete "${row.title}"? Its chunks, citations and stored file will be removed and it will no longer appear in any search result.`,
      'Delete material',
      { type: 'warning', confirmButtonText: 'Delete', cancelButtonText: 'Cancel' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteDocument(row.id)
    ElMessage.success('The material has been deleted.')
    await fetchList(true)
  } catch (e) {
    // The interceptor reports the error.
  }
}

// ------------------------------------------------------------------ upload

const uploadVisible = ref(false)
const uploadRef = ref(null)
const fileList = ref([])
const selectedFile = ref(null)
const uploading = ref(false)
const uploadPercent = ref(0)
const uploadForm = reactive({ courseId: null, title: '', visibility: 'PUBLIC' })

function openUpload() {
  uploadVisible.value = true
  if (courses.value.length === 1) {
    uploadForm.courseId = courses.value[0].id
  }
}

function resetUpload() {
  uploadForm.courseId = null
  uploadForm.title = ''
  uploadForm.visibility = 'PUBLIC'
  fileList.value = []
  selectedFile.value = null
  uploading.value = false
  uploadPercent.value = 0
}

function handleFileChange(uploadFile) {
  selectedFile.value = uploadFile.raw || null
}

function handleFileRemove() {
  selectedFile.value = null
}

function handleExceed() {
  ElMessage.warning('Only one file can be uploaded at a time. Remove the current file first.')
}

async function submitUpload() {
  if (!uploadForm.courseId) {
    ElMessage.warning('Please choose a course.')
    return
  }
  if (!selectedFile.value) {
    ElMessage.warning('Please choose a file to upload.')
    return
  }
  if (selectedFile.value.size > 20 * 1024 * 1024) {
    ElMessage.warning('File is too large. The maximum size is 20 MB.')
    return
  }
  const formData = new FormData()
  formData.append('file', selectedFile.value, selectedFile.value.name)
  formData.append('courseId', uploadForm.courseId)
  formData.append('visibility', uploadForm.visibility)
  if (uploadForm.title.trim()) {
    formData.append('title', uploadForm.title.trim())
  }
  uploading.value = true
  uploadPercent.value = 0
  try {
    const data = await uploadDocument(formData, (event) => {
      if (event.total) {
        uploadPercent.value = Math.min(99, Math.round((event.loaded / event.total) * 100))
      }
    })
    uploadPercent.value = 100
    ElMessage.success(data.duplicated ? data.message : 'Upload accepted. Indexing has started.')
    uploadVisible.value = false
    await fetchList(true)
    ensurePolling()
  } catch (e) {
    // The interceptor reports the error and the dialog stays open.
  } finally {
    uploading.value = false
  }
}

// ------------------------------------------------------------------ chunk inspector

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
    courses.value = await myCourses()
  } catch (e) {
    courses.value = []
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
