<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">My query history</h1>
        <p class="page-subtitle">
          Every question you asked is logged with the answer and the passages that were shown.
        </p>
      </div>
      <el-button type="primary" @click="router.push('/ask')">Ask a new question</el-button>
    </div>

    <div class="surface panel">
      <div v-if="loading && !items.length" class="loading-box">
        <el-skeleton :rows="5" animated />
      </div>
      <el-alert v-else-if="error" :title="error" type="error" show-icon :closable="false" />
      <el-empty
        v-else-if="!items.length"
        description="No questions yet. Ask your first question and it will appear here."
      >
        <el-button type="primary" @click="router.push('/ask')">Go to Ask</el-button>
      </el-empty>
      <template v-else>
        <el-table v-loading="loading" :data="items" row-key="id" style="width: 100%">
          <el-table-column label="Question" min-width="300">
            <template #default="{ row }">
              <div class="question-cell">{{ row.question }}</div>
              <div v-if="row.courseName" class="sub">{{ row.courseName }}</div>
            </template>
          </el-table-column>
          <el-table-column label="Answer" width="170">
            <template #default="{ row }">
              <span class="source-badge" :class="sourceClass(row.answerSource)">
                {{ sourceLabel(row.answerSource) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="Sources" width="90" align="center">
            <template #default="{ row }">{{ row.passageCount || 0 }}</template>
          </el-table-column>
          <el-table-column label="Latency" width="100" align="center">
            <template #default="{ row }">{{ row.latencyMs }} ms</template>
          </el-table-column>
          <el-table-column label="Feedback" width="110">
            <template #default="{ row }">{{ feedbackLabel(row.feedback) }}</template>
          </el-table-column>
          <el-table-column label="Asked at" width="170">
            <template #default="{ row }">{{ row.createdAt }}</template>
          </el-table-column>
          <el-table-column label="Actions" width="120" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" link @click="openDetail(row.id)">
                View answer
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pagination-row">
          <el-pagination
            background
            layout="total, prev, pager, next"
            :total="total"
            :page-size="size"
            :current-page="page"
            @current-change="onPageChange"
          />
        </div>
      </template>
    </div>

    <el-dialog v-model="detailVisible" title="Past answer" width="860px" top="5vh">
      <div v-if="detailLoading" class="loading-box">
        <el-skeleton :rows="6" animated />
      </div>
      <el-alert v-else-if="detailError" :title="detailError" type="error" show-icon :closable="false" />
      <template v-else-if="detail">
        <div class="detail-question">{{ detail.question }}</div>
        <div class="detail-meta">
          Asked at {{ detail.createdAt }}
          <span v-if="detail.courseName"> · {{ detail.courseName }}</span>
        </div>
        <AnswerResult :result="detail" @feedback="onFeedback" />
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AnswerResult from '../components/AnswerResult.vue'
import { getHistory, getHistoryDetail } from '../api/qa'

const route = useRoute()
const router = useRouter()

const items = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const error = ref('')

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detail = ref(null)

const sourceLabels = {
  FAQ: 'Matched FAQ',
  EXTRACTIVE: 'Extractive answer',
  LLM: 'LLM answer',
  LLM_FALLBACK: 'Extractive fallback',
  NONE: 'No result'
}

function sourceLabel(source) {
  return sourceLabels[source] || source
}

function sourceClass(source) {
  return `source-${(source || 'none').toLowerCase()}`
}

function feedbackLabel(feedback) {
  if (feedback === 'UP') {
    return 'Helpful'
  }
  if (feedback === 'DOWN') {
    return 'Not helpful'
  }
  return '—'
}

async function fetchList() {
  loading.value = true
  error.value = ''
  try {
    const data = await getHistory({ page: page.value, size })
    items.value = data.list || []
    total.value = data.total || 0
  } catch (e) {
    error.value = e.message || 'History could not be loaded.'
  } finally {
    loading.value = false
  }
}

function onPageChange(next) {
  page.value = next
  fetchList()
}

async function openDetail(logId) {
  detailVisible.value = true
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  try {
    detail.value = await getHistoryDetail(logId)
  } catch (e) {
    detailError.value = e.message || 'This answer could not be loaded.'
  } finally {
    detailLoading.value = false
  }
}

function onFeedback({ id, helpful }) {
  const item = items.value.find((entry) => entry.id === id)
  if (item) {
    item.feedback = helpful
  }
}

onMounted(async () => {
  await fetchList()
  if (route.query.open) {
    const id = Number(route.query.open)
    if (!Number.isNaN(id)) {
      openDetail(id)
    }
  }
})
</script>

<style scoped>
.loading-box {
  padding: 16px 4px;
}

.question-cell {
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

.source-badge {
  font-size: 12px;
  font-weight: 600;
  border-radius: 999px;
  padding: 2px 9px;
  white-space: nowrap;
}

.source-faq {
  background: #ecf8f0;
  color: #257a45;
}

.source-extractive {
  background: #edf3fb;
  color: #2f5a94;
}

.source-llm {
  background: #f3eefc;
  color: #6b44a8;
}

.source-llm_fallback {
  background: #fff5e6;
  color: #a8670a;
}

.source-none {
  background: #f3f4f6;
  color: #6b7280;
}

.detail-question {
  font-size: 18px;
  font-weight: 650;
  color: #1f2d3d;
  line-height: 1.4;
}

.detail-meta {
  margin: 6px 0 14px;
  font-size: 12px;
  color: var(--qa-muted);
}
</style>
