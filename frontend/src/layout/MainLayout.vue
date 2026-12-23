<template>
  <el-container class="layout">
    <el-aside width="224px" class="aside">
      <div class="brand" @click="router.push('/home')">
        <div class="brand-mark">Q</div>
        <div>
          <div class="brand-name">Campus Q&amp;A</div>
          <div class="brand-sub">Course material assistant</div>
        </div>
      </div>

      <el-menu :default-active="route.path" router class="menu">
        <el-menu-item v-for="item in menuItems" :key="item.path" :index="item.path">
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
        </el-menu-item>
      </el-menu>

      <div class="aside-footer">
        <div class="aside-note">Every answer cites the document, page and passage it came from.</div>
      </div>
    </el-aside>

    <el-container class="content">
      <el-header class="header">
        <div class="header-title">{{ route.meta.title || 'Campus Q&A' }}</div>
        <div class="header-user">
          <span class="role-chip">{{ roleLabel }}</span>
          <el-dropdown trigger="click" @command="handleCommand">
            <span class="user-trigger">
              <el-icon><UserFilled /></el-icon>
              <span>{{ store.displayName }}</span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>{{ store.user?.username }} · {{ roleLabel }}</el-dropdown-item>
                <el-dropdown-item command="password" divided>
                  <el-icon><Key /></el-icon>Change password
                </el-dropdown-item>
                <el-dropdown-item command="logout">
                  <el-icon><SwitchButton /></el-icon>Sign out
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>

    <el-dialog v-model="passwordDialog" title="Change password" width="420px" @closed="resetPasswordForm">
      <el-form label-position="top">
        <el-form-item label="Current password">
          <el-input v-model="passwordForm.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="New password">
          <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="6-32 characters" />
        </el-form-item>
        <el-form-item label="Confirm new password">
          <el-input v-model="passwordForm.confirm" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordDialog = false">Cancel</el-button>
        <el-button type="primary" :loading="passwordSaving" @click="savePassword">Update password</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../store/user'
import { changePassword } from '../api/auth'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const menuItems = computed(() => {
  const items = [
    { path: '/home', label: 'Home', icon: 'HomeFilled' },
    { path: '/ask', label: 'Ask a question', icon: 'ChatDotRound' },
    { path: '/history', label: 'My history', icon: 'Clock' }
  ]
  if (store.isInstructor) {
    items.push(
      { path: '/materials', label: 'My materials', icon: 'FolderOpened' },
      { path: '/faqs', label: 'FAQs', icon: 'Collection' },
      { path: '/low-satisfaction', label: 'Low-satisfaction', icon: 'Warning' },
      { path: '/stats', label: 'Statistics', icon: 'DataLine' }
    )
  }
  if (store.isAdmin) {
    items.push(
      { path: '/courses', label: 'Courses', icon: 'Reading' },
      { path: '/users', label: 'Users', icon: 'User' },
      { path: '/documents', label: 'Documents', icon: 'DocumentCopy' },
      { path: '/faqs', label: 'FAQs', icon: 'Collection' },
      { path: '/low-satisfaction', label: 'Low-satisfaction', icon: 'Warning' },
      { path: '/stats', label: 'Statistics', icon: 'DataLine' }
    )
  }
  return items
})

const roleLabel = computed(() => {
  const labels = { STUDENT: 'Student', INSTRUCTOR: 'Instructor', ADMIN: 'Administrator' }
  return labels[store.role] || 'Guest'
})

const passwordDialog = ref(false)
const passwordSaving = ref(false)
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirm: '' })

function resetPasswordForm() {
  passwordForm.oldPassword = ''
  passwordForm.newPassword = ''
  passwordForm.confirm = ''
}

function handleCommand(command) {
  if (command === 'password') {
    passwordDialog.value = true
  } else if (command === 'logout') {
    store.logout()
    router.push('/login')
    ElMessage.success('You have signed out.')
  }
}

async function savePassword() {
  if (!passwordForm.oldPassword || !passwordForm.newPassword) {
    ElMessage.warning('Please fill in the old and the new password.')
    return
  }
  if (passwordForm.newPassword.length < 6 || passwordForm.newPassword.length > 32) {
    ElMessage.warning('The new password must be between 6 and 32 characters.')
    return
  }
  if (passwordForm.newPassword !== passwordForm.confirm) {
    ElMessage.warning('The new passwords do not match.')
    return
  }
  passwordSaving.value = true
  try {
    await changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    passwordDialog.value = false
    ElMessage.success('Password updated. Please sign in again.')
    store.logout()
    router.push('/login')
  } catch (e) {
    // The global interceptor already displayed the reason.
  } finally {
    passwordSaving.value = false
  }
}

onMounted(async () => {
  if (store.token) {
    try {
      await store.fetchMe()
    } catch (e) {
      // 401 handling in the interceptor redirects to the login page.
    }
  }
})
</script>

<style scoped>
.layout {
  height: 100vh;
  background: var(--qa-bg);
}

.aside {
  display: flex;
  flex-direction: column;
  background: #fff;
  border-right: 1px solid var(--qa-border);
  padding: 18px 12px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 8px 18px;
  cursor: pointer;
}

.brand-mark {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  background: linear-gradient(135deg, #3b6fb6, #6d94cc);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 20px;
}

.brand-name {
  font-weight: 700;
  font-size: 16px;
  line-height: 1.2;
}

.brand-sub {
  font-size: 11px;
  color: var(--qa-muted);
  margin-top: 2px;
}

.menu {
  border-right: none;
  flex: 1;
}

.menu :deep(.el-menu-item) {
  height: 42px;
  line-height: 42px;
  border-radius: 8px;
  margin-bottom: 4px;
}

.menu :deep(.el-menu-item.is-active) {
  background: var(--el-color-primary-light-9);
  font-weight: 600;
}

.aside-footer {
  padding: 12px 8px 4px;
  border-top: 1px solid var(--qa-border);
}

.aside-note {
  font-size: 11px;
  line-height: 1.5;
  color: var(--qa-muted);
}

.content {
  min-width: 0;
}

.header {
  height: 60px;
  background: #fff;
  border-bottom: 1px solid var(--qa-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}

.header-title {
  font-size: 16px;
  font-weight: 600;
}

.header-user {
  display: flex;
  align-items: center;
  gap: 12px;
}

.role-chip {
  font-size: 12px;
  color: #3b6fb6;
  background: #edf3fb;
  border-radius: 999px;
  padding: 3px 10px;
}

.user-trigger {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  color: var(--qa-ink);
  outline: none;
  font-size: 14px;
}

.main {
  padding: 22px 24px 40px;
  overflow: auto;
}
</style>
