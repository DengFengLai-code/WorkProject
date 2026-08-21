<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { apiFetch } from '@/services/auth'

interface EvaluationTotals { total: number; excellent: number; qualified: number; unqualified: number }
interface EmployeeSummary {
  userId: number
  displayName: string
  positionName: string
  departmentId: number | null
  departmentName: string
  submittedDays: number
  phoneCallCount: number
  phoneCallMinutes: number
  wechatContactCount: number
  wechatContactMinutes: number
  customerVisitCount: number
  customerVisitMinutes: number
  leadSearchCount: number
  leadSearchMinutes: number
  businessCount: number
  completedBusinessCount: number
  amount: number
  contributionAmount: number
  evaluations: EvaluationTotals
}
interface PeriodOverview {
  startDate: string
  endDate: string
  dayCount: number
  employeeCount: number
  submittedDays: number
  evaluations: EvaluationTotals
  employees: EmployeeSummary[]
}

const now = new Date()
const today = dateValue(now)
const monday = new Date(now)
monday.setDate(now.getDate() - ((now.getDay() + 6) % 7))

const startDate = ref(dateValue(monday))
const endDate = ref(today)
const loading = ref(true)
const error = ref('')
const overview = ref<PeriodOverview>({
  startDate: startDate.value, endDate: endDate.value, dayCount: 0, employeeCount: 0,
  submittedDays: 0, evaluations: { total: 0, excellent: 0, qualified: 0, unqualified: 0 }, employees: [],
})
const selectedIds = ref<number[]>([])
const pickerId = ref<number | ''>('')

const departments = computed(() => {
  const result = new Map<string, EmployeeSummary[]>()
  for (const employee of overview.value.employees) {
    const items = result.get(employee.departmentName) || []
    items.push(employee)
    result.set(employee.departmentName, items)
  }
  return [...result.entries()].map(([name, employees]) => ({ name, employees }))
})
const selectedEmployees = computed(() => selectedIds.value
  .map((id) => overview.value.employees.find((employee) => employee.userId === id))
  .filter((employee): employee is EmployeeSummary => Boolean(employee)))
const availableEmployees = computed(() => overview.value.employees.filter((employee) => !selectedIds.value.includes(employee.userId)))
const maxPhoneCalls = computed(() => Math.max(1, ...selectedEmployees.value.map((employee) => employee.phoneCallCount)))
const maxContribution = computed(() => Math.max(1, ...selectedEmployees.value.map((employee) => Number(employee.contributionAmount))))

function dateValue(value: Date) {
  return `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`
}
function displayDate(value: string) {
  const [, month, day] = value.split('-')
  return `${Number(month)}月${Number(day)}日`
}
function money(value: number) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 2 }).format(Number(value || 0))
}
function duration(minutes: number) {
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return hours ? `${hours}小时${rest ? `${rest}分` : ''}` : `${rest}分钟`
}
function evaluationRate(employee: EmployeeSummary) {
  if (!employee.evaluations.total) return 0
  return Math.round(((employee.evaluations.excellent + employee.evaluations.qualified) / employee.evaluations.total) * 100)
}

async function loadOverview() {
  if (startDate.value > endDate.value) {
    error.value = '开始日期不能晚于结束日期'
    return
  }
  loading.value = true
  error.value = ''
  try {
    overview.value = await apiFetch<PeriodOverview>(
      `/api/general-manager/period-review?startDate=${startDate.value}&endDate=${endDate.value}`,
    )
    selectedIds.value = selectedIds.value.filter((id) => overview.value.employees.some((employee) => employee.userId === id))
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '区间总评加载失败'
  } finally {
    loading.value = false
  }
}
function addEmployee(userId: number) {
  if (!selectedIds.value.includes(userId)) selectedIds.value.push(userId)
  pickerId.value = ''
}
function addFromPicker() {
  if (typeof pickerId.value === 'number') addEmployee(pickerId.value)
}
function removeEmployee(userId: number) {
  selectedIds.value = selectedIds.value.filter((id) => id !== userId)
}

onMounted(loadOverview)
</script>

