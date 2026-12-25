<template>
  <div class="result-card surface">
    <div class="result-top">
      <span class="source-badge" :class="sourceClass">{{ sourceLabel }}</span>
      <span v-if="result.latencyMs !== null && result.latencyMs !== undefined" class="latency">
        answered in {{ result.latencyMs }} ms
      </span>
      <span v-if="result.createdAt" class="latency">{{ result.createdAt }}</span>
    </div>

    <div v-if="result.faq" class="faq-match">
      <div class="faq-label">
        Matched FAQ
        <span class="faq-type">
          {{ result.faq.matchType === 'EXACT' ? 'exact question match' : 'keyword match' }}
        </span>
        <span v-if="result.faq.courseName" class="faq-type">· {{ result.faq.courseName }}</span>
      </div>
      <div class="faq-question">{{ result.faq.question }}</div>
    </div>

    <div class="answer-text">{{ result.answer }}</div>

    <div v-if="passages.length" class="sources">
      <div class="sources-head">
        <h3>Sources</h3>
        <span class="sources-count">{{ passages.length }} cited passage{{ passages.length > 1 ? 's' : '' }}</span>
      </div>
      <PassageCard
        v-for="(passage, idx) in passages"
        :key="`${passage.chunkId}-${idx}`"
        :passage="passage"
        :index="idx + 1"
        @show-chunk="openChunk"
      />
    </div>
    <div v-else-if="isNoResult" class="no-sources">
      No matching passage was found in the course materials. Try different keywords or another course.
    </div>

    <!-- CR-5A (mid-term change): Helpful / Not helpful feedback on every answer. -->
    <div v-if="canFeedback" class="result-footer">
      <span class="footer-label">Was this answer helpful?</span>
      <el-button
        size="small"
        :type="feedback === 'UP' ? 'primary' : 'default'"
        :plain="feedback !== 'UP'"
        @click="mark(true)"
      >
        Helpful
      </el-button>
      <el-button
        size="small"
        :type="feedback === 'DOWN' ? 'danger' : 'default'"
        :plain="feedback !== 'DOWN'"
        @click="mark(false)"
      >
        Not helpful
      </el-button>
      <span v-if="feedback" class="feedback-recorded">
        {{ feedback === 'UP' ? 'Marked as helpful.' : 'Marked as not helpful.' }}
      </span>
    </div>

    <el-drawer v-model="chunkVisible" title="Cited passage" size="46%">
      <div v-if="chunkLoading" class="chunk-body">
        <el-skeleton :rows="6" animated />
      </div>
      <el-alert
        v-else-if="chunkError"
        :title="chunkError"
        type="error"
        :closable="false"
        show-icon
      />
      <div v-else-if="chunk" class="chunk-body">
        <div class="chunk-meta">
          <div class="chunk-title">{{ chunk.documentTitle }}</div>
          <div class="chunk-sub">
            <span v-if="chunk.courseName">{{ chunk.courseName }}</span>
            <span v-if="chunk.pageNo">Page {{ chunk.pageNo }}</span>
            <span v-if="chunk.heading">{{ chunk.heading }}</span>
            <span>Chunk index {{ chunk.chunkIndex }}</span>
            <span>{{ chunk.charCount }} characters</span>
          </div>
        </div>
        <div class="chunk-content">{{ chunk.content }}</div>
        <p class="chunk-note">
          This is the complete stored chunk, exactly as it was indexed. The highlighted excerpt above is
          generated at query time from this text.
        </p>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import PassageCard from './PassageCard.vue'
import { getChunk, sendFeedback } from '../api/qa'

const props = defineProps({
  result: { type: Object, required: true },
  showFeedback: { type: Boolean, default: true }
})
const emit = defineEmits(['feedback'])

const sourceLabels = {
  FAQ: 'Matched FAQ',
  EXTRACTIVE: 'Extractive answer',
  LLM: 'LLM answer',
  LLM_FALLBACK: 'Extractive fallback',
  NONE: 'No result'
}

const sourceLabel = computed(() => sourceLabels[props.result.answerSource] || props.result.answerSource)
const sourceClass = computed(() => `source-${(props.result.answerSource || 'NONE').toLowerCase()}`)
const passages = computed(() => props.result.passages || [])
const isNoResult = computed(() => props.result.answerSource === 'NONE')
const logId = computed(() => (props.result.logId !== undefined ? props.result.logId : props.result.id))
const canFeedback = computed(() => props.showFeedback && logId.value !== null && logId.value !== undefined)

