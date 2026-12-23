<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">Statistics</h1>
        <p class="page-subtitle">
          Course-level insight into materials and questions. Every number is computed by SQL
          aggregation over the live database.
        </p>
      </div>
      <el-button :loading="exporting" @click="exportQueries">
        <el-icon><Download /></el-icon>
        Export queries (Excel)
      </el-button>
    </div>

    <div class="surface panel filter-panel">
      <div class="filter-row no-margin">
        <el-select v-model="courseId" placeholder="All accessible courses" clearable filterable>
          <el-option v-for="course in courses" :key="course.id" :label="course.name" :value="course.id" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          unlink-panels
          range-separator="to"
          start-placeholder="From date"
          end-placeholder="To date"
          value-format="YYYY-MM-DD"
          format="YYYY-MM-DD"
          style="width: 280px"
        />
        <el-button type="primary" :loading="loading" @click="fetchStats">Apply filters</el-button>
        <el-button @click="resetFilters">Reset</el-button>
      </div>
    </div>

    <div v-if="loading && !stats" class="surface panel">
      <el-skeleton :rows="6" animated />
    </div>
    <el-alert v-else-if="error" :title="error" type="error" show-icon :closable="false" />
    <template v-else-if="stats">
      <div class="stat-grid">
        <div class="surface stat-card">
          <div class="stat-value">{{ stats.totalQuestions }}</div>
          <div class="stat-label">Total questions</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value danger">{{ formatPercent(stats.noResultRate) }}</div>
          <div class="stat-label">No-result rate</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value success">{{ formatPercent(stats.faqHitRate) }}</div>
          <div class="stat-label">FAQ hit rate</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value danger">{{ stats.lowSatisfactionCount }}</div>
          <div class="stat-label">Not-helpful ratings · {{ formatPercent(stats.lowSatisfactionRate) }}</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value">{{ stats.medianLatencyMs }} ms</div>
          <div class="stat-label">Median latency</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value">{{ stats.indexedDocuments }} / {{ stats.totalDocuments }}</div>
          <div class="stat-label">Indexed documents</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value">{{ stats.chunkCount }}</div>
          <div class="stat-label">Searchable chunks</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value">{{ stats.pendingDocuments }}</div>
          <div class="stat-label">Pending / parsing</div>
        </div>
        <div class="surface stat-card">
          <div class="stat-value danger">{{ stats.failedDocuments }}</div>
          <div class="stat-label">Failed documents</div>
        </div>
      </div>

      <div class="two-col">
        <div class="surface panel">
          <h2 class="section-title">Documents by status</h2>
          <div class="status-list">
            <div v-for="item in stats.documentsByStatus" :key="item.status" class="status-item">
              <el-tag :type="statusTagType(item.status)" size="small">
                {{ statusLabel(item.status) }}
              </el-tag>
              <span class="status-count">{{ item.documentCount }}</span>
            </div>
          </div>

          <h2 class="section-title spaced">Answer sources</h2>
          <div v-if="stats.answerSources && stats.answerSources.length" class="source-list">
            <div v-for="item in stats.answerSources" :key="item.answerSource" class="source-row">
              <span class="source-dot" :class="sourceClass(item.answerSource)"></span>
              <span class="source-name">{{ sourceLabel(item.answerSource) }}</span>
              <span class="source-count">{{ item.questionCount }}</span>
              <span class="source-pct">{{ shareText(item.questionCount) }}</span>
            </div>
          </div>
          <el-empty v-else :image-size="60" description="No answered questions in this range." />
        </div>

        <div class="surface panel">
          <h2 class="section-title">Questions per day</h2>
          <div v-if="stats.questionsByDay && stats.questionsByDay.length" class="daily-chart">
            <div v-for="item in stats.questionsByDay" :key="item.day" class="bar-row">
              <span class="bar-label">{{ item.day }}</span>
              <div class="bar-track">
                <div class="bar-fill" :style="{ width: barWidth(item.questionCount) }"></div>
              </div>
              <span class="bar-count">{{ item.questionCount }}</span>
            </div>
          </div>
          <el-empty v-else :image-size="60" description="No questions in this date range." />
        </div>
      </div>

      <div class="two-col">
        <div class="surface panel">
          <h2 class="section-title">Top 10 questions</h2>
          <el-table
            :data="stats.topQuestions"
            style="width: 100%"
            empty-text="No questions in this range"
          >
            <el-table-column label="Question" min-width="220">
              <template #default="{ row }">
                <div class="top-question">{{ row.question }}</div>
              </template>
            </el-table-column>
            <el-table-column label="Asked" width="80" align="center" prop="questionCount" />
            <el-table-column label="" width="120" align="right">
              <template #default="{ row }">
                <el-button size="small" link type="primary" @click="openQuestion(row)">
                  View passages
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div class="surface panel">
          <h2 class="section-title">Top 10 cited documents</h2>
          <el-table
            :data="stats.topDocuments"
            style="width: 100%"
            empty-text="No citations in this range"
          >
            <el-table-column label="Document" min-width="200">
              <template #default="{ row }">
                <div class="top-question">{{ row.title }}</div>
                <div class="sub">{{ row.courseName }}</div>
              </template>
            </el-table-column>
            <el-table-column label="Citations" width="90" align="center" prop="citationCount" />
          </el-table>
        </div>
      </div>
    </template>

    <el-dialog v-model="detailVisible" title="Passages shown for this question" width="860px" top="5vh">
      <div v-if="detailLoading" class="loading-box">
        <el-skeleton :rows="6" animated />
      </div>
      <el-alert
        v-else-if="detailError"
        :title="detailError"
        type="error"
        show-icon
        :closable="false"
      />
      <template v-else-if="detail">
        <div class="detail-question">{{ detail.question }}</div>
        <div class="detail-meta">
          Asked at {{ detail.createdAt }}<span v-if="detail.courseName"> · {{ detail.courseName }}</span>
        </div>
        <AnswerResult :result="detail" :show-feedback="false" />
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AnswerResult from '../components/AnswerResult.vue'
import { adminCourses, myCourses } from '../api/course'
import { getStatsOverview, getStatsQueryDetail, exportStatsQueries } from '../api/stats'
import { useUserStore } from '../store/user'
import {
  formatPercent,
  sourceClass,
  sourceLabel,
  statusLabel,
  statusTagType
} from '../utils/format'

