<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { apiFetch } from '@/services/auth'

interface MemberWeek {
  userId: number
  displayName: string
  positionName: string
  businessCount: number
  amount: number
  contributionAmount: number
}

interface DepartmentWeek {
  departmentId: number
  departmentName: string
  memberCount: number
  businessCount: number
  amount: number
  contributionAmount: number
  members: MemberWeek[]
}

interface WeeklyOverview {
  weekStart: string
  weekEnd: string
  totalAmount: number
  totalContributionAmount: number
  departments: DepartmentWeek[]
}

interface WeeklyDetail {
  displayName: string
  positionName: string
  departmentName: string
  weekStart: string
  weekEnd: string
  amount: number
  contributionAmount: number
  businessCount: number
  businesses: Array<{
    businessKey: string
    reportDate: string
    customerName: string
    businessType: string
    unitPrice: string
    amount: number
    contributionAmount: number
    expectedCompletionDate: string
    completed: boolean
    changeType: string
  }>
}

const now = new Date()
const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
const selectedDate = ref(today)
const loading = ref(true)
const error = ref('')
const overview = ref<WeeklyOverview>({ weekStart: today, weekEnd: today, totalAmount: 0, totalContributionAmount: 0, departments: [] })
const detail = ref<WeeklyDetail | null>(null)
const detailLoading = ref(false)
const detailError = ref('')

const weekLabel = computed(() => `${formatDate(overview.value.weekStart)} 至 ${formatDate(overview.value.weekEnd)}`)

function formatDate(value: string) {
  if (!value) return '—'
  const [, month, day] = value.split('-')
  return `${Number(month)}月${Number(day)}日`
}

function money(value: number) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 2 }).format(Number(value || 0))
}

function changeLabel(value: string) {
  return ({ NEW: '新增', UPDATE: '更新', COMPLETE: '完结', REOPEN: '重新开启' } as Record<string, string>)[value] || value
}

async function loadOverview() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await apiFetch<WeeklyOverview>(`/api/general-manager/weekly-business?date=${selectedDate.value}`)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '周报加载失败'
  } finally {
    loading.value = false
  }
}

async function openDetail(member: MemberWeek) {
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  try {
    detail.value = await apiFetch<WeeklyDetail>(`/api/general-manager/weekly-business/users/${member.userId}?date=${selectedDate.value}`)
  } catch (reason) {
    detailError.value = reason instanceof Error ? reason.message : '业务明细加载失败'
  } finally {
    detailLoading.value = false
  }
}

onMounted(loadOverview)
</script>

