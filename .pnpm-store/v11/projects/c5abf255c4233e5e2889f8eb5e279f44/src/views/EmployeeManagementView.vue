<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { apiFetch } from '@/services/auth'

type Role = 'SALESPERSON' | 'MANAGER' | 'GENERAL_MANAGER'
interface Department { id: number; name: string; employeeCount: number; createdAt: string }
interface Employee {
  id: number
  username: string
  displayName: string
  role: Role
  roleName: string
  positionName: string
  departmentId: number | null
  departmentName: string | null
  active: boolean
  departedAt: string | null
  createdAt: string
  lastLoginAt: string | null
}

const activeEmployees = ref<Employee[]>([])
const departedEmployees = ref<Employee[]>([])
const departments = ref<Department[]>([])
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const message = ref('')
const modal = ref<'add' | 'edit' | 'reset' | null>(null)
const target = ref<Employee | null>(null)
const employeeForm = reactive({ displayName: '', role: 'SALESPERSON' as Role, positionName: '销售', departmentId: null as number | null, password: '' })
const resetForm = reactive({ newPassword: '', confirmPassword: '' })
const activeDepartmentCount = computed(() => new Set(activeEmployees.value.map((employee) => employee.departmentId).filter(Boolean)).size)

async function loadPage() {
  loading.value = true
  error.value = ''
  try {
    const [employeeResult, departmentResult] = await Promise.all([
      apiFetch<{ activeEmployees: Employee[]; departedEmployees: Employee[] }>('/api/general-manager/employees'),
      apiFetch<{ departments: Department[] }>('/api/general-manager/departments'),
    ])
    activeEmployees.value = employeeResult.activeEmployees
    departedEmployees.value = employeeResult.departedEmployees
    departments.value = departmentResult.departments
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '员工数据加载失败'
  } finally {
    loading.value = false
  }
}

function openAdd() {
  target.value = null
  Object.assign(employeeForm, { displayName: '', role: 'SALESPERSON', positionName: '销售', departmentId: departments.value[0]?.id ?? null, password: '' })
  modal.value = 'add'
}

function openEdit(employee: Employee) {
  target.value = employee
  Object.assign(employeeForm, {
    displayName: employee.displayName,
    role: employee.role,
    positionName: employee.positionName,
    departmentId: employee.departmentId,
    password: '',
  })
  modal.value = 'edit'
}

function openReset(employee: Employee) {
  target.value = employee
  resetForm.newPassword = ''
  resetForm.confirmPassword = ''
  modal.value = 'reset'
}

function closeModal() {
  modal.value = null
  target.value = null
}

function roleChanged() {
  employeeForm.positionName = employeeForm.role === 'MANAGER' ? '经理' : employeeForm.role === 'GENERAL_MANAGER' ? '总经理' : '销售'
  if (employeeForm.role === 'GENERAL_MANAGER') employeeForm.departmentId = null
}

async function saveEmployee() {
  saving.value = true
  error.value = ''
  message.value = ''
  try {
    if (modal.value === 'add') {
      await apiFetch('/api/general-manager/employees', { method: 'POST', body: JSON.stringify(employeeForm) })
      message.value = `${employeeForm.displayName} 已添加，登录账号为本人姓名`
    } else if (target.value) {
      await apiFetch(`/api/general-manager/employees/${target.value.id}`, { method: 'PUT', body: JSON.stringify(employeeForm) })
      message.value = `${employeeForm.displayName} 的信息已更新`
    }
    closeModal()
    await loadPage()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '员工信息保存失败'
  } finally {
    saving.value = false
  }
}

async function resetPassword() {
  if (!target.value) return
  saving.value = true
  error.value = ''
  try {
    await apiFetch(`/api/general-manager/employees/${target.value.id}/password`, { method: 'PUT', body: JSON.stringify(resetForm) })
    message.value = `${target.value.displayName} 的密码已重置`
    closeModal()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '密码重置失败'
  } finally {
    saving.value = false
  }
}

