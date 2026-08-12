<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { apiFetch } from '@/services/auth'

interface Employee { id:number; username:string; displayName:string; positionName:string; createdAt:string; lastLoginAt:string|null }
const employees = ref<Employee[]>([])
const departmentName = ref('')
const loading = ref(true)
const saving = ref(false)
const target = ref<Employee | null>(null)
const resetForm = reactive({ newPassword:'', confirmPassword:'' })
const message = ref('')
const error = ref('')

async function loadEmployees() {
  loading.value = true
  try {
    const result = await apiFetch<{ departmentName:string; employees:Employee[] }>('/api/manager/department-employees')
    departmentName.value = result.departmentName
    employees.value = result.employees
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '部门员工加载失败' }
  finally { loading.value = false }
}

function openReset(employee:Employee) { target.value = employee; resetForm.newPassword=''; resetForm.confirmPassword='' }
async function resetPassword() {
  if (!target.value) return
  saving.value = true; error.value=''; message.value=''
  try {
    await apiFetch(`/api/manager/department-employees/${target.value.id}/password`, { method:'PUT', body:JSON.stringify(resetForm) })
    message.value = `${target.value.displayName} 的密码已重置`; target.value=null
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '密码重置失败' }
  finally { saving.value=false }
}
function formatDate(value:string|null) { return value ? value.slice(0,10) : '—' }
onMounted(loadEmployees)
</script>

<template>
  <div class="page-wrap"><header class="page-heading"><span class="eyebrow">MY DEPARTMENT</span><h1 class="page-title">所属部门员工</h1><p class="page-subtitle">查看 {{ departmentName || '当前部门' }} 的在职业务员；经理仅可协助重置密码。</p></header><p v-if="message" class="notice success">{{ message }}</p><p v-if="error" class="notice error">{{ error }}</p><section class="team-card panel"><div class="card-head"><div><h2>{{ departmentName || '部门员工' }}</h2><p>人员岗位与部门资料由总经理统一维护。</p></div><span>{{ employees.length }} 人</span></div><div class="team-table team-head"><span>员工 / 账号</span><span>岗位</span><span>加入时间</span><span>最后登录</span><span>操作</span></div><div v-if="loading" class="empty">正在加载…</div><div v-else-if="!employees.length" class="empty">当前部门暂无在职业务员</div><div v-for="employee in employees" v-else :key="employee.id" class="team-table team-row"><div class="person"><i>{{ employee.displayName.slice(0,1) }}</i><span><b>{{ employee.displayName }}</b><small>{{ employee.username }}</small></span></div><strong>{{ employee.positionName }}</strong><span>{{ formatDate(employee.createdAt) }}</span><span>{{ formatDate(employee.lastLoginAt) }}</span><button @click="openReset(employee)">重置密码</button></div></section><div v-if="target" class="modal-mask" @mousedown.self="target=null"><section class="reset-modal panel"><header><div><span class="eyebrow">RESET PASSWORD</span><h2>重置 {{ target.displayName }} 的密码</h2></div><button @click="target=null">×</button></header><form @submit.prevent="resetPassword"><p>仅修改登录密码，不会影响员工日报和业务记录。</p><label><span>新密码</span><input v-model="resetForm.newPassword" type="password" required minlength="6" /></label><label><span>确认新密码</span><input v-model="resetForm.confirmPassword" type="password" required minlength="6" /></label><button class="primary-button" :disabled="saving">{{ saving ? '正在保存…' : '确认重置' }}</button></form></section></div></div>
</template>

<style scoped>
.team-card { padding:24px; border-top:3px solid #3c8dbc; }.card-head { display:flex; align-items:center; justify-content:space-between; padding-bottom:18px; border-bottom:1px solid var(--line); }.card-head h2 { margin:0; color:#293d58; font-size:21px; }.card-head p { margin:5px 0 0; color:#8996a7; font-size:12px; }.card-head > span { padding:7px 11px; border-radius:14px; color:#2870a4; background:#edf6fc; font-size:11px; }.team-table { display:grid; grid-template-columns:1.4fr .8fr .9fr .9fr .7fr; align-items:center; gap:12px; padding:12px 14px; }.team-head { margin-top:17px; border-radius:7px; color:#7c899c; background:#f4f6f9; font-size:11px; }.team-row { min-height:74px; border-bottom:1px solid #edf0f4; color:#66768b; font-size:12px; }.person { display:flex; align-items:center; gap:11px; }.person i { display:grid; width:37px; height:37px; place-items:center; border-radius:8px; color:#fff; background:#3c8dbc; font-style:normal; font-weight:700; }.person b,.person small { display:block; }.person b { color:#2e435f; font-size:14px; }.person small { margin-top:3px; color:#96a2b2; font-size:10px; }.team-row > strong { color:#365775; }.team-row > button { width:max-content; padding:8px 11px; border-radius:7px; color:#3569aa; background:#edf4ff; cursor:pointer; font-size:10px; font-weight:700; }.empty { padding:55px; color:#94a0b0; text-align:center; }.notice { margin:14px 0; padding:11px 14px; border-radius:6px; font-size:11px; }.notice.success { color:#147755; background:#e8f7f1; }.notice.error { color:#b74747; background:#fff0f0; }.modal-mask { position:fixed; z-index:70; inset:0; display:grid; place-items:center; background:rgba(16,32,52,.48); }.reset-modal { width:min(520px,calc(100% - 32px)); padding:28px; border-top:4px solid #3c8dbc; }.reset-modal header { display:flex; justify-content:space-between; padding-bottom:16px; border-bottom:1px solid var(--line); }.reset-modal h2 { margin:6px 0 0; color:#2e415c; }.reset-modal header button { width:33px; height:33px; border-radius:7px; color:#718197; background:#f0f3f7; cursor:pointer; font-size:18px; }.reset-modal form { display:grid; gap:15px; margin-top:20px; }.reset-modal form p { margin:0; padding:12px; border-left:3px solid #3c8dbc; color:#728096; background:#f4f8fc; font-size:11px; }.reset-modal label span { display:block; margin-bottom:6px; color:#62748b; font-size:11px; }.reset-modal input { width:100%; height:45px; padding:0 12px; border:1px solid #d9e2ec; border-radius:8px; }.reset-modal .primary-button { width:max-content; }
@media (max-width:760px) { .team-card { overflow-x:auto; }.team-table { min-width:760px; } }
</style>
