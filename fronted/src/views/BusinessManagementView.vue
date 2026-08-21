<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { apiFetch } from '@/services/auth'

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

interface BusinessListResponse {
  startDate: string
  endDate: string
  records: BusinessRecord[]
  totalCount: number
  openCount: number
  completedCount: number
  totalAmount: number
  totalContribution: number
}

const filters = [
  { label: '全部业务', value: 'ALL' },
  { label: '进行中', value: 'OPEN' },
  { label: '已完结', value: 'COMPLETED' },
]
const activeFilter = ref('ALL')
const today = new Date().toISOString().slice(0, 10)
const rangeStart = new Date()
rangeStart.setDate(rangeStart.getDate() - 29)
const startDate = ref(rangeStart.toISOString().slice(0, 10))
const endDate = ref(today)
const data = ref<BusinessListResponse>({ startDate: startDate.value, endDate: endDate.value, records: [], totalCount: 0, openCount: 0, completedCount: 0, totalAmount: 0, totalContribution: 0 })
const loading = ref(true)
const changingKey = ref('')
const message = ref('')
const error = ref('')

function formatMoney(value: number) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 2 }).format(value || 0)
}

async function load(status = activeFilter.value) {
  if (startDate.value > endDate.value) {
    error.value = '开始日期不能晚于结束日期'
    return
  }
  activeFilter.value = status
  loading.value = true
  error.value = ''
  try {
    data.value = await apiFetch<BusinessListResponse>(`/api/sales/businesses?status=${status}&startDate=${startDate.value}&endDate=${endDate.value}`)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '业务数据加载失败'
  } finally {
    loading.value = false
  }
}

async function toggleCompletion(record: BusinessRecord) {
  changingKey.value = record.businessKey
  message.value = ''
  error.value = ''
  try {
    await apiFetch(`/api/sales/businesses/${record.businessKey}/completion`, {
      method: 'PATCH',
      body: JSON.stringify({ completed: !record.completed }),
    })
    message.value = record.completed ? '业务已恢复为进行中' : '业务已标记为完结'
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '状态修改失败'
  } finally {
    changingKey.value = ''
  }
}

/** 删除当前业务员录入的业务及其全部历史版本，日报记录不会受影响。 */
async function deleteBusiness(record: BusinessRecord) {
  const confirmed = window.confirm(
    `确认删除“${record.customerName}”这条业务吗？\n该业务的全部历史版本都会删除，日报记录不会删除。`,
  )
  if (!confirmed) return

  changingKey.value = record.businessKey
  message.value = ''
  error.value = ''
  try {
    await apiFetch(`/api/sales/businesses/${encodeURIComponent(record.businessKey)}`, {
      method: 'DELETE',
    })
    message.value = `业务“${record.customerName}”已删除`
    await load()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '业务删除失败'
  } finally {
    changingKey.value = ''
  }
}

onMounted(() => load())
</script>

<template>
  <div>
    <p class="eyebrow">BUSINESS MANAGEMENT</p>
    <h1 class="page-title">业务管理</h1>
    <p class="page-subtitle">按项目创建日期查看自己的业务。这里不能修改业务内容，只能标记业务是否已经完结；每次状态变化都会保留一条新版本。</p>

    <section class="date-filter panel">
      <div><span>BUSINESS PERIOD</span><b>选择业务时间段</b></div>
      <label>开始日期<input v-model="startDate" type="date" :max="endDate" /></label>
      <label>结束日期<input v-model="endDate" type="date" :min="startDate" :max="today" /></label>
      <button type="button" :disabled="loading" @click="load()">{{ loading ? '加载中…' : '查询业务' }}</button>
    </section>

    <section class="summary-grid">
      <article class="panel"><span>累计业务</span><strong>{{ data.totalCount }}</strong><small>全部客户业务</small></article>
      <article class="panel"><span>进行中</span><strong class="blue">{{ data.openCount }}</strong><small>仍需持续推进</small></article>
      <article class="panel"><span>已完结</span><strong class="green">{{ data.completedCount }}</strong><small>历史完成业务</small></article>
      <article class="panel money-card"><div><span>累计业务金额</span><strong>{{ formatMoney(data.totalAmount) }}</strong></div><div><span>累计贡献额</span><strong>{{ formatMoney(data.totalContribution) }}</strong></div></article>
    </section>

    <section class="business-panel panel">
      <header>
        <div class="filter-tabs"><button v-for="filter in filters" :key="filter.value" :class="{ active: activeFilter === filter.value }" @click="load(filter.value)">{{ filter.label }}</button></div>
        <span>{{ loading ? '加载中…' : `${data.startDate} 至 ${data.endDate} · 共 ${data.records.length} 条` }}</span>
      </header>
      <p v-if="message" class="notice success">{{ message }}</p>
      <p v-if="error" class="notice error">{{ error }}</p>

      <div class="table-scroll">
        <div class="business-table table-head"><span>客户名称</span><span>业务内容</span><span>单价</span><span>金额</span><span>贡献额</span><span>预计完成</span><span>当前状态</span><span>操作</span></div>
        <div v-for="record in data.records" :key="record.businessKey" class="business-table business-row">
          <div><strong>{{ record.customerName }}</strong><small>最新版本 v{{ record.versionNo }} · {{ record.reportDate }}</small></div>
          <span>{{ record.businessType || '—' }}</span>
          <span>{{ record.unitPrice || '—' }}</span>
          <span>{{ formatMoney(record.amount) }}</span>
          <span>{{ formatMoney(record.contributionAmount) }}</span>
          <span>{{ record.expectedCompletionDate || '—' }}</span>
          <i :class="record.completed ? 'completed' : 'open'">{{ record.completed ? '已完结' : '进行中' }}</i>
          <div class="action-buttons">
            <button :class="record.completed ? 'reopen-button' : 'complete-button'" :disabled="changingKey === record.businessKey" @click="toggleCompletion(record)">{{ changingKey === record.businessKey ? '处理中' : record.completed ? '恢复进行中' : '标记完结' }}</button>
            <button class="delete-button" :disabled="changingKey === record.businessKey" @click="deleteBusiness(record)">{{ changingKey === record.businessKey ? '处理中' : '删除业务' }}</button>
          </div>
        </div>
      </div>
      <div v-if="!loading && !data.records.length" class="empty-state">当前筛选条件下没有业务记录</div>
    </section>
  </div>