async function toggleStatus(employee: Employee) {
  const active = !employee.active
  const prompt = active ? `确定恢复 ${employee.displayName} 的在职状态吗？` : `确定将 ${employee.displayName} 标记为离职吗？`
  if (!window.confirm(prompt)) return
  error.value = ''
  message.value = ''
  try {
    await apiFetch(`/api/general-manager/employees/${employee.id}/status`, { method: 'PATCH', body: JSON.stringify({ active }) })
    message.value = active ? '员工已恢复在职' : '员工已标记为离职并记录离职时间'
    await loadPage()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '员工状态更新失败'
  }
}

function formatDate(value: string | null) { return value ? value.slice(0, 10) : '—' }
onMounted(loadPage)
</script>

<template>
  <div class="page-wrap">
    <header class="page-heading employee-heading">
      <div><span class="eyebrow">TEAM DIRECTORY</span><h1 class="page-title">员工管理</h1><p class="page-subtitle">账号统一使用员工真实姓名，可维护岗位、角色和所属部门。</p></div>
      <button class="primary-button" @click="openAdd">＋ 添加员工</button>
    </header>

    <p v-if="message" class="notice success">{{ message }}</p>
    <p v-if="error" class="notice error">{{ error }}</p>

    <section class="employee-card active-card panel">
      <div class="active-overview">
        <div class="active-heading-main">
          <span class="active-heading-icon">在</span>
          <div><span class="eyebrow">ACTIVE TEAM</span><h2>在职员工</h2><p>集中维护员工资料、岗位部门与账号安全。</p></div>
        </div>
        <div class="active-summary">
          <div><span>在职人数</span><strong>{{ activeEmployees.length }}</strong><small>人</small></div>
          <div><span>覆盖部门</span><strong>{{ activeDepartmentCount }}</strong><small>个</small></div>
        </div>
      </div>

      <div class="team-table-shell">
        <div class="employee-table table-head"><span>员工信息</span><span>当前岗位</span><span>账号角色</span><span>所属部门</span><span>最近登录</span><span>管理操作</span></div>
        <div v-if="loading" class="empty-state">正在加载员工列表…</div>
        <div v-else-if="!activeEmployees.length" class="empty-state">暂无在职员工</div>
        <div v-for="employee in activeEmployees" v-else :key="employee.id" class="employee-table employee-row">
          <div class="employee-person"><i>{{ employee.displayName.slice(0, 1) }}</i><span><b>{{ employee.displayName }}</b><small>@ {{ employee.username }}</small></span></div>
          <span class="position-cell">{{ employee.positionName }}</span>
          <span :class="['role-badge', employee.role.toLowerCase()]">{{ employee.roleName }}</span>
          <span class="department-cell"><i>部</i>{{ employee.departmentName || '公司直属' }}</span>
          <span class="login-cell"><i :class="{ online: employee.lastLoginAt }"></i><span><b>{{ formatDate(employee.lastLoginAt) }}</b><small>{{ employee.lastLoginAt ? '已有登录记录' : '尚未登录' }}</small></span></span>
          <div class="employee-actions"><button @click="openEdit(employee)">编辑资料</button><button v-if="employee.role !== 'GENERAL_MANAGER'" @click="openReset(employee)">重置密码</button><button v-if="employee.role !== 'GENERAL_MANAGER'" class="danger" @click="toggleStatus(employee)">办理离职</button></div>
        </div>
      </div>
    </section>

    <section class="employee-card departed-card panel">
      <div class="departed-heading">
        <div class="departed-heading-main"><span class="departed-heading-icon">离</span><div><span class="eyebrow">FORMER EMPLOYEES</span><h2>已离职员工</h2><p>账号已停用，历史日报和业务数据仍会完整保留。</p></div></div>
        <div class="departed-total"><strong>{{ departedEmployees.length }}</strong><span>离职档案</span></div>
      </div>
      <div v-if="!loading && !departedEmployees.length" class="empty-state departed-empty"><span>档</span><strong>暂无离职员工</strong><p>员工被标记离职后，会在这里保留档案。</p></div>
      <div v-else class="departed-grid">
        <article v-for="employee in departedEmployees" :key="employee.id" class="departed-profile">
          <header><div class="employee-person"><i>{{ employee.displayName.slice(0, 1) }}</i><span><b>{{ employee.displayName }}</b><small>登录账号 · {{ employee.username }}</small></span></div><em>已离职</em></header>
          <dl><div><dt>原岗位</dt><dd>{{ employee.positionName }}</dd></div><div><dt>原部门</dt><dd>{{ employee.departmentName || '未分配' }}</dd></div><div class="departed-time"><dt>离职日期</dt><dd>{{ formatDate(employee.departedAt) }}</dd></div></dl>
          <footer><span>历史数据已归档</span><div class="employee-actions"><button @click="openEdit(employee)">修改资料</button><button class="restore" @click="toggleStatus(employee)">恢复在职</button></div></footer>
        </article>
      </div>
    </section>

    <div v-if="modal" class="modal-mask" @mousedown.self="closeModal">
      <section class="employee-modal panel">
        <header><div><span class="eyebrow">{{ modal === 'add' ? 'NEW EMPLOYEE' : modal === 'edit' ? 'EDIT PROFILE' : 'RESET PASSWORD' }}</span><h2>{{ modal === 'add' ? '添加员工' : modal === 'edit' ? `修改 ${target?.displayName} 的信息` : `重置 ${target?.displayName} 的密码` }}</h2></div><button @click="closeModal">×</button></header>
        <form v-if="modal === 'add' || modal === 'edit'" class="employee-form" @submit.prevent="saveEmployee">
          <p class="modal-tip"><b>账号规则</b><br>员工姓名将同时作为登录账号，姓名发生变更时账号会同步更新。</p>
          <label class="floating-field"><input v-model="employeeForm.displayName" required placeholder=" " /><span>员工真实姓名</span></label>
          <label class="floating-field"><select v-model="employeeForm.role" :disabled="target?.role === 'GENERAL_MANAGER'" @change="roleChanged"><option value="SALESPERSON">业务员</option><option value="MANAGER">经理</option><option v-if="target?.role === 'GENERAL_MANAGER'" value="GENERAL_MANAGER">总经理</option></select><span>角色权限</span></label>
          <label class="floating-field"><input v-model="employeeForm.positionName" required placeholder=" " /><span>岗位名称</span></label>
          <label v-if="employeeForm.role !== 'GENERAL_MANAGER'" class="floating-field"><select v-model="employeeForm.departmentId" required><option :value="null" disabled>请选择部门</option><option v-for="department in departments" :key="department.id" :value="department.id">{{ department.name }}</option></select><span>所属部门</span></label>
          <label v-if="modal === 'add'" class="floating-field"><input v-model="employeeForm.password" type="password" placeholder=" " /><span>初始密码（留空使用 123456）</span></label>
          <button class="primary-button" type="submit" :disabled="saving">{{ saving ? '正在保存…' : '确认保存' }}</button>
        </form>
        <form v-else class="employee-form" @submit.prevent="resetPassword">
          <p class="modal-tip"><b>密码重置</b><br>重置不会影响员工的历史日报和业务数据。</p>
          <label class="floating-field"><input v-model="resetForm.newPassword" type="password" required placeholder=" " /><span>新密码</span></label>
          <label class="floating-field"><input v-model="resetForm.confirmPassword" type="password" required placeholder=" " /><span>确认新密码</span></label>
          <button class="primary-button" type="submit" :disabled="saving">{{ saving ? '正在保存…' : '确认重置' }}</button>
        </form>
      </section>
    </div>
  </div>
