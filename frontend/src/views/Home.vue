<template>
  <div class="page">
    <div class="surface hero">
      <div>
        <h1 class="hero-title">Welcome back, {{ store.displayName }}</h1>
        <p v-if="isStudent" class="hero-text">
          Ask questions across your courses and check the exact document, page and passage behind every
          answer.
        </p>
        <p v-else class="hero-text">
          Keep the course materials indexed, maintain FAQs and see what students are asking most.
        </p>
      </div>
      <div class="hero-actions">
        <el-button type="primary" @click="router.push('/ask')">Ask a question</el-button>
        <el-button v-if="!isStudent" @click="router.push(store.isAdmin ? '/documents' : '/materials')">
          {{ store.isAdmin ? 'Document repository' : 'My materials' }}
        </el-button>
      </div>
    </div>

    <template v-if="isStudent">
      <h2 class="section-title">Your recent questions</h2>
      <div class="surface panel">
        <div v-if="recentLoading" class="loading-box">
          <el-skeleton :rows="4" animated />
        </div>
        <el-alert v-else-if="recentError" :title="recentError" type="error" show-icon :closable="false" />
        <el-empty v-else-if="!recentQuestions.length" description="You have not asked anything yet.">
          <el-button type="primary" @click="router.push('/ask')">Ask your first question</el-button>
        </el-empty>
        <div v-else class="recent-list">
          <button
            v-for="item in recentQuestions"
            :key="item.id"
            type="button"
            class="recent-item"
            @click="openPast(item.id)"
          >
            <span class="recent-source" :class="sourceClass(item.answerSource)">
              {{ sourceLabel(item.answerSource) }}
            </span>
            <span class="recent-question">{{ item.question }}</span>
            <span class="recent-time">{{ item.createdAt }}</span>
          </button>
        </div>
      </div>

      <h2 class="section-title">Courses</h2>
      <div v-if="coursesLoading" class="surface panel">
        <el-skeleton :rows="3" animated />
      </div>
      <el-alert
        v-else-if="coursesError"
        :title="coursesError"
        type="error"
        show-icon
        :closable="false"
      />
      <el-empty v-else-if="!courses.length" description="No active courses yet." />
      <div v-else class="course-grid">
        <div v-for="course in courses" :key="course.id" class="surface course-card">
          <div class="course-code">{{ course.code }}</div>
          <div class="course-name">{{ course.name }}</div>
          <div class="course-desc">{{ course.description || 'No description provided.' }}</div>
          <div class="course-foot">
            <span class="course-docs">{{ course.documentCount }} material{{ course.documentCount === 1 ? '' : 's' }}</span>
            <el-button size="small" type="primary" @click="askInCourse(course.id)">Ask in this course</el-button>
          </div>
        </div>
      </div>
    </template>

    <template v-else>
      <div v-if="statsLoading" class="surface panel">
        <el-skeleton :rows="4" animated />
      </div>
      <el-alert v-else-if="statsError" :title="statsError" type="error" show-icon :closable="false" />
      <template v-else-if="stats">
        <div class="stat-grid">
          <div class="surface stat-card">
            <div class="stat-value">{{ stats.pendingDocuments }}</div>
            <div class="stat-label">Materials pending / parsing</div>
          </div>
          <div class="surface stat-card">
            <div class="stat-value danger">{{ stats.failedDocuments }}</div>
            <div class="stat-label">Failed materials</div>
          </div>
          <div class="surface stat-card">
            <div class="stat-value">{{ stats.indexedDocuments }}</div>
            <div class="stat-label">Indexed materials</div>
          </div>
          <div class="surface stat-card">
            <div class="stat-value">{{ stats.chunkCount }}</div>
            <div class="stat-label">Searchable chunks</div>
          </div>
          <div class="surface stat-card">
            <div class="stat-value">{{ stats.totalQuestions }}</div>
            <div class="stat-label">Questions asked</div>
          </div>
          <div class="surface stat-card">
            <div class="stat-value">{{ formatPercent(stats.noResultRate) }}</div>
            <div class="stat-label">No-result rate</div>
          </div>
        </div>

        <h2 class="section-title">Quick links</h2>
        <div class="quick-grid">
          <button type="button" class="surface quick-card" @click="router.push(store.isAdmin ? '/documents' : '/materials')">
            <el-icon><FolderOpened /></el-icon>
            <span>{{ store.isAdmin ? 'Document repository' : 'My materials' }}</span>
          </button>
          <button type="button" class="surface quick-card" @click="router.push('/faqs')">
            <el-icon><Collection /></el-icon>
            <span>Maintain FAQs</span>
          </button>
          <button type="button" class="surface quick-card" @click="router.push('/stats')">
            <el-icon><DataLine /></el-icon>
            <span>Statistics</span>
          </button>
          <button type="button" class="surface quick-card" @click="router.push('/ask')">
            <el-icon><ChatDotRound /></el-icon>
            <span>Ask a question</span>
          </button>
        </div>
      </template>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../store/user'
