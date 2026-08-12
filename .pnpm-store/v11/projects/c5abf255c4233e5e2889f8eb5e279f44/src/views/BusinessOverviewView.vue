<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { apiFetch } from '@/services/auth'

interface Person {
  userId: number
  displayName: string
  role: string
  roleName: string
  businessCount: number
  completedCount: number
  openCount: number
  totalAmount: number
  totalContribution: number
}

interface BusinessRecord {
  businessKey: string
  reportDate: string
  versionNo: number
  customerName: string
  businessType: string
  unitPrice: string
  amount: number
  contributionAmount: number
  expectedCompletionDate: string
  completed: boolean
  changeType: string
}

interface OverviewResponse {
  people: Person[]
  businessCount: number
  totalAmount: number
  totalContribution: number
}

interface DetailResponse {
  displayName: string
  roleName: string
  records: BusinessRecord[]
}

const roleFilter = ref('ALL')
const data = ref<OverviewResponse>({ people: [], businessCount: 0, totalAmount: 0, totalContribution: 0 })
const loading = ref(true)
const error = ref('')
const detail = ref<DetailResponse | null>(null)
const detailLoading = ref(false)

function formatMoney(value: number) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 2 }).format(Number(value || 0))
}

async function loadOverview() {
  loading.value = true
  error.value = ''
  try {
    data.value = await apiFetch<OverviewResponse>(`/api/general-manager/business?role=${roleFilter.value}`)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '业务汇总加载失败'
  } finally {
    loading.value = false
  }
}

async function openDetail(person: Person) {
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await apiFetch<DetailResponse>(`/api/general-manager/business/${person.userId}`)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '业务明细加载失败'
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  detail.value = null
}

onMounted(loadOverview)
</script>

<template>
  <div>
    <p class="eyebrow">BUSINESS OVERVIEW</p>
    <h1 class="page-title">查看业务情况</h1>
    <p class="page-subtitle">查看业务员和经理的累计业务、总体贡献和完成状态；点击姓名查看全部业务明细。</p>

    <section class="summary-grid">
      <article class="panel"><span>业务人员</span><strong>{{ data.people.length }}</strong><small>当前在岗业务人员</small></article>
      <article class="panel"><span>累计业务</span><strong>{{ data.businessCount }}</strong><small>所有人员最新业务记录</small></article>
      <article class="panel money-card"><div><span>累计业务金额</span><strong>{{ formatMoney(data.totalAmount) }}</strong></div><div><span>累计贡献额</span><strong>{{ formatMoney(data.totalContribution) }}</strong></div></article>
    </section>

    <section class="business-panel panel">
      <header>
        <div>
          <span class="eyebrow">TEAM BUSINESS</span>
          <h2>人员业务总览</h2>
        </div>
        <div class="filter-tabs">
          <button :class="{ active: roleFilter === 'ALL' }" @click="roleFilter = 'ALL'; loadOverview()">全部人员</button>
          <button :class="{ active: roleFilter === 'SALESPERSON' }" @click="roleFilter = 'SALESPERSON'; loadOverview()">业务员</button>
          <button :class="{ active: roleFilter === 'MANAGER' }" @click="roleFilter = 'MANAGER'; loadOverview()">经理</button>
        </div>
      </header>
      <p v-if="error" class="notice error">{{ error }}</p>
      <div class="table-scroll">
        <div class="overview-table table-head"><span>人员</span><span>角色</span><span>业务数量</span><span>已完成</span><span>进行中</span><span>总体业务金额</span><span>总体贡献额</span><span>操作</span></div>
        <button v-for="person in data.people" :key="person.userId" class="overview-table person-row" @click="openDetail(person)">
          <strong>{{ person.displayName }}</strong>
          <span>{{ person.roleName }}</span>
          <b>{{ person.businessCount }}</b>
          <i class="completed">{{ person.completedCount }}</i>
          <i class="open">{{ person.openCount }}</i>
          <b>{{ formatMoney(person.totalAmount) }}</b>
          <b class="contribution">{{ formatMoney(person.totalContribution) }}</b>
          <em>查看全部业务 →</em>
        </button>
      </div>
      <div v-if="!loading && !data.people.length" class="empty-state">当前没有可展示的业务人员</div>
      <div v-if="loading" class="empty-state">正在加载业务汇总…</div>
    </section>

    <div v-if="detail || detailLoading" class="modal-backdrop" @click.self="closeDetail">
      <section class="detail-modal panel">
        <button class="close-button" @click="closeDetail">×</button>
        <p class="eyebrow">ALL BUSINESS RECORDS</p>
        <h2>{{ detail?.displayName || '正在加载' }}</h2>
        <p class="detail-subtitle">{{ detail?.roleName }} · 全部业务均为最新版本，已完成业务仍保留展示</p>
        <div v-if="detailLoading" class="empty-state">正在加载业务明细…</div>
        <div v-else class="detail-table-wrap">
          <div class="detail-table table-head"><span>客户名称</span><span>所做业务</span><span>单价</span><span>金额</span><span>贡献额</span><span>预计完成</span><span>状态</span></div>
          <div v-for="record in detail?.records" :key="record.businessKey" class="detail-table detail-row">
            <div><strong>{{ record.customerName }}</strong><small>v{{ record.versionNo }} · {{ record.reportDate }}</small></div>
            <span>{{ record.businessType || '—' }}</span>
            <span>{{ record.unitPrice || '—' }}</span>
            <span>{{ formatMoney(record.amount) }}</span>
            <span>{{ formatMoney(record.contributionAmount) }}</span>
            <span>{{ record.expectedCompletionDate || '—' }}</span>
            <i :class="record.completed ? 'completed' : 'open'">{{ record.completed ? '已完成' : '进行中' }}</i>
          </div>
          <div v-if="!detail?.records.length" class="empty-state">该人员暂时没有业务记录</div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.summary-grid { display: none; }