</template>

<style scoped>
.employee-heading,.card-head { display:flex; align-items:flex-end; justify-content:space-between; gap:20px; }.employee-heading .primary-button { flex:0 0 auto; }.employee-card { padding:24px; border-top:3px solid #3c8dbc; box-shadow:0 8px 24px rgba(35,62,92,.08); }.departed-card { margin-top:22px; border-top-color:#71869b; background:linear-gradient(180deg,#fff 0%,#fbfcfe 100%); }.card-head { align-items:center; padding-bottom:18px; border-bottom:1px solid var(--line); }.card-head h2 { margin:0; color:#293b54; font-size:21px; }.card-head p { margin:5px 0 0; color:#8a97a8; font-size:12px; }.card-head > span { padding:7px 11px; border-radius:14px; color:#2c6caa; background:#edf5fd; font-size:11px; }.employee-table { display:grid; grid-template-columns:1.5fr .7fr .7fr .8fr .8fr 1.55fr; align-items:center; gap:12px; padding:12px 14px; }.table-head { margin-top:17px; border-radius:7px; color:#7c899c; background:#f4f6f9; font-size:11px; }.employee-row { min-height:76px; border-bottom:1px solid #edf0f4; color:#56677f; font-size:12px; }.employee-person { display:flex; align-items:center; gap:12px; }.employee-person i { display:grid; width:38px; height:38px; place-items:center; border-radius:8px; color:#fff; background:#3c8dbc; font-style:normal; font-weight:700; }.employee-person b,.employee-person small { display:block; }.employee-person b { color:#2c405b; font-size:14px; }.employee-person small { margin-top:3px; color:#9aa5b4; font-size:10px; }.employee-row > strong { color:#334e70; }.role-tag { color:#3a679a; }.employee-actions { display:flex; flex-wrap:wrap; gap:6px; }.employee-actions button { padding:7px 9px; border:1px solid #d8e8fb; border-radius:7px; color:#3569aa; background:#edf4ff; cursor:pointer; font-size:10px; font-weight:700; }.employee-actions button.danger { border-color:#ffd6d6; color:#b95757; background:#fff0f0; }.employee-actions button.restore { border-color:#bfe5d4; color:#15714f; background:#e8f7f1; }.empty-state { padding:48px; color:#94a0b0; text-align:center; font-size:12px; }.departed-heading { display:flex; align-items:center; justify-content:space-between; gap:24px; padding-bottom:21px; border-bottom:1px solid #e6ebf1; }.departed-heading-main { display:flex; align-items:center; gap:14px; }.departed-heading-icon { display:grid; width:44px; height:44px; place-items:center; border-radius:12px; color:#fff; background:linear-gradient(145deg,#73879c,#4e6175); box-shadow:0 8px 18px rgba(71,90,110,.2); font-size:14px; font-weight:800; }.departed-heading h2 { margin:4px 0 2px; color:#2b3d53; font-size:21px; }.departed-heading p { margin:0; color:#8a96a6; font-size:11px; }.departed-total { min-width:86px; padding:10px 14px; border:1px solid #dfe6ed; border-radius:10px; text-align:center; background:#f6f8fa; }.departed-total strong,.departed-total span { display:block; }.departed-total strong { color:#455c72; font-size:21px; line-height:1; }.departed-total span { margin-top:5px; color:#8a97a6; font-size:9px; }.departed-grid { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:14px; margin-top:18px; }.departed-profile { overflow:hidden; border:1px solid #e0e7ee; border-radius:12px; background:#fff; box-shadow:0 4px 14px rgba(45,65,87,.05); transition:transform .18s,box-shadow .18s,border-color .18s; }.departed-profile:hover { transform:translateY(-2px); border-color:#ccd8e3; box-shadow:0 10px 22px rgba(45,65,87,.1); }.departed-profile > header { display:flex; align-items:center; justify-content:space-between; gap:12px; padding:16px 16px 14px; }.departed-profile .employee-person i { width:42px; height:42px; border-radius:11px; background:linear-gradient(145deg,#8999a9,#65788b); font-size:14px; }.departed-profile header em { flex:0 0 auto; padding:5px 8px; border:1px solid #eadada; border-radius:13px; color:#9a5d5d; background:#fff5f5; font-size:9px; font-style:normal; font-weight:700; }.departed-profile dl { display:grid; grid-template-columns:repeat(3,1fr); margin:0; padding:13px 16px; border-top:1px solid #edf0f3; border-bottom:1px solid #edf0f3; background:#f8fafc; }.departed-profile dl > div { min-width:0; padding:0 9px; border-right:1px solid #e4e9ee; }.departed-profile dl > div:first-child { padding-left:0; }.departed-profile dl > div:last-child { padding-right:0; border-right:0; }.departed-profile dt { margin-bottom:5px; color:#98a3b0; font-size:9px; }.departed-profile dd { overflow:hidden; margin:0; color:#43566c; font-size:11px; font-weight:700; text-overflow:ellipsis; white-space:nowrap; }.departed-profile .departed-time dd { color:#9a6262; }.departed-profile > footer { display:flex; align-items:center; justify-content:space-between; gap:10px; padding:13px 16px; }.departed-profile > footer > span { color:#a0a9b4; font-size:9px; }.departed-profile footer .employee-actions { flex-wrap:nowrap; }.departed-empty { display:grid; place-items:center; padding:42px; }.departed-empty > span { display:grid; width:42px; height:42px; place-items:center; margin-bottom:10px; border-radius:50%; color:#8493a3; background:#edf1f5; font-weight:700; }.departed-empty strong { color:#55687d; font-size:13px; }.departed-empty p { margin:5px 0 0; color:#9aa5b1; font-size:10px; }.notice { margin:14px 0; padding:11px 14px; border-radius:6px; font-size:11px; }.notice.success { color:#147755; background:#e8f7f1; }.notice.error { color:#b74747; background:#fff0f0; }.modal-mask { position:fixed; z-index:70; inset:0; display:grid; place-items:center; padding:20px; background:rgba(16,32,52,.48); backdrop-filter:blur(3px); }.employee-modal { width:min(580px,100%); padding:30px 32px 32px; border-top:4px solid #3c8dbc; box-shadow:0 24px 65px rgba(12,33,58,.24); }.employee-modal header { display:flex; align-items:flex-start; justify-content:space-between; padding-bottom:17px; border-bottom:1px solid var(--line); }.employee-modal header h2 { margin:5px 0 0; color:#2d405a; font-size:22px; }.employee-modal header button { width:34px; height:34px; border-radius:8px; color:#718197; background:#f0f3f7; cursor:pointer; font-size:18px; }.employee-form { display:grid; gap:17px; margin-top:22px; }.employee-form .primary-button { width:max-content; min-height:44px; padding:0 24px; }.modal-tip { margin:0; padding:13px 14px; border-left:3px solid #3c8dbc; color:#6d7e94; background:#f4f8fc; font-size:11px; line-height:1.7; }.modal-tip b { color:#356a9c; }.floating-field { position:relative; display:block; }.floating-field input,.floating-field select { width:100%; height:48px; padding:19px 15px 5px; border:1px solid #d7e2ed; border-radius:10px; color:#2f3e56; background:#fbfdff; font-size:13px; }.floating-field span { position:absolute; top:7px; left:15px; color:#3c8dbc; font-size:10px; font-weight:700; pointer-events:none; }.floating-field input:focus,.floating-field select:focus { border-color:#4c9ac6; background:#fff; box-shadow:0 0 0 4px rgba(60,140,188,.11); }

.active-card { overflow:hidden; padding:0; border:1px solid #dce7f2; border-top:0; border-radius:14px; box-shadow:0 10px 30px rgba(31,67,104,.08); }
.active-overview { display:flex; align-items:center; justify-content:space-between; gap:24px; padding:24px 26px; border-bottom:1px solid #dce8f4; background:linear-gradient(120deg,#f7fbff 0%,#eef7ff 56%,#f9fcff 100%); }
.active-heading-main { display:flex; align-items:center; gap:15px; }
.active-heading-icon { display:grid; width:48px; height:48px; flex:0 0 48px; place-items:center; border-radius:13px; color:#fff; background:linear-gradient(145deg,#459bd0,#246ca9); box-shadow:0 9px 20px rgba(42,119,176,.25); font-size:15px; font-weight:800; }
.active-heading-main h2 { margin:4px 0 3px; color:#203b59; font-size:21px; line-height:1.15; }
.active-heading-main p { margin:0; color:#7b8da2; font-size:11px; }
.active-summary { display:flex; align-items:stretch; gap:10px; }
.active-summary > div { min-width:100px; padding:10px 14px; border:1px solid rgba(73,137,187,.14); border-radius:11px; background:rgba(255,255,255,.78); box-shadow:0 3px 10px rgba(37,83,122,.05); }
.active-summary span { display:block; margin-bottom:4px; color:#8495a8; font-size:9px; }
.active-summary strong { color:#246ca9; font-size:22px; line-height:1; }
.active-summary small { margin-left:4px; color:#7f91a3; font-size:9px; }
.team-table-shell { padding:18px 20px 8px; background:#fff; }
.active-card .employee-table { grid-template-columns:1.45fr .66fr .68fr .82fr .9fr 1.45fr; gap:14px; padding:13px 15px; }
.active-card .table-head { margin:0 0 4px; border:1px solid #e8eef5; border-radius:9px; color:#7d8ea2; background:#f5f8fb; font-size:10px; font-weight:700; letter-spacing:.02em; }
.active-card .employee-row { position:relative; min-height:80px; border-bottom:1px solid #edf2f6; color:#53677f; font-size:11px; transition:background .18s,transform .18s; }
.active-card .employee-row:hover { z-index:1; border-radius:9px; background:#f8fbfe; transform:translateX(2px); }
.active-card .employee-person i { width:42px; height:42px; border-radius:12px; background:linear-gradient(145deg,#4ba0d1,#286fac); box-shadow:0 6px 14px rgba(45,122,177,.2); font-size:14px; }
.active-card .employee-person b { color:#203a57; font-size:13px; }
.active-card .employee-person small { color:#92a0b0; font-size:9px; }
.position-cell { width:max-content; max-width:100%; padding:6px 9px; border-radius:7px; color:#3d5c7c; background:#f0f4f8; font-weight:700; }
.role-badge { width:max-content; padding:6px 9px; border:1px solid #cfe2f4; border-radius:14px; color:#2d70a8; background:#edf6fd; font-size:9px; font-weight:800; }
.role-badge.manager { border-color:#d8d8f2; color:#675ea8; background:#f3f1fd; }
.role-badge.general_manager { border-color:#f1dcae; color:#9a6b16; background:#fff8e9; }
.department-cell { display:flex; align-items:center; gap:7px; color:#435a73; font-weight:700; }
.department-cell i { display:grid; width:24px; height:24px; place-items:center; border-radius:7px; color:#47799f; background:#edf4f9; font-size:9px; font-style:normal; }
.login-cell { display:flex; align-items:center; gap:8px; }
.login-cell > i { width:7px; height:7px; flex:0 0 7px; border-radius:50%; background:#c9d1d9; box-shadow:0 0 0 3px #f1f3f5; }
.login-cell > i.online { background:#32b77b; box-shadow:0 0 0 3px #e5f7ef; }
.login-cell b,.login-cell small { display:block; }
.login-cell b { color:#4a6077; font-size:10px; }
.login-cell small { margin-top:3px; color:#a0aab5; font-size:8px; }
.active-card .employee-actions { flex-wrap:nowrap; }
.active-card .employee-actions button { min-height:31px; padding:0 10px; border-color:#d8e7f5; border-radius:7px; color:#316fa4; background:#f0f6fc; transition:transform .16s,box-shadow .16s,background .16s; }
.active-card .employee-actions button:hover { background:#e5f1fb; box-shadow:0 4px 10px rgba(48,108,157,.12); transform:translateY(-1px); }
.active-card .employee-actions button.danger { border-color:#f3d6d6; color:#b65353; background:#fff4f4; }
.active-card .employee-actions button.danger:hover { background:#ffeaea; }
@media (max-width:1180px) { .departed-grid { grid-template-columns:repeat(2,minmax(0,1fr)); } }
@media (max-width:900px) { .employee-card { overflow-x:auto; }.employee-table { min-width:980px; }.active-card { overflow:hidden; }.active-overview { align-items:flex-start; flex-direction:column; }.team-table-shell { overflow-x:auto; }.departed-card { overflow:visible; }.departed-grid { grid-template-columns:1fr; } }
@media (max-width:620px) { .active-overview { padding:20px; }.active-summary { width:100%; }.active-summary > div { min-width:0; flex:1; }.active-heading-main { align-items:flex-start; }.team-table-shell { padding:14px 12px 6px; }.departed-heading { align-items:flex-start; }.departed-total { min-width:72px; }.departed-profile dl { grid-template-columns:1fr; gap:10px; }.departed-profile dl > div { padding:0; border-right:0; }.departed-profile > footer { align-items:flex-start; flex-direction:column; } }
</style>