<template>
  <div class="weekly-page">
    <header class="page-heading weekly-heading">
      <div><p class="eyebrow">WEEKLY PERFORMANCE</p><h1 class="page-title">查看周报</h1><p class="page-subtitle">按部门汇总本周新增或更新的业务；点击员工可查看该周业务明细。</p></div>
      <label class="week-picker"><span>统计日期</span><input v-model="selectedDate" type="date" :max="today" @change="loadOverview" /></label>
    </header>

    <p v-if="error" class="notice error">{{ error }}</p>

    <section class="summary-strip panel">
      <div><span>统计周期</span><strong>{{ weekLabel }}</strong></div>
      <div><span>全公司业务金额</span><strong>{{ money(overview.totalAmount) }}</strong></div>
      <div><span>全公司贡献额</span><strong>{{ money(overview.totalContributionAmount) }}</strong></div>
      <p>只统计本周内新增或修改过的业务最新版本。</p>
    </section>

    <div v-if="loading" class="empty panel">正在汇总本周业务…</div>
    <div v-else-if="!overview.departments.length" class="empty panel">暂无可统计的部门</div>
    <section v-for="department in overview.departments" :key="department.departmentId" class="department-panel panel">
      <header class="department-title"><div><span class="department-mark">部</span><div><h2>{{ department.departmentName }}</h2><p>{{ department.memberCount }} 名业务员 · {{ department.businessCount }} 条本周业务</p></div></div><div class="department-total"><span>部门业务金额</span><b>{{ money(department.amount) }}</b><small>贡献额 {{ money(department.contributionAmount) }}</small></div></header>
      <div class="weekly-table table-head"><span>员工</span><span>岗位</span><span>本周业务数</span><span>业务金额</span><span>贡献额</span><span>操作</span></div>
      <div v-if="!department.members.length" class="department-empty">该部门暂无在职业务员</div>
      <div v-for="member in department.members" v-else :key="member.userId" class="weekly-table weekly-row">
        <div class="person"><i>{{ member.displayName.slice(0, 1) }}</i><b>{{ member.displayName }}</b></div>
        <span>{{ member.positionName || '销售' }}</span><strong>{{ member.businessCount }}</strong><b>{{ money(member.amount) }}</b><b class="contribution">{{ money(member.contributionAmount) }}</b>
        <button @click="openDetail(member)">查看本周业务 →</button>
      </div>
    </section>

    <div v-if="detail || detailLoading || detailError" class="modal-mask" @mousedown.self="detail=null; detailError=''; detailLoading=false">
      <section class="detail-modal panel">
        <header class="modal-head"><div><p class="eyebrow">WEEKLY BUSINESS DETAIL</p><h2>{{ detail?.displayName || '业务明细' }}</h2><p>{{ detail?.departmentName || '' }} · {{ detail ? `${formatDate(detail.weekStart)} 至 ${formatDate(detail.weekEnd)}` : '' }}</p></div><button @click="detail=null; detailError=''; detailLoading=false">×</button></header>
        <p v-if="detailError" class="notice error">{{ detailError }}</p>
        <div v-else-if="detailLoading" class="detail-empty">正在加载业务明细…</div>
        <template v-else-if="detail">
          <div class="detail-summary"><span>本周业务 {{ detail.businessCount }} 条</span><b>业务金额 {{ money(detail.amount) }}</b><b>贡献额 {{ money(detail.contributionAmount) }}</b></div>
          <div class="detail-table-wrap"><div class="detail-table table-head"><span>日期</span><span>客户名称</span><span>所做业务</span><span>金额</span><span>贡献额</span><span>预计完成</span><span>状态</span></div><div v-for="business in detail.businesses" :key="`${business.businessKey}-${business.reportDate}`" class="detail-table detail-row"><span>{{ business.reportDate }}</span><strong>{{ business.customerName }}</strong><span>{{ business.businessType }}</span><b>{{ money(business.amount) }}</b><b class="contribution">{{ money(business.contributionAmount) }}</b><span>{{ business.expectedCompletionDate || '—' }}</span><em :class="business.completed ? 'completed' : 'ongoing'">{{ business.completed ? '已完成' : changeLabel(business.changeType) }}</em></div></div>
          <p v-if="!detail.businesses.length" class="detail-empty">该员工本周暂无新增或更新业务</p>
        </template>
      </section>
    </div>
  </div>
</template>