import { listCourses } from '../api/course'
import { getHistory } from '../api/qa'
import { getStatsOverview } from '../api/stats'
import { formatPercent, sourceClass, sourceLabel } from '../utils/format'

const router = useRouter()
const store = useUserStore()

const isStudent = computed(() => !store.isAdmin && !store.isInstructor)

const courses = ref([])
const coursesLoading = ref(false)
const coursesError = ref('')

const recentQuestions = ref([])
const recentLoading = ref(false)
const recentError = ref('')

const stats = ref(null)
const statsLoading = ref(false)
const statsError = ref('')

async function loadStudent() {
  coursesLoading.value = true
  coursesError.value = ''
  recentLoading.value = true
  recentError.value = ''
  try {
    courses.value = await listCourses()
  } catch (e) {
    coursesError.value = e.message || 'Courses could not be loaded.'
  } finally {
    coursesLoading.value = false
  }
  try {
    const data = await getHistory({ page: 1, size: 5 })
    recentQuestions.value = data.list || []
  } catch (e) {
    recentError.value = e.message || 'Recent questions could not be loaded.'
  } finally {
    recentLoading.value = false
  }
}

async function loadStaff() {
  statsLoading.value = true
  statsError.value = ''
  try {
    stats.value = await getStatsOverview({})
  } catch (e) {
    statsError.value = e.message || 'The overview could not be loaded.'
  } finally {
    statsLoading.value = false
  }
}

function openPast(id) {
  router.push({ name: 'history', query: { open: id } })
}

function askInCourse(id) {
  router.push({ path: '/ask', query: { courseId: id } })
}

onMounted(() => {
  if (isStudent.value) {
    loadStudent()
  } else {
    loadStaff()
  }
})
</script>

<style scoped>
.hero {
  padding: 24px 26px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 18px;
  flex-wrap: wrap;
  margin-bottom: 22px;
  background: linear-gradient(120deg, #ffffff 0%, #f2f7fd 100%);
}

.hero-title {
  margin: 0;
  font-size: 24px;
  font-weight: 700;
  letter-spacing: -0.2px;
}

.hero-text {
  margin: 8px 0 0;
  color: var(--qa-muted);
  font-size: 14px;
  line-height: 1.5;
  max-width: 640px;
}

.hero-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.section-title {
  margin: 22px 0 10px;
  font-size: 16px;
  font-weight: 650;
}

.loading-box {
  padding: 8px 2px;
}

.recent-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.recent-item {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid transparent;
  border-radius: 9px;
  background: #f8fafd;
  cursor: pointer;
  text-align: left;
  font-size: 14px;
  color: var(--qa-ink);
  transition: border-color 0.15s ease, background 0.15s ease;
}

.recent-item:hover {
  background: #eef4fc;
  border-color: #c8d8ee;
}

.recent-source {
  font-size: 11px;
  font-weight: 700;
  border-radius: 999px;
  padding: 2px 8px;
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

.recent-question {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 550;
}

.recent-time {
  font-size: 12px;
  color: var(--qa-muted);
  white-space: nowrap;
}

.course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px;
}

.course-card {
  padding: 18px;
  display: flex;
  flex-direction: column;
  min-height: 168px;
}

.course-code {
  font-size: 12px;
  font-weight: 700;
  color: #3b6fb6;
  letter-spacing: 0.4px;
}

.course-name {
  margin-top: 4px;
  font-size: 16px;
  font-weight: 650;
  line-height: 1.35;
}

.course-desc {
  margin-top: 8px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--qa-muted);
  flex: 1;
}

.course-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 14px;
}

.course-docs {
  font-size: 12px;
  color: var(--qa-muted);
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(172px, 1fr));
  gap: 12px;
}

.stat-card {
  padding: 18px;
}

.stat-value {
  font-size: 28px;
  font-weight: 700;
  color: #2f5a94;
  line-height: 1.1;
}

.stat-value.danger {
  color: #c45656;
}

.stat-label {
  margin-top: 6px;
  font-size: 12px;
  color: var(--qa-muted);
  line-height: 1.4;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 12px;
}

.quick-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 550;
  color: var(--qa-ink);
  text-align: left;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.quick-card:hover {
  border-color: #c8d8ee;
  box-shadow: 0 4px 14px rgba(31, 61, 105, 0.07);
}

.quick-card .el-icon {
  color: #3b6fb6;
  font-size: 20px;
}
</style>