const store = useUserStore()

const courses = ref([])
const courseId = ref(null)
const dateRange = ref([])
const stats = ref(null)
const loading = ref(false)
const error = ref('')

const maxDaily = computed(() => {
  if (!stats.value || !stats.value.questionsByDay) {
    return 0
  }
  return Math.max(1, ...stats.value.questionsByDay.map((item) => item.questionCount))
})

function barWidth(count) {
  return `${Math.max(2, Math.round((count / maxDaily.value) * 100))}%`
}

function shareText(count) {
  const total = stats.value ? stats.value.totalQuestions : 0
  if (!total) {
    return '0%'
  }
  return `${((count / total) * 100).toFixed(1)}%`
}

function currentParams() {
  return {
    courseId: courseId.value || undefined,
    from: dateRange.value && dateRange.value.length === 2 ? dateRange.value[0] : undefined,
    to: dateRange.value && dateRange.value.length === 2 ? dateRange.value[1] : undefined
  }
}

async function fetchStats() {
  loading.value = true
  error.value = ''
  try {
    stats.value = await getStatsOverview(currentParams())
  } catch (e) {
    error.value = e.message || 'Statistics could not be loaded.'
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  courseId.value = null
  dateRange.value = []
  fetchStats()
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detail = ref(null)

async function openQuestion(row) {
  if (!row.logId) {
    ElMessage.warning('No stored query is available for this question.')
    return
  }
  detailVisible.value = true
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  try {
    detail.value = await getStatsQueryDetail(row.logId)
  } catch (e) {
    detailError.value = e.message || 'The passages could not be loaded.'
  } finally {
    detailLoading.value = false
  }
}

const exporting = ref(false)

function filenameFromDisposition(disposition) {
  if (!disposition) {
    return null
  }
  const utf8 = /filename\*=UTF-8''([^;]+)/i.exec(disposition)
  if (utf8) {
    return decodeURIComponent(utf8[1])
  }
  const plain = /filename="?([^";]+)"?/i.exec(disposition)
  return plain ? plain[1] : null
}