<style scoped>
.weekly-heading { display:flex; align-items:flex-end; justify-content:space-between; gap:20px; }.week-picker { display:grid; gap:6px; min-width:190px; color:#6f8097; font-size:11px; }.week-picker input { height:39px; padding:0 10px; border:1px solid #d8e0e9; border-radius:7px; color:#36516f; background:#fff; outline:0; }.summary-strip { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)) 1.3fr; gap:16px; align-items:center; margin-top:22px; padding:17px 20px; border-top:3px solid #3c8dbc; }.summary-strip div { padding-right:14px; border-right:1px solid #e4eaf0; }.summary-strip span,.summary-strip strong { display:block; }.summary-strip span { color:#8391a4; font-size:11px; }.summary-strip strong { margin-top:5px; color:#284b70; font-size:19px; }.summary-strip p { margin:0; color:#8391a4; font-size:11px; line-height:1.7; }.department-panel { margin-top:18px; padding:0 20px 12px; border-top:3px solid #5a91bb; }.department-title { display:flex; align-items:center; justify-content:space-between; gap:20px; padding:18px 0; }.department-title > div { display:flex; align-items:center; gap:11px; }.department-mark { display:grid; width:37px; height:37px; place-items:center; border-radius:8px; color:#fff; background:#3c8dbc; font-size:13px; font-weight:800; }.department-title h2 { margin:0; color:#293f59; font-size:18px; }.department-title p { margin:4px 0 0; color:#8794a5; font-size:11px; }.department-total { display:grid !important; justify-items:end; gap:3px; }.department-total span,.department-total small { color:#8391a4; font-size:10px; }.department-total b { color:#2d6395; font-size:16px; }.weekly-table { display:grid; grid-template-columns:1.25fr .8fr .8fr 1fr 1fr .95fr; gap:12px; align-items:center; padding:12px 14px; }.table-head { border-radius:7px; color:#8290a2; background:#f3f6f9; font-size:10px; }.weekly-row { min-height:58px; border-bottom:1px solid #edf0f3; color:#56677d; font-size:12px; }.weekly-row > b,.weekly-row > strong { color:#2b4b6d; }.person { display:flex; align-items:center; gap:9px; }.person i { display:grid; width:29px; height:29px; place-items:center; border-radius:7px; color:#fff; background:#3c8dbc; font-style:normal; font-weight:700; }.contribution { color:#138060 !important; }.weekly-row button { width:max-content; padding:6px 0; color:#2d6fa8; background:transparent; cursor:pointer; font-size:11px; font-weight:700; }.department-empty,.empty,.detail-empty { padding:40px; color:#8d99a8; text-align:center; font-size:12px; }.empty { margin-top:18px; }.modal-mask { position:fixed; z-index:60; inset:0; display:grid; place-items:center; padding:20px; background:rgba(15,30,53,.45); backdrop-filter:blur(3px); }.detail-modal { width:min(1100px,100%); max-height:calc(100vh - 40px); overflow:auto; padding:24px; }.modal-head { display:flex; align-items:flex-start; justify-content:space-between; padding-bottom:16px; border-bottom:1px solid #e6ebf0; }.modal-head h2 { margin:4px 0; color:#2c405d; font-size:21px; }.modal-head p { margin:0; color:#8795a6; font-size:11px; }.modal-head button { display:grid; width:32px; height:32px; place-items:center; border-radius:7px; color:#64758c; background:#f0f3f6; cursor:pointer; font-size:18px; }.detail-summary { display:flex; gap:22px; margin-top:18px; padding:12px 15px; border-left:3px solid #3c8dbc; color:#63758a; background:#f5f8fc; font-size:12px; }.detail-summary b { color:#2e5f8f; }.detail-table-wrap { overflow:auto; margin-top:18px; }.detail-table { display:grid; min-width:820px; grid-template-columns:.75fr 1.3fr 1.15fr .85fr .85fr .95fr .75fr; gap:10px; align-items:center; padding:12px 14px; }.detail-row { min-height:58px; border-bottom:1px solid #edf0f4; color:#586a80; font-size:11px; }.detail-row strong,.detail-row b { color:#304a68; }.detail-row em { width:max-content; padding:5px 8px; border-radius:12px; font-size:10px; font-style:normal; }.detail-row em.completed { color:#147754; background:#e9f7f1; }.detail-row em.ongoing { color:#986a20; background:#fff5df; }.notice { margin:14px 0; padding:11px 14px; border-radius:7px; font-size:11px; }.notice.error { color:#b74747; background:#fff0f0; } @media(max-width:780px){.weekly-heading{align-items:stretch;flex-direction:column}.summary-strip{grid-template-columns:1fr 1fr}.summary-strip p{grid-column:1/-1}.department-title{align-items:flex-start;flex-direction:column}.department-total{justify-items:start}.detail-summary{flex-direction:column;gap:7px}}
</style>
