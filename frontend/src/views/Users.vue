<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">Users</h1>
        <p class="page-subtitle">
          Manage students, instructors and administrators. New accounts and password resets use the
          default password <span class="mono">123456</span>.
        </p>
      </div>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        Add user
      </el-button>
    </div>

    <div class="surface panel">
      <div class="filter-row">
        <el-select v-model="filters.role" placeholder="Any role" clearable>
          <el-option label="Student" value="STUDENT" />
          <el-option label="Instructor" value="INSTRUCTOR" />
          <el-option label="Administrator" value="ADMIN" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="Search username, name or e-mail"
          clearable
          @keyup.enter="applyFilters"
        />
        <el-button type="primary" @click="applyFilters">Search</el-button>
        <el-button @click="resetFilters">Reset</el-button>
      </div>

      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="list-error" />

      <el-table v-loading="loading" :data="rows" row-key="id" style="width: 100%">
        <el-table-column label="Username" width="140" prop="username" />
        <el-table-column label="Real name" min-width="150" prop="realName" />
        <el-table-column label="Role" width="130">
          <template #default="{ row }">
            <el-tag :type="roleTagType(row.role)" size="small">{{ roleLabel(row.role) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="E-mail" min-width="200">
          <template #default="{ row }">{{ row.email || '—' }}</template>
        </el-table-column>
        <el-table-column label="Status" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Created" width="165" prop="createdAt" />
        <el-table-column label="Actions" width="236" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openEdit(row)">Edit</el-button>
            <template v-if="row.id !== store.user?.id">
              <el-button
                size="small"
                link
                :type="row.status === 'ACTIVE' ? 'warning' : 'success'"
                @click="toggleStatus(row)"
              >
                {{ row.status === 'ACTIVE' ? 'Disable' : 'Enable' }}
              </el-button>
              <el-button size="small" link type="primary" @click="resetPassword(row)">
                Reset password
              </el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!rows.length && !loading" description="No users match these filters." />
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
      :title="editingId ? 'Edit user' : 'Add user'"
      width="540px"
      @closed="resetForm"
    >
      <el-form label-position="top">
        <el-form-item v-if="!editingId" label="Username" required>
          <el-input
            v-model="form.username"
            maxlength="50"
            placeholder="3-50 letters, digits, dot, dash or underscore"
          />
        </el-form-item>
        <el-form-item label="Real name" required>
          <el-input v-model="form.realName" maxlength="50" />
        </el-form-item>
        <el-form-item label="Role" required>
          <el-select
            v-model="form.role"
            :disabled="!!editingId && editingId === store.user?.id"
            style="width: 100%"
          >
            <el-option label="Student" value="STUDENT" />
            <el-option label="Instructor" value="INSTRUCTOR" />
            <el-option label="Administrator" value="ADMIN" />
          </el-select>
          <div v-if="editingId === store.user?.id" class="form-hint">
            You cannot change or disable your own administrator account.
          </div>
        </el-form-item>
        <el-form-item label="E-mail">
          <el-input v-model="form.email" maxlength="100" placeholder="Optional" />
        </el-form-item>
        <el-form-item v-if="!editingId" label="Password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="Leave blank for the default 123456"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">Cancel</el-button>
        <el-button type="primary" :loading="saving" @click="save">
          {{ editingId ? 'Save changes' : 'Create user' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createUser,
  pageUsers,
  resetUserPassword,
  updateUser,
  updateUserStatus
} from '../api/user'
import { useUserStore } from '../store/user'
import { statusLabel } from '../utils/format'

const store = useUserStore()

const filters = reactive({ role: '', keyword: '' })
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const error = ref('')

const roleLabels = { STUDENT: 'Student', INSTRUCTOR: 'Instructor', ADMIN: 'Administrator' }

function roleLabel(role) {
  return roleLabels[role] || role
}

function roleTagType(role) {
  if (role === 'ADMIN') {
    return 'warning'
  }
  if (role === 'INSTRUCTOR') {
    return 'primary'
  }
  return 'info'
}

async function fetchList() {
  loading.value = true
  error.value = ''
  try {
    const data = await pageUsers({
      page: page.value,
      size,
      role: filters.role || undefined,
      keyword: filters.keyword.trim() || undefined
    })
    rows.value = data.list || []
    total.value = data.total || 0
  } catch (e) {
    error.value = e.message || 'Users could not be loaded.'
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  page.value = 1
  fetchList()
}

function resetFilters() {
  filters.role = ''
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
const form = reactive({ username: '', realName: '', role: 'STUDENT', email: '', password: '' })

function resetForm() {
  form.username = ''
  form.realName = ''
  form.role = 'STUDENT'
  form.email = ''
  form.password = ''
  editingId.value = null
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.username = row.username
  form.realName = row.realName
  form.role = row.role
  form.email = row.email || ''
  form.password = ''
  dialogVisible.value = true
}

async function save() {
  if (!editingId.value && !form.username.trim()) {
    ElMessage.warning('Please enter a username.')
    return
  }
  if (!form.realName.trim()) {
    ElMessage.warning('Please enter the real name.')
    return
  }
  if (!form.role) {
    ElMessage.warning('Please choose a role.')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateUser(editingId.value, {
        realName: form.realName.trim(),
        role: form.role,
        email: form.email.trim()
      })
      ElMessage.success('User updated.')
    } else {
      await createUser({
        username: form.username.trim(),
        realName: form.realName.trim(),
        role: form.role,
        email: form.email.trim(),
        password: form.password || undefined
      })
      ElMessage.success('User created. The default password is 123456 when none was entered.')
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
    await ElMessageBox.confirm(
      nextStatus === 'DISABLED'
        ? `Disable ${row.realName} (${row.username})? They will no longer be able to sign in.`
        : `Enable ${row.realName} (${row.username})?`,
      nextStatus === 'DISABLED' ? 'Disable user' : 'Enable user',
      { type: 'warning', confirmButtonText: nextStatus === 'DISABLED' ? 'Disable' : 'Enable', cancelButtonText: 'Cancel' }
    )
  } catch (e) {
    return
  }
  try {
    await updateUserStatus(row.id, nextStatus)
    ElMessage.success(nextStatus === 'DISABLED' ? 'User disabled.' : 'User enabled.')
    fetchList()
  } catch (e) {
    // The interceptor reports the error.
  }
}

async function resetPassword(row) {
  try {
    await ElMessageBox.confirm(
      `Reset the password of ${row.realName} (${row.username}) to 123456?`,
      'Reset password',
      { type: 'warning', confirmButtonText: 'Reset', cancelButtonText: 'Cancel' }
    )
  } catch (e) {
    return
  }
  try {
    await resetUserPassword(row.id)
    ElMessage.success('Password has been reset to 123456.')
  } catch (e) {
    // The interceptor reports the error.
  }
}

onMounted(() => {
  fetchList()
})
</script>

<style scoped>
.list-error {
  margin-bottom: 12px;
}

.form-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--qa-muted);
  line-height: 1.4;
}
</style>
