<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">Courses</h1>
        <p class="page-subtitle">
          A course is the category that owns documents and FAQs. Only active courses are offered to
          students in the course selector.
        </p>
      </div>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        Add course
      </el-button>
    </div>

    <div class="surface panel">
      <div class="filter-row">
        <el-select v-model="filters.status" placeholder="Any status" clearable>
          <el-option label="Active" value="ACTIVE" />
          <el-option label="Inactive" value="INACTIVE" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="Search code or name"
          clearable
          @keyup.enter="fetchList"
        />
        <el-button type="primary" @click="fetchList">Search</el-button>
        <el-button @click="resetFilters">Reset</el-button>
      </div>

      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="list-error" />

      <el-table v-loading="loading" :data="rows" row-key="id" style="width: 100%">
        <el-table-column label="Code" width="90" prop="code" />
        <el-table-column label="Name" min-width="220">
          <template #default="{ row }">
            <div class="course-name">{{ row.name }}</div>
            <div class="course-created">Created {{ row.createdAt }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Description" min-width="240">
          <template #default="{ row }">
            <span class="muted">{{ row.description || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="Owner" min-width="130" prop="ownerName" />
        <el-table-column label="Status" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Documents" width="100" align="center" prop="documentCount" />
        <el-table-column label="Actions" width="140" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openEdit(row)">Edit</el-button>
            <el-button size="small" link type="danger" @click="remove(row)">Delete</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!rows.length && !loading" description="No courses yet." />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? 'Edit course' : 'Add course'"
      width="580px"
      @closed="resetForm"
    >
      <el-form label-position="top">
        <el-form-item label="Course code" required>
          <el-input v-model="form.code" maxlength="30" placeholder="e.g. CS204" />
        </el-form-item>
        <el-form-item label="Course name" required>
          <el-input v-model="form.name" maxlength="120" placeholder="e.g. CS204 Operating Systems" />
        </el-form-item>
        <el-form-item label="Description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="Shown on the course card"
          />
        </el-form-item>
        <el-form-item label="Owner" required>
          <el-select v-model="form.ownerId" placeholder="Select an instructor" style="width: 100%">
            <el-option
              v-for="user in instructors"
              :key="user.id"
              :label="`${user.realName} (${user.username})`"
              :value="user.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="Status">
          <el-radio-group v-model="form.status">
            <el-radio-button value="ACTIVE">Active</el-radio-button>
            <el-radio-button value="INACTIVE">Inactive</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">Cancel</el-button>
        <el-button type="primary" :loading="saving" @click="save">
          {{ editingId ? 'Save changes' : 'Create course' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminCourses, createCourse, deleteCourse, updateCourse } from '../api/course'
import { instructorOptions } from '../api/user'
import { statusLabel } from '../utils/format'

const instructors = ref([])
const filters = reactive({ status: '', keyword: '' })
const rows = ref([])
const loading = ref(false)
const error = ref('')

async function fetchList() {
  loading.value = true
  error.value = ''
  try {
    rows.value = await adminCourses({
      status: filters.status || undefined,
      keyword: filters.keyword.trim() || undefined
    })
  } catch (e) {
    error.value = e.message || 'Courses could not be loaded.'
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.status = ''
  filters.keyword = ''
  fetchList()
}

const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref(null)
const form = reactive({ code: '', name: '', description: '', ownerId: null, status: 'ACTIVE' })

function resetForm() {
  form.code = ''
  form.name = ''
  form.description = ''
  form.ownerId = null
  form.status = 'ACTIVE'
  editingId.value = null
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.code = row.code
  form.name = row.name
  form.description = row.description || ''
  form.ownerId = row.ownerId
  form.status = row.status
  dialogVisible.value = true
}

async function save() {
  if (!form.code.trim()) {
    ElMessage.warning('Please enter the course code.')
    return
  }
  if (!form.name.trim()) {
    ElMessage.warning('Please enter the course name.')
    return
  }
  if (!form.ownerId) {
    ElMessage.warning('Please choose the course owner.')
    return
  }
  const payload = {
    code: form.code.trim(),
    name: form.name.trim(),
    description: form.description.trim(),
    ownerId: form.ownerId,
    status: form.status
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateCourse(editingId.value, payload)
      ElMessage.success('Course updated.')
    } else {
      await createCourse(payload)
      ElMessage.success('Course created.')
    }
    dialogVisible.value = false
    fetchList()
  } catch (e) {
    // The interceptor reports the error.
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `Delete the course "${row.name}"? Courses that still contain documents cannot be deleted.`,
      'Delete course',
      { type: 'warning', confirmButtonText: 'Delete', cancelButtonText: 'Cancel' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteCourse(row.id)
    ElMessage.success('Course deleted.')
    fetchList()
  } catch (e) {
    // The interceptor reports the error (for example, documents still exist).
  }
}

onMounted(async () => {
  try {
    instructors.value = await instructorOptions()
  } catch (e) {
    instructors.value = []
  }
  fetchList()
})
</script>

<style scoped>
.list-error {
  margin-bottom: 12px;
}

.course-name {
  font-weight: 600;
  color: #253a52;
  line-height: 1.4;
  word-break: break-word;
}

.course-created {
  margin-top: 2px;
  font-size: 12px;
  color: var(--qa-muted);
}
</style>
