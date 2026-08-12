<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { apiFetch } from '@/services/auth'

interface Department { id: number; name: string; employeeCount: number; createdAt: string }
const departments = ref<Department[]>([])
const departmentName = ref('')
const loading = ref(true)
const saving = ref(false)
const message = ref('')
const error = ref('')

async function loadDepartments() {
  loading.value = true
  try {
    const result = await apiFetch<{ departments: Department[] }>('/api/general-manager/departments')
    departments.value = result.departments
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '部门加载失败'
  } finally {
    loading.value = false
  }
}

async function addDepartment() {
  saving.value = true
  error.value = ''
  message.value = ''
  try {
    await apiFetch('/api/general-manager/departments', { method: 'POST', body: JSON.stringify({ name: departmentName.value }) })
    message.value = `部门“${departmentName.value.trim()}”已新增`
    departmentName.value = ''
    await loadDepartments()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '部门新增失败'
  } finally {
    saving.value = false
  }
}

async function removeDepartment(department: Department) {
  if (!window.confirm(`确定删除部门“${department.name}”吗？`)) return
  error.value = ''
  message.value = ''
  try {
    await apiFetch(`/api/general-manager/departments/${department.id}`, { method: 'DELETE' })
    message.value = `部门“${department.name}”已删除`
    await loadDepartments()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '部门删除失败'
  }
}

onMounted(loadDepartments)
</script>

<template>
  <div class="page-wrap">
    <header class="page-heading"><span class="eyebrow">ORGANIZATION</span><h1 class="page-title">部门管理</h1><p class="page-subtitle">维护公司部门。仍有在职员工的部门禁止删除，避免人员关系丢失。</p></header>
    <p v-if="message" class="notice success">{{ message }}</p><p v-if="error" class="notice error">{{ error }}</p>
    <div class="department-layout">
      <section class="panel create-card"><span class="section-no">01</span><h2>新增部门</h2><p>新增后可在员工管理中分配或调整员工所属部门。</p><form @submit.prevent="addDepartment"><label><span>部门名称</span><input v-model="departmentName" required maxlength="64" placeholder="例如：二部" /></label><button class="primary-button" :disabled="saving">{{ saving ? '正在保存…' : '确认新增' }}</button></form></section>
      <section class="panel list-card"><div class="card-title"><div><span class="section-no">02</span><h2>现有部门</h2></div><em>{{ departments.length }} 个部门</em></div><div class="department-head"><span>部门名称</span><span>在职人数</span><span>创建时间</span><span>操作</span></div><div v-if="loading" class="empty">正在加载…</div><div v-else-if="!departments.length" class="empty">暂无部门</div><div v-for="department in departments" v-else :key="department.id" class="department-row"><strong>{{ department.name }}</strong><span><b>{{ department.employeeCount }}</b> 人</span><span>{{ department.createdAt?.slice(0,10) }}</span><button :disabled="department.employeeCount > 0" :title="department.employeeCount > 0 ? '请先调整该部门员工' : '删除部门'" @click="removeDepartment(department)">{{ department.employeeCount > 0 ? '仍有员工' : '删除' }}</button></div></section>
    </div>
  </div>
</template>

<style scoped>
.department-layout { display:grid; grid-template-columns:340px 1fr; gap:20px; }.create-card,.list-card { padding:25px; border-top:3px solid #3c8dbc; }.section-no { color:#3c8dbc; font-size:10px; font-weight:800; letter-spacing:.12em; }.create-card h2,.card-title h2 { margin:7px 0 0; color:#2c3f59; font-size:20px; }.create-card p { margin:8px 0 22px; color:#8491a3; font-size:12px; line-height:1.7; }.create-card form { display:grid; gap:15px; }.create-card label span { display:block; margin-bottom:7px; color:#65768d; font-size:11px; }.create-card input { width:100%; height:46px; padding:0 13px; border:1px solid #dbe3ec; border-radius:8px; background:#fbfdff; }.create-card .primary-button { width:max-content; }.card-title { display:flex; align-items:center; justify-content:space-between; padding-bottom:17px; border-bottom:1px solid var(--line); }.card-title em { padding:6px 10px; border-radius:14px; color:#276b9a; background:#edf6fc; font-size:10px; font-style:normal; }.department-head,.department-row { display:grid; grid-template-columns:1.3fr .7fr 1fr .7fr; align-items:center; gap:12px; padding:12px 14px; }.department-head { margin-top:16px; border-radius:7px; color:#7f8da0; background:#f3f6f9; font-size:10px; }.department-row { min-height:65px; border-bottom:1px solid #edf0f4; color:#64758b; font-size:12px; }.department-row strong { color:#2d425f; font-size:14px; }.department-row b { color:#2870a8; font-size:16px; }.department-row button { width:max-content; padding:7px 11px; border-radius:6px; color:#b95656; background:#fff0f0; cursor:pointer; font-size:10px; }.department-row button:disabled { color:#8997a8; background:#f0f2f5; cursor:not-allowed; }.empty { padding:55px; color:#929eae; text-align:center; }.notice { margin:14px 0; padding:11px 14px; border-radius:6px; font-size:11px; }.notice.success { color:#147755; background:#e8f7f1; }.notice.error { color:#b74747; background:#fff0f0; }
@media (max-width:900px) { .department-layout { grid-template-columns:1fr; }.list-card { overflow-x:auto; }.department-head,.department-row { min-width:620px; } }
</style>
