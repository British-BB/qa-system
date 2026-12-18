<template>
  <article class="passage-card">
    <div class="passage-head">
      <div class="passage-index">[{{ index }}]</div>
      <div class="passage-main">
        <div class="passage-title">{{ passage.documentTitle }}</div>
        <div class="passage-meta">
          <span v-if="passage.courseName" class="meta-chip">{{ passage.courseName }}</span>
          <span v-if="passage.pageNo" class="meta-chip">Page {{ passage.pageNo }}</span>
          <span v-if="passage.heading" class="meta-heading">{{ passage.heading }}</span>
        </div>
      </div>
      <div class="passage-score" title="Rerank score (0.55 match + 0.30 coverage + 0.15 proximity)">
        score {{ scoreText }}
      </div>
    </div>

    <div class="passage-snippet" v-html="passage.snippet"></div>

    <div class="passage-actions">
      <el-button size="small" link type="primary" @click="openDocument">View in document</el-button>
      <el-button size="small" link type="primary" @click="emit('show-chunk', passage)">
        Show full chunk
      </el-button>
      <span class="cite-hint">Document #{{ passage.documentId }} · Chunk #{{ passage.chunkId }}</span>
    </div>
  </article>
</template>

<script setup>
import { computed } from 'vue'
import { documentFileUrl } from '../api/document'

const props = defineProps({
  passage: { type: Object, required: true },
  index: { type: Number, required: true }
})
const emit = defineEmits(['show-chunk'])

const scoreText = computed(() => {
  if (props.passage.score === null || props.passage.score === undefined) {
    return '—'
  }
  return Number(props.passage.score).toFixed(2)
})

function openDocument() {
  const url = documentFileUrl(props.passage.documentId, { page: props.passage.pageNo })
  window.open(url, '_blank', 'noopener')
}
</script>

<style scoped>
.passage-card {
  border: 1px solid var(--qa-border);
  border-radius: 10px;
  padding: 14px 16px;
  background: #fff;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.passage-card:hover {
  border-color: #c8d8ee;
  box-shadow: 0 4px 14px rgba(31, 61, 105, 0.07);
}

.passage-head {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.passage-index {
  color: #3b6fb6;
  font-weight: 700;
  font-size: 14px;
  padding-top: 1px;
}

.passage-main {
  min-width: 0;
  flex: 1;
}

.passage-title {
  font-weight: 650;
  font-size: 14px;
  line-height: 1.4;
  word-break: break-word;
}

.passage-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-top: 5px;
  font-size: 12px;
  color: var(--qa-muted);
}

.meta-chip {
  background: #f2f6fb;
  border-radius: 4px;
  padding: 1px 6px;
}

.meta-heading {
  color: #4b5b70;
  word-break: break-word;
}

.passage-score {
  font-size: 12px;
  color: #3b6fb6;
  background: #edf3fb;
  border-radius: 999px;
  padding: 2px 9px;
  white-space: nowrap;
}

.passage-snippet {
  margin: 10px 0 8px;
  font-size: 14px;
  line-height: 1.75;
  color: #33475e;
  word-break: break-word;
}

.passage-snippet :deep(em) {
  font-style: normal;
  background: #fff1b8;
  color: #7a4b00;
  padding: 0 2px;
  border-radius: 2px;
}

.passage-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.cite-hint {
  margin-left: auto;
  font-size: 11px;
  color: #93a1b5;
}
</style>