<template>
  <div class="period-review-page">
    <header class="page-heading">
      <div><p class="eyebrow">PERFORMANCE REVIEW</p><h1 class="page-title">周报总评与业绩对比</h1><p class="page-subtitle">默认统计本周评价；可自定义起止日期，并将多名员工加入同屏对比。</p></div>
      <RouterLink class="back-link" to="/general-manager/reports">返回日报列表</RouterLink>
    </header>

    <section class="range-panel panel">
      <label><span>开始日期</span><input v-model="startDate" type="date" :max="endDate" /></label>
      <i>至</i>
      <label><span>结束日期</span><input v-model="endDate" type="date" :min="startDate" :max="today" /></label>
      <button :disabled="loading" @click="loadOverview">{{ loading ? '统计中…' : '重新统计' }}</button>
      <p>{{ displayDate(overview.startDate) }} — {{ displayDate(overview.endDate) }}，共 {{ overview.dayCount }} 天</p>
    </section>

    <p v-if="error" class="notice error">{{ error }}</p>
    <div v-if="loading" class="empty panel">正在汇总日报、评价和业务数据…</div>
    <template v-else>
      <section class="evaluation-summary">
        <article class="summary-card total"><span>参与统计</span><strong>{{ overview.employeeCount }}</strong><small>名在职业务员 · {{ overview.submittedDays }} 人次日报</small></article>
        <article class="summary-card excellent"><span>优秀</span><strong>{{ overview.evaluations.excellent }}</strong><small>次评价</small></article>
        <article class="summary-card qualified"><span>合格</span><strong>{{ overview.evaluations.qualified }}</strong><small>次评价</small></article>
        <article class="summary-card unqualified"><span>不合格</span><strong>{{ overview.evaluations.unqualified }}</strong><small>次评价</small></article>
        <article class="summary-card pending"><span>已评价总数</span><strong>{{ overview.evaluations.total }}</strong><small>按所选日期累计</small></article>
      </section>

      <section class="comparison-panel panel">
        <header class="section-head">
          <div><p class="eyebrow">EMPLOYEE COMPARISON</p><h2>员工区间业绩对比</h2><p>点击下方员工或使用右侧选择框，可持续添加人员并排比较。</p></div>
          <div class="employee-picker"><select v-model="pickerId"><option value="">选择员工</option><option v-for="employee in availableEmployees" :key="employee.userId" :value="employee.userId">{{ employee.departmentName }} · {{ employee.displayName }}</option></select><button :disabled="pickerId === ''" @click="addFromPicker">＋ 添加对比</button></div>
        </header>
        <div v-if="!selectedEmployees.length" class="comparison-empty">尚未选择员工，请从下方评价统计中点击员工。</div>
        <div v-else class="comparison-grid">
          <article v-for="employee in selectedEmployees" :key="employee.userId" class="comparison-card">
            <header><div class="avatar">{{ employee.displayName.slice(0, 1) }}</div><div><h3>{{ employee.displayName }}</h3><p>{{ employee.departmentName }} · {{ employee.positionName || '销售' }}</p></div><button title="移出对比" @click="removeEmployee(employee.userId)">×</button></header>
            <div class="main-metrics"><div><span>业务金额</span><strong>{{ money(employee.amount) }}</strong></div><div><span>贡献总量</span><strong>{{ money(employee.contributionAmount) }}</strong></div></div>
            <div class="metric-grid"><div><span>日报</span><b>{{ employee.submittedDays }} 天</b></div><div><span>电话数量</span><b>{{ employee.phoneCallCount }}</b></div><div><span>微信沟通</span><b>{{ employee.wechatContactCount }}</b></div><div><span>客户拜访</span><b>{{ employee.customerVisitCount }}</b></div><div><span>查找名单</span><b>{{ employee.leadSearchCount }}</b></div><div><span>业务</span><b>{{ employee.businessCount }} 条</b></div></div>
            <div class="bar-row"><span>电话量</span><i><b :style="{ width: `${employee.phoneCallCount / maxPhoneCalls * 100}%` }" /></i><em>{{ employee.phoneCallCount }}</em></div>
            <div class="bar-row green"><span>贡献额</span><i><b :style="{ width: `${Number(employee.contributionAmount) / maxContribution * 100}%` }" /></i><em>{{ money(employee.contributionAmount) }}</em></div>
            <div class="evaluation-line"><span class="excellent">优秀 {{ employee.evaluations.excellent }}</span><span class="qualified">合格 {{ employee.evaluations.qualified }}</span><span class="unqualified">不合格 {{ employee.evaluations.unqualified }}</span><b>达标率 {{ evaluationRate(employee) }}%</b></div>
            <footer>沟通时长 {{ duration(employee.phoneCallMinutes + employee.wechatContactMinutes + employee.customerVisitMinutes) }} · 已完成业务 {{ employee.completedBusinessCount }} 条</footer>
          </article>
        </div>
      </section>

      <section v-for="department in departments" :key="department.name" class="department-panel panel">
        <header><div><i>部</i><span><h2>{{ department.name }}</h2><p>{{ department.employees.length }} 名业务员的区间评价统计</p></span></div></header>
        <div class="employee-table table-head"><span>员工</span><span>日报天数</span><span>优秀</span><span>合格</span><span>不合格</span><span>业务数</span><span>贡献额</span><span>操作</span></div>
        <button v-for="employee in department.employees" :key="employee.userId" class="employee-table employee-row" @click="addEmployee(employee.userId)">
          <span class="person"><i>{{ employee.displayName.slice(0, 1) }}</i><span><b>{{ employee.displayName }}</b><small>{{ employee.positionName || '销售' }}</small></span></span>
          <b>{{ employee.submittedDays }}</b><em class="excellent">{{ employee.evaluations.excellent }}</em><em class="qualified">{{ employee.evaluations.qualified }}</em><em class="unqualified">{{ employee.evaluations.unqualified }}</em><b>{{ employee.businessCount }}</b><strong>{{ money(employee.contributionAmount) }}</strong><span class="add-action">{{ selectedIds.includes(employee.userId) ? '已加入对比 ✓' : '加入对比 ＋' }}</span>
        </button>
      </section>
    </template>
  </div>