</template>

<style scoped>
.date-filter { display: flex; align-items: end; gap: 12px; margin-top: 22px; padding: 15px 18px; border-top: 3px solid #3c8dbc; }.date-filter > div { min-width: 190px; margin-right: auto; }.date-filter span,.date-filter b { display: block; }.date-filter span { color: #4c7abc; font-size: 9px; font-weight: 800; letter-spacing: .11em; }.date-filter b { margin-top: 5px; color: #30455f; font-size: 15px; }.date-filter label { display: grid; gap: 6px; color: #78879b; font-size: 10px; }.date-filter input { height: 35px; padding: 0 9px; border: 1px solid #d7e0e9; border-radius: 7px; color: #405670; background: #fff; outline: 0; }.date-filter button { height: 35px; padding: 0 14px; border-radius: 7px; color: #fff; background: #2f6db2; cursor: pointer; font-size: 10px; font-weight: 700; }.date-filter button:disabled { cursor: wait; opacity: .6; }
.summary-grid { display: grid; grid-template-columns: .7fr .7fr .7fr 1.5fr; gap: 14px; margin-top: 26px; }.summary-grid article { min-height: 112px; padding: 21px; }.summary-grid span,.summary-grid strong,.summary-grid small { display: block; }.summary-grid span { color: #77849a; font-size: 10px; }.summary-grid strong { margin: 7px 0 4px; color: #293b58; font-size: 25px; }.summary-grid strong.blue { color: #2f6de0; }.summary-grid strong.green { color: #1a9d71; }.summary-grid small { color: #a0a9b7; font-size: 9px; }.money-card { display: grid; grid-template-columns: 1fr 1fr; gap: 18px; background: linear-gradient(120deg,#153966,#2463ae); }.money-card div + div { padding-left: 18px; border-left: 1px solid rgba(255,255,255,.14); }.money-card span { color: #9fbbe0; }.money-card strong { color: white; font-size: 19px; }
.business-panel { margin-top: 16px; padding: 20px; }.business-panel > header { display: flex; align-items: center; justify-content: space-between; padding-bottom: 17px; border-bottom: 1px solid var(--line); }.business-panel > header > span { color: #8d98a9; font-size: 10px; }.filter-tabs { display: flex; gap: 6px; }.filter-tabs button { padding: 8px 13px; border-radius: 8px; color: #718096; background: #f3f6fa; cursor: pointer; font-size: 10px; }.filter-tabs button.active { color: white; background: #2b65ba; }.notice { padding: 10px 13px; border-radius: 8px; font-size: 10px; }.notice.success { color: #167353; background: #e9f8f2; }.notice.error { color: #b54545; background: #fff0f0; }
.table-scroll { overflow-x: auto; }.business-table { display: grid; min-width: 1120px; grid-template-columns: 1.35fr 1fr .85fr .85fr .85fr .85fr .65fr .8fr; align-items: center; gap: 12px; padding: 12px 13px; }.table-head { margin-top: 16px; border-radius: 8px; color: #7a879a; background: #f4f6f9; font-size: 9px; }.business-row { min-height: 68px; border-bottom: 1px solid #edf0f4; color: #5f6d82; font-size: 10px; }.business-row div strong,.business-row div small { display: block; }.business-row div strong { color: #2c3d58; font-size: 11px; }.business-row div small { margin-top: 4px; color: #9aa4b2; font-size: 8px; }.business-row i { justify-self: start; padding: 5px 8px; border-radius: 20px; font-size: 9px; font-style: normal; }.business-row i.open { color: #9a6720; background: #fff5df; }.business-row i.completed { color: #167653; background: #e8f7f1; }.business-row button { min-height: 32px; border-radius: 7px; cursor: pointer; font-size: 9px; }.action-buttons { display: flex; flex-direction: column; gap: 6px; }.action-buttons button { width: 100%; }.complete-button { color: white; background: #2670d8; }.reopen-button { color: #536b8e; background: #e9eef5; }.delete-button { color: #b54545; background: #fff0f0; border: 1px solid #f3caca; }.delete-button:hover { background: #ffe4e4; }.business-row button:disabled { opacity: .58; cursor: wait; }.empty-state { padding: 50px 20px; color: #929dad; text-align: center; font-size: 11px; }
@media (max-width: 1000px) { .date-filter { align-items: stretch; flex-wrap: wrap; }.date-filter > div { width: 100%; }.summary-grid { grid-template-columns: 1fr 1fr; } }
@media (max-width: 620px) { .summary-grid { grid-template-columns: 1fr; }.business-panel { padding: 14px; }.filter-tabs { overflow-x: auto; }.money-card { grid-template-columns: 1fr; }.money-card div + div { padding: 12px 0 0; border-top: 1px solid rgba(255,255,255,.14); border-left: 0; } }
</style>