.business-panel { margin-top: 16px; padding: 20px; }.business-panel > header { display: flex; align-items: center; justify-content: space-between; gap: 18px; padding-bottom: 17px; border-bottom: 1px solid var(--line); }.business-panel h2 { margin: 5px 0 0; color: #293b58; font-size: 20px; }.filter-tabs { display: flex; gap: 6px; }.filter-tabs button { padding: 8px 13px; border-radius: 8px; color: #718096; background: #f3f6fa; cursor: pointer; font-size: 10px; }.filter-tabs button.active { color: white; background: #2b65ba; }.notice { padding: 10px 13px; border-radius: 8px; font-size: 10px; }.notice.error { color: #b54545; background: #fff0f0; }
.table-scroll,.detail-table-wrap { overflow-x: auto; }.overview-table { display: grid; min-width: 920px; grid-template-columns: 1.25fr .8fr .75fr .7fr .7fr 1.15fr 1.15fr 1.15fr; align-items: center; gap: 12px; padding: 12px 13px; }.table-head { margin-top: 16px; border-radius: 8px; color: #7a879a; background: #f4f6f9; font-size: 9px; }.person-row { width: 100%; border: 0; border-bottom: 1px solid #edf0f4; color: #5f6d82; background: transparent; text-align: left; cursor: pointer; font-size: 10px; }.person-row:hover { background: #f7faff; }.person-row strong { color: #2c3d58; font-size: 12px; }.person-row b { color: #2d568c; font-size: 11px; }.person-row i,.detail-row i { width: max-content; padding: 5px 8px; border-radius: 20px; font-size: 9px; font-style: normal; }.completed { color: #167653; background: #e8f7f1; }.open { color: #9a6720; background: #fff5df; }.contribution { color: #2670d8 !important; }.person-row em { color: #2b65ba; font-size: 9px; font-style: normal; }.empty-state { padding: 45px 20px; color: #929dad; text-align: center; font-size: 11px; }
.modal-backdrop { position: fixed; z-index: 20; inset: 0; display: grid; place-items: center; padding: 28px; background: rgba(22,38,63,.32); }.detail-modal { position: relative; width: min(1120px, 100%); max-height: 86vh; overflow: auto; padding: 26px; }.detail-modal h2 { margin: 6px 0 3px; color: #263a59; font-size: 24px; }.detail-subtitle { color: #8190a5; font-size: 11px; }.close-button { position: absolute; top: 17px; right: 18px; width: 32px; height: 32px; border: 0; border-radius: 9px; color: #6f8098; background: #eef2f7; cursor: pointer; font-size: 20px; }.detail-table { display: grid; min-width: 900px; grid-template-columns: 1.35fr 1.05fr .8fr .85fr .85fr .95fr .72fr; align-items: center; gap: 12px; padding: 12px 13px; }.detail-row { min-height: 60px; border-bottom: 1px solid #edf0f4; color: #5f6d82; font-size: 10px; }.detail-row strong,.detail-row small { display: block; }.detail-row strong { color: #2c3d58; font-size: 11px; }.detail-row small { margin-top: 4px; color: #9aa4b2; font-size: 8px; }
@media (max-width: 760px) { .business-panel > header { align-items: stretch; flex-direction: column; }.modal-backdrop { padding: 10px; }.detail-modal { padding: 20px 14px; } }
</style>