const feedback = ref(props.result.feedback || null)
watch(
  () => props.result,
  (next) => {
    feedback.value = next ? next.feedback || null : null
  },
  { deep: true }
)

async function mark(helpful) {
  if (!canFeedback.value) {
    return
  }
  const target = helpful ? 'UP' : 'DOWN'
  if (feedback.value === target) {
    return
  }
  try {
    await sendFeedback(logId.value, helpful)
    feedback.value = target
    emit('feedback', { id: logId.value, helpful: target })
    ElMessage.success(helpful ? 'Thanks for the feedback.' : 'Thanks — recorded as not helpful.')
  } catch (e) {
    // The interceptor shows the error.
  }
}

const chunkVisible = ref(false)
const chunkLoading = ref(false)
const chunkError = ref('')
const chunk = ref(null)

async function openChunk(passage) {
  chunkVisible.value = true
  chunkLoading.value = true
  chunkError.value = ''
  chunk.value = null
  try {
    chunk.value = await getChunk(passage.chunkId)
  } catch (e) {
    chunkError.value = e.message || 'The cited passage could not be loaded.'
  } finally {
    chunkLoading.value = false
  }
}
</script>

<style scoped>
.result-card {
  padding: 20px 22px;
  min-height: 180px;
}

.result-top {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.source-badge {
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.3px;
  border-radius: 999px;
  padding: 3px 11px;
  border: 1px solid transparent;
}

.source-faq {
  background: #ecf8f0;
  color: #257a45;
  border-color: #c3e8cf;
}

.source-extractive {
  background: #edf3fb;
  color: #2f5a94;
  border-color: #c8d8ee;
}

.source-llm {
  background: #f3eefc;
  color: #6b44a8;
  border-color: #dbcdf3;
}

.source-llm_fallback {
  background: #fff5e6;
  color: #a8670a;
  border-color: #f3dcb7;
}

.source-none {
  background: #f3f4f6;
  color: #6b7280;
  border-color: #e1e4e8;
}

.latency {
  font-size: 12px;
  color: var(--qa-muted);
}

.faq-match {
  background: #f4faf6;
  border: 1px solid #d5ecdc;
  border-radius: 9px;
  padding: 10px 14px;
  margin-bottom: 14px;
}

.faq-label {
  font-size: 11px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.5px;
  color: #257a45;
}

.faq-type {
  margin-left: 8px;
  font-weight: 500;
  text-transform: none;
  letter-spacing: 0;
  color: #5b8a6c;
}

.faq-question {
  margin-top: 4px;
  font-size: 14px;
  font-weight: 600;
  color: #22422f;
}

.answer-text {
  white-space: pre-wrap;
  line-height: 1.75;
  font-size: 15px;
  color: #253a52;
  word-break: break-word;
}

.sources {
  margin-top: 22px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.sources-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.sources-head h3 {
  margin: 0;
  font-size: 15px;
}

.sources-count {
  font-size: 12px;
  color: var(--qa-muted);
}

.no-sources {
  margin-top: 16px;
  padding: 12px 14px;
  background: #f7f9fc;
  border: 1px dashed var(--qa-border);
  border-radius: 9px;
  color: var(--qa-muted);
  font-size: 13px;
  line-height: 1.5;
}

.result-footer {
  margin-top: 20px;
  padding-top: 14px;
  border-top: 1px solid var(--qa-border);
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.footer-label {
  font-size: 13px;
  color: var(--qa-muted);
}

.feedback-recorded {
  font-size: 12px;
  color: #257a45;
}

.chunk-body {
  padding: 0 4px;
}

.chunk-meta {
  border-bottom: 1px solid var(--qa-border);
  padding-bottom: 12px;
  margin-bottom: 14px;
}

.chunk-title {
  font-weight: 650;
  font-size: 15px;
}

.chunk-sub {
  margin-top: 6px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12px;
  color: var(--qa-muted);
}

.chunk-sub span {
  background: #f2f6fb;
  border-radius: 4px;
  padding: 1px 6px;
}

.chunk-content {
  white-space: pre-wrap;
  line-height: 1.8;
  font-size: 14px;
  color: #2b3f57;
  word-break: break-word;
}

.chunk-note {
  margin-top: 18px;
  font-size: 12px;
  color: var(--qa-muted);
  line-height: 1.5;
}
</style>