</template>

<style scoped>
.page-heading{display:flex;align-items:flex-end;justify-content:space-between;gap:18px}.back-link{padding:9px 13px;border:1px solid #d7e3f2;border-radius:8px;color:#3268ae;background:#f5f9ff;font-size:11px;font-weight:700}.range-panel{display:flex;align-items:flex-end;gap:12px;margin-top:22px;padding:16px 18px;border-top:3px solid #3c8dbc}.range-panel label{display:grid;gap:6px;color:#73839a;font-size:10px}.range-panel input,.employee-picker select{height:38px;padding:0 11px;border:1px solid #d8e1ec;border-radius:8px;color:#354f70;background:#fff;outline:0}.range-panel>i{padding-bottom:11px;color:#94a0b0;font-size:10px;font-style:normal}.range-panel>button,.employee-picker button{height:38px;padding:0 16px;border-radius:8px;color:#fff;background:#326daf;cursor:pointer;font-size:11px;font-weight:700}.range-panel button:disabled,.employee-picker button:disabled{cursor:not-allowed;opacity:.55}.range-panel>p{margin:0 0 10px auto;color:#8391a5;font-size:11px}.evaluation-summary{display:grid;grid-template-columns:1.4fr repeat(4,1fr);gap:12px;margin-top:16px}.summary-card{position:relative;overflow:hidden;padding:17px 18px;border:1px solid #e3e9f1;border-radius:11px;background:#fff}.summary-card:after{position:absolute;top:0;right:0;width:45px;height:45px;border-radius:0 0 0 45px;background:var(--tone);content:'';opacity:.65}.summary-card span,.summary-card strong,.summary-card small{display:block}.summary-card span{color:#728198;font-size:11px}.summary-card strong{margin:5px 0 2px;color:var(--ink);font-size:25px}.summary-card small{color:#96a1b0;font-size:9px}.summary-card.total{--tone:#dceaff;--ink:#275fa8}.summary-card.excellent{--tone:#d9f4e8;--ink:#17815b}.summary-card.qualified{--tone:#fff0c8;--ink:#a56d15}.summary-card.unqualified{--tone:#ffe0e0;--ink:#bf4c4c}.summary-card.pending{--tone:#e8eaf0;--ink:#576981}.comparison-panel,.department-panel{margin-top:16px;padding:20px}.section-head{display:flex;align-items:center;justify-content:space-between;gap:20px;padding-bottom:17px;border-bottom:1px solid #e8edf3}.section-head h2,.department-panel h2{margin:4px 0;color:#293f5c;font-size:18px}.section-head p,.department-panel p{margin:0;color:#8996a8;font-size:10px}.employee-picker{display:flex;gap:8px}.employee-picker select{min-width:220px}.comparison-empty,.empty{padding:52px 20px;color:#8b98aa;text-align:center;font-size:12px}.comparison-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(290px,1fr));gap:14px;margin-top:17px}.comparison-card{padding:17px;border:1px solid #dfe7f1;border-top:3px solid #3c8dbc;border-radius:10px;background:linear-gradient(145deg,#fff,#f8fbff)}.comparison-card>header{display:flex;align-items:center;gap:10px}.avatar,.person>i,.department-panel>header i{display:grid;place-items:center;color:#fff;background:linear-gradient(145deg,#4384df,#2763b4);font-style:normal;font-weight:800}.avatar{width:39px;height:39px;border-radius:10px}.comparison-card h3{margin:0;color:#293e59;font-size:16px}.comparison-card header p{margin:3px 0 0;color:#8b98a8;font-size:9px}.comparison-card header button{margin-left:auto;color:#8795a8;background:transparent;cursor:pointer;font-size:20px}.main-metrics{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:14px}.main-metrics>div{padding:11px;border-radius:8px;background:#eef5fd}.main-metrics span,.main-metrics strong{display:block}.main-metrics span{color:#7c8ca1;font-size:9px}.main-metrics strong{margin-top:4px;color:#275b94;font-size:15px}.metric-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:1px;margin-top:13px;overflow:hidden;border:1px solid #e8edf3;border-radius:8px;background:#e8edf3}.metric-grid div{padding:9px;background:#fff}.metric-grid span,.metric-grid b{display:block}.metric-grid span{color:#8a97a8;font-size:8px}.metric-grid b{margin-top:3px;color:#3c506b;font-size:11px}.bar-row{display:grid;grid-template-columns:45px 1fr auto;align-items:center;gap:7px;margin-top:12px;color:#78889d;font-size:9px}.bar-row>i{height:6px;overflow:hidden;border-radius:5px;background:#e6edf6}.bar-row>i>b{display:block;height:100%;border-radius:5px;background:#3b79ca}.bar-row.green>i>b{background:#2aa57b}.bar-row em{font-style:normal}.evaluation-line{display:flex;align-items:center;flex-wrap:wrap;gap:5px;margin-top:14px}.evaluation-line span,.employee-row em{padding:4px 7px;border-radius:10px;font-size:8px;font-style:normal}.excellent{color:#17815b;background:#e7f7ef}.qualified{color:#a66f18;background:#fff4dc}.unqualified{color:#bd4b4b;background:#fff0f0}.evaluation-line b{margin-left:auto;color:#425a78;font-size:9px}.comparison-card footer{margin-top:12px;padding-top:10px;border-top:1px dashed #dce4ed;color:#8190a3;font-size:9px}.department-panel>header{display:flex;align-items:center;padding-bottom:14px}.department-panel>header>div{display:flex;align-items:center;gap:10px}.department-panel>header i{width:34px;height:34px;border-radius:9px}.employee-table{display:grid;grid-template-columns:1.3fr .65fr .55fr .55fr .65fr .65fr 1fr .9fr;align-items:center;gap:10px;width:100%;padding:11px 13px;text-align:left}.table-head{border-radius:8px;color:#7e8da2;background:#f3f6fa;font-size:9px}.employee-row{min-height:58px;border-bottom:1px solid #edf0f4;color:#52657e;background:#fff;cursor:pointer;font-size:11px}.employee-row:hover{background:#f8fbff}.person{display:flex;align-items:center;gap:8px}.person>i{width:29px;height:29px;border-radius:7px}.person b,.person small{display:block}.person b{color:#2e425e}.person small{margin-top:2px;color:#96a1b0;font-size:8px}.employee-row>strong{color:#18805d}.add-action{color:#2d67ad;font-size:9px;font-weight:700}.notice{margin:14px 0;padding:11px 14px;border-radius:8px;font-size:11px}.notice.error{color:#b74747;background:#fff0f0}@media(max-width:900px){.evaluation-summary{grid-template-columns:repeat(2,1fr)}.summary-card.total{grid-column:1/-1}.range-panel,.section-head{align-items:stretch;flex-direction:column}.range-panel>p{margin:0}.employee-picker{flex-direction:column}.employee-picker select{min-width:0}.employee-table{min-width:850px}.department-panel{overflow:auto}}@media(max-width:600px){.page-heading{align-items:stretch;flex-direction:column}.evaluation-summary{grid-template-columns:1fr 1fr}.comparison-grid{grid-template-columns:1fr}.main-metrics{grid-template-columns:1fr}.metric-grid{grid-template-columns:1fr 1fr}}
</style>