async function exportQueries() {
  if (exporting.value) {
    return
  }
  exporting.value = true
  try {
    const response = await exportStatsQueries(currentParams())
    const blob = response.data
    const filename =
      filenameFromDisposition(response.headers['content-disposition']) ||
      `qa-queries-${new Date().toISOString().slice(0, 10)}.xlsx`
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = filename
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    URL.revokeObjectURL(url)
    ElMessage.success('The query log has been exported.')
  } catch (e) {
    // The interceptor reports the error.
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  try {
    courses.value = store.isAdmin ? await adminCourses({}) : await myCourses()
  } catch (e) {
    courses.value = []
  }
  fetchStats()
})
</script>

<style scoped>
.filter-panel {
  margin-bottom: 16px;
}

.no-margin {
  margin-bottom: 0;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(168px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat-card {
  padding: 16px 18px;
}

.stat-value {
  font-size: 26px;
  font-weight: 700;
  color: #2f5a94;
  line-height: 1.15;
}

.stat-value.danger {
  color: #c45656;
}

.stat-value.success {
  color: #257a45;
}

.stat-label {
  margin-top: 6px;
  font-size: 12px;
  color: var(--qa-muted);
}

.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  margin-bottom: 14px;
}

.section-title {
  margin: 0 0 12px;
  font-size: 15px;
  font-weight: 650;
}

.section-title.spaced {
  margin-top: 22px;
}

.status-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.status-item {
  display: flex;
  align-items: center;
  gap: 8px;
  border: 1px solid var(--qa-border);
  border-radius: 9px;
  padding: 8px 12px;
  min-width: 120px;
}

.status-count {
  font-weight: 700;
  color: #33475e;
  margin-left: auto;
}

.source-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.source-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.source-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #9db7dd;
}

.source-dot.source-faq {
  background: #47a66b;
}

.source-dot.source-extractive {
  background: #3b6fb6;
}

.source-dot.source-llm {
  background: #7c5bb8;
}

.source-dot.source-llm_fallback {
  background: #d08a1c;
}

.source-dot.source-none {
  background: #9aa3ae;
}

.source-name {
  color: #33475e;
}

.source-count {
  margin-left: auto;
  font-weight: 650;
}

.source-pct {
  width: 56px;
  text-align: right;
  font-size: 12px;
  color: var(--qa-muted);
}

.daily-chart {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.bar-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.bar-label {
  width: 86px;
  color: var(--qa-muted);
  white-space: nowrap;
}

.bar-track {
  flex: 1;
  height: 14px;
  background: #f0f4fa;
  border-radius: 7px;
  overflow: hidden;
}

.bar-fill {
  height: 100%;
  background: linear-gradient(90deg, #6d94cc, #3b6fb6);
  border-radius: 7px;
  transition: width 0.25s ease;
}

.bar-count {
  width: 30px;
  text-align: right;
  color: #33475e;
  font-weight: 600;
}

.top-question {
  font-weight: 550;
  color: #253a52;
  line-height: 1.45;
  word-break: break-word;
}

.sub {
  font-size: 12px;
  color: var(--qa-muted);
  margin-top: 2px;
}

.loading-box {
  padding: 12px 4px;
}

.detail-question {
  font-size: 18px;
  font-weight: 650;
  line-height: 1.4;
}

.detail-meta {
  margin: 6px 0 14px;
  font-size: 12px;
  color: var(--qa-muted);
}

@media (max-width: 960px) {
  .two-col {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .filter-row .el-select,
  .filter-row .el-date-editor {
    width: 100% !important;
  }
}
</style>
