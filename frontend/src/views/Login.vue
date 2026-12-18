<template>
  <div class="login-page">
    <div class="login-shell">
      <section class="login-hero">
        <div class="hero-badge">Course knowledge retrieval</div>
        <h1>Find the exact passage.<br />Cite the right page.</h1>
        <p>
          Instructors upload course materials, students ask natural-language questions, and every
          answer points back to the source document, page and passage it came from.
        </p>
        <ul>
          <li>PDF, DOCX, TXT and Markdown ingestion</li>
          <li>FAQ-first answers maintained by instructors</li>
          <li>Full-text retrieval with highlighted citations</li>
          <li>Query history and course-level statistics</li>
        </ul>
      </section>

      <section class="login-card">
        <h2>Welcome back</h2>
        <p class="muted login-sub">Sign in with your campus account.</p>

        <el-alert
          v-if="error"
          :title="error"
          type="error"
          :closable="false"
          show-icon
          class="login-error"
        />

        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="Username">
            <el-input
              v-model="form.username"
              size="large"
              placeholder="e.g. student1"
              autocomplete="username"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-form-item label="Password">
            <el-input
              v-model="form.password"
              size="large"
              type="password"
              show-password
              placeholder="Your password"
              autocomplete="current-password"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button
            type="primary"
            size="large"
            class="login-button"
            :loading="loading"
            native-type="submit"
          >
            Sign in
          </el-button>
        </el-form>

        <div class="demo-box">
          <div class="demo-title">Demo accounts — click to fill</div>
          <button
            v-for="account in demoAccounts"
            :key="account.username"
            type="button"
            class="demo-account"
            @click="fill(account)"
          >
            <span class="demo-role">{{ account.role }}</span>
            <span class="mono">{{ account.username }} / {{ account.password }}</span>
          </button>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../store/user'

const router = useRouter()
const route = useRoute()
const store = useUserStore()

const form = reactive({ username: '', password: '' })
const loading = ref(false)
const error = ref('')

const demoAccounts = [
  { role: 'Admin', username: 'admin', password: 'admin123' },
  { role: 'Instructor', username: 'instructor1', password: 'instructor123' },
  { role: 'Instructor', username: 'instructor2', password: 'instructor123' },
  { role: 'Student', username: 'student1', password: 'student123' },
  { role: 'Student', username: 'student2', password: 'student123' }
]

function fill(account) {
  form.username = account.username
  form.password = account.password
  error.value = ''
}

async function submit() {
  if (loading.value) {
    return
  }
  if (!form.username.trim() || !form.password) {
    error.value = 'Please enter your username and password.'
    return
  }
  loading.value = true
  error.value = ''
  try {
    await store.login({ username: form.username.trim(), password: form.password })
    ElMessage.success('Signed in successfully.')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/home'
    router.push(redirect)
  } catch (e) {
    error.value = e.message || 'Sign in failed. Please check your username and password.'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 20px;
  background:
    radial-gradient(1000px 500px at 10% 0%, #e7f0fb 0%, transparent 60%),
    radial-gradient(900px 500px at 100% 100%, #eef3fa 0%, transparent 55%),
    #f4f7fb;
}

.login-shell {
  width: 100%;
  max-width: 1040px;
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  background: #fff;
  border-radius: 20px;
  overflow: hidden;
  border: 1px solid var(--qa-border);
  box-shadow: 0 24px 60px rgba(24, 54, 92, 0.13);
}

.login-hero {
  padding: 48px 44px;
  color: #fff;
  background: linear-gradient(150deg, #2f5a94 0%, #3b6fb6 55%, #5d8bca 100%);
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.hero-badge {
  align-self: flex-start;
  font-size: 12px;
  letter-spacing: 0.4px;
  text-transform: uppercase;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.25);
  padding: 5px 12px;
  border-radius: 999px;
  margin-bottom: 20px;
}

.login-hero h1 {
  font-size: 34px;
  line-height: 1.22;
  margin: 0 0 16px;
  font-weight: 700;
}

.login-hero p {
  margin: 0 0 22px;
  font-size: 15px;
  line-height: 1.65;
  color: rgba(255, 255, 255, 0.88);
}

.login-hero ul {
  margin: 0;
  padding-left: 18px;
  line-height: 2;
  font-size: 14px;
  color: rgba(255, 255, 255, 0.92);
}

.login-card {
  padding: 44px 40px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.login-card h2 {
  margin: 0 0 6px;
  font-size: 24px;
}

.login-sub {
  margin: 0 0 22px;
  font-size: 14px;
}

.login-error {
  margin-bottom: 16px;
}

.login-button {
  width: 100%;
  margin-top: 4px;
}

.demo-box {
  margin-top: 26px;
  border-top: 1px dashed var(--qa-border);
  padding-top: 16px;
}

.demo-title {
  font-size: 12px;
  color: var(--qa-muted);
  margin-bottom: 8px;
}

.demo-account {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  background: #f7f9fc;
  border: 1px solid var(--qa-border);
  border-radius: 8px;
  padding: 7px 10px;
  margin-bottom: 6px;
  cursor: pointer;
  font-size: 12px;
  color: var(--qa-ink);
  text-align: left;
  transition: background 0.15s ease, border-color 0.15s ease;
}

.demo-account:hover {
  background: #eef4fc;
  border-color: #c8d8ee;
}

.demo-role {
  min-width: 74px;
  color: #3b6fb6;
  font-weight: 600;
}

@media (max-width: 860px) {
  .login-shell {
    grid-template-columns: 1fr;
  }

  .login-hero {
    padding: 32px 28px;
  }

  .login-card {
    padding: 32px 28px;
  }
}
</style>
