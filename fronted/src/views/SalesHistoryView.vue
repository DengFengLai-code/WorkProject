<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { apiFetch } from '@/services/auth'

interface WorkDetail { quantity: number; durationMinutes: number; remark: string }
interface HistorySummary {
  reportDate: string
  phoneCallCount: number
  phoneCallMinutes: number
  wechatContactCount: number
  wechatContactMinutes: number
  customerVisitCount: number
  customerVisitMinutes: number
  leadSearchCount: number
  leadSearchMinutes: number
  combinedRemark: string
  submittedAt: string
}
interface HistoryResult { startDate: string; endDate: string; totalCount: number; reports: HistorySummary[] }
interface Customer { companyName: string; startTime: string; endTime: string; serviceContent: string; serviceResult: string }
interface KeyClientRecord extends Customer { reportDate: string }
interface KeyClientGroup { companyName: string; active: boolean; latestDate: string; records: KeyClientRecord[] }
interface KeyClientHistory { startDate: string; endDate: string; totalCustomers: number; customers: KeyClientGroup[]; inactiveCustomers: KeyClientGroup[] }
interface HistoryDetail {
  reportDate: string
  workStartTime: string
  workEndTime: string
  phoneCalls: WorkDetail
  wechatContacts: WorkDetail
  customerVisits: WorkDetail
  leadSearches: WorkDetail
  strengths: string
  improvements: string
  keyServiceCustomers: Customer[]
  businesses: Array<{ customerName: string; businessType: string; amount: number; contributionAmount: number; expectedCompletionDate: string; completed: boolean; changeType: string }>
}

const now = new Date()
const today = dateValue(now)
const firstDay = new Date(now)
firstDay.setDate(now.getDate() - 29)
const startDate = ref(dateValue(firstDay))
const endDate = ref(today)
const loading = ref(true)
const error = ref('')
const result = ref<HistoryResult>({ startDate: startDate.value, endDate: endDate.value, totalCount: 0, reports: [] })
const keyClientHistory = ref<KeyClientHistory>({ startDate: startDate.value, endDate: endDate.value, totalCustomers: 0, customers: [], inactiveCustomers: [] })
const keyClientHistoryLoading = ref(false)
const keyClientHistoryError = ref('')
const statusBusy = ref('')
const detail = ref<HistoryDetail | null>(null)
const detailLoading = ref(false)
const detailError = ref('')

function dateValue(value: Date) {
  return `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`
}
function displayDate(value: string) {
  if (!value) return '—'
  const [, month, day] = value.split('-')
  return `${Number(month)}月${Number(day)}日`
}
function weekday(value: string) {
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][new Date(`${value}T00:00:00`).getDay()]
}
function duration(value: number) {
  const minutes = Number(value || 0)
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return hours ? `${hours}小时${rest ? `${rest}分钟` : ''}` : `${rest}分钟`
}
function money(value: number) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 2 }).format(Number(value || 0))
}
function changeLabel(value: string) {
  return ({ NEW: '新增', UPDATE: '更新', COMPLETE: '完结', REOPEN: '重新开启' } as Record<string, string>)[value] || value || '进行中'
}

async function loadHistory() {
  if (startDate.value > endDate.value) {
    error.value = '开始日期不能晚于结束日期'
    return
  }
  loading.value = true
  keyClientHistoryLoading.value = true
  error.value = ''
  keyClientHistoryError.value = ''
  try {
    const [history, clients] = await Promise.all([
      apiFetch<HistoryResult>(`/api/sales/reports/history?startDate=${startDate.value}&endDate=${endDate.value}`),
      apiFetch<KeyClientHistory>(`/api/sales/reports/key-client-history?startDate=${startDate.value}&endDate=${endDate.value}&includeInactive=true`),
    ])
    result.value = history
    keyClientHistory.value = clients
  } catch (reason) {
    const message = reason instanceof Error ? reason.message : '历史日报加载失败'
    error.value = message
    keyClientHistoryError.value = message
  } finally {
    loading.value = false
    keyClientHistoryLoading.value = false
  }
}

async function updateCustomerStatus(client: KeyClientGroup, active: boolean) {
  if (statusBusy.value) return
  statusBusy.value = client.companyName
  keyClientHistoryError.value = ''
  try {
    await apiFetch('/api/sales/reports/key-client-status', {
      method: 'POST',
      body: JSON.stringify({ companyName: client.companyName, active }),
    })
    await loadHistory()
  } catch (reason) {
    keyClientHistoryError.value = reason instanceof Error ? reason.message : '客户状态更新失败'
  } finally {
    statusBusy.value = ''
  }
}

async function openDetail(reportDate: string) {
  detail.value = null
  detailError.value = ''
  detailLoading.value = true
  try {
    detail.value = await apiFetch<HistoryDetail>(`/api/sales/reports/history/${reportDate}`)
  } catch (reason) {
    detailError.value = reason instanceof Error ? reason.message : '日报详情加载失败'
  } finally {
    detailLoading.value = false
  }
}
function closeDetail() {
  detail.value = null
  detailError.value = ''
  detailLoading.value = false
}

onMounted(loadHistory)
</script>

<template>
  <div class="history-page">
    <p class="eyebrow">MY REPORT ARCHIVE</p>
    <h1 class="page-title">我的历史日报</h1>
    <p class="page-subtitle">按日期范围查看已提交的历史日报。历史内容只读，不能修改或重新提交。</p>

    <section class="range-panel panel">
      <label>开始日期<input v-model="startDate" type="date" :max="endDate" /></label>
      <span>至</span>
      <label>结束日期<input v-model="endDate" type="date" :min="startDate" :max="today" /></label>
      <button type="button" :disabled="loading" @click="loadHistory">{{ loading ? '查询中…' : '按日期查询' }}</button>
      <p>{{ displayDate(result.startDate) }} 至 {{ displayDate(result.endDate) }} · 共 {{ result.totalCount }} 份日报</p>
    </section>

    <p v-if="error" class="notice error">{{ error }}</p>

    <section class="key-client-history panel">
      <div class="section-head">
        <div><span class="section-kicker">KEY CLIENT FOLLOW-UP</span><h2>重点服务客户跟踪</h2><p>按客户汇总所选日期内的服务记录，展开即可查看每天的沟通内容。</p></div>
        <b>{{ keyClientHistory.totalCustomers }} 个客户</b>
      </div>
      <div v-if="keyClientHistoryLoading" class="empty">正在整理重点客户记录…</div>
      <p v-else-if="keyClientHistoryError" class="notice error">{{ keyClientHistoryError }}</p>
      <div v-else>
        <div v-if="!keyClientHistory.customers.length" class="empty">所选日期内没有正在跟进的重点客户</div>
        <div v-else class="key-client-list">
        <details v-for="client in keyClientHistory.customers" :key="client.companyName" class="key-client-item">
          <summary><strong>{{ client.companyName }}</strong><span>最近记录：{{ displayDate(client.latestDate) }}</span><b>{{ client.records.length }} 次跟进</b><button type="button" class="status-button pause" :disabled="statusBusy === client.companyName" @click.prevent.stop="updateCustomerStatus(client, false)">{{ statusBusy === client.companyName ? '处理中…' : '标记暂缓' }}</button></summary>
          <div class="key-client-records">
            <div v-for="record in client.records" :key="`${client.companyName}-${record.reportDate}-${record.startTime}`" class="key-client-record">
              <div><strong>{{ displayDate(record.reportDate) }}</strong><small>{{ record.startTime || '—' }}{{ record.endTime ? ` - ${record.endTime}` : '' }}</small></div>
              <p><b>服务内容</b>{{ record.serviceContent || '—' }}</p>
              <p><b>服务结果</b>{{ record.serviceResult || '—' }}</p>
            </div>
          </div>
        </details>
        </div>
        <div v-if="keyClientHistory.inactiveCustomers.length" class="inactive-client-section">
          <div class="inactive-client-head"><div><h3>已暂缓跟进</h3><p>这些客户的日报记录仍然保留，恢复后会重新出现在上方名单。</p></div><span>{{ keyClientHistory.inactiveCustomers.length }} 个</span></div>
          <div class="key-client-list">
            <details v-for="client in keyClientHistory.inactiveCustomers" :key="`inactive-${client.companyName}`" class="key-client-item inactive">
              <summary><strong>{{ client.companyName }}</strong><span>最近记录：{{ displayDate(client.latestDate) }}</span><b>{{ client.records.length }} 次历史跟进</b><button type="button" class="status-button restore" :disabled="statusBusy === client.companyName" @click.prevent.stop="updateCustomerStatus(client, true)">{{ statusBusy === client.companyName ? '处理中…' : '恢复跟进' }}</button></summary>
              <div class="key-client-records">
                <div v-for="record in client.records" :key="`${client.companyName}-${record.reportDate}-${record.startTime}`" class="key-client-record">
                  <div><strong>{{ displayDate(record.reportDate) }}</strong><small>{{ record.startTime || '—' }}{{ record.endTime ? ` - ${record.endTime}` : '' }}</small></div>
                  <p><b>服务内容</b>{{ record.serviceContent || '—' }}</p>
                  <p><b>服务结果</b>{{ record.serviceResult || '—' }}</p>
                </div>
              </div>
            </details>
          </div>
        </div>
      </div>
    </section>

    <section class="archive panel">
      <div class="section-head"><div><span class="section-kicker">REPORT ARCHIVE</span><h2>已提交日报</h2></div><b>{{ result.totalCount }} 份</b></div>
      <div class="history-table table-head"><span>日期</span><span>电话沟通</span><span>客户微信沟通</span><span>客户拜访</span><span>查找名单</span><span>备注</span><span>操作</span></div>
      <div v-if="loading" class="empty">正在读取历史日报…</div>
      <div v-else-if="!result.reports.length" class="empty">所选日期内没有已提交的日报</div>
      <template v-else>
        <button v-for="report in result.reports" :key="report.reportDate" type="button" class="history-table history-row" @click="openDetail(report.reportDate)">
          <span class="date-cell"><b>{{ displayDate(report.reportDate) }}</b><small>{{ weekday(report.reportDate) }}</small></span>
          <strong>{{ report.phoneCallCount }}<small>{{ duration(report.phoneCallMinutes) }}</small></strong>
          <strong>{{ report.wechatContactCount }}<small>{{ duration(report.wechatContactMinutes) }}</small></strong>
          <strong>{{ report.customerVisitCount }}<small>{{ duration(report.customerVisitMinutes) }}</small></strong>
          <strong>{{ report.leadSearchCount }}<small>{{ duration(report.leadSearchMinutes) }}</small></strong>
          <span class="remark">{{ report.combinedRemark || '—' }}</span><span class="view">查看详情 →</span>
        </button>
      </template>
    </section>

    <div v-if="detail || detailLoading || detailError" class="modal-mask" @mousedown.self="closeDetail">
      <section class="detail-modal panel">
        <header class="modal-head"><div><p class="eyebrow">READ ONLY REPORT</p><h2>{{ detail ? displayDate(detail.reportDate) : '历史日报详情' }}</h2><p>只读查看，不能修改历史日报内容。</p></div><button type="button" @click="closeDetail">×</button></header>
        <p v-if="detailError" class="notice error">{{ detailError }}</p>
        <div v-else-if="detailLoading" class="empty">正在读取日报详情…</div>
        <template v-else-if="detail">
          <section class="detail-section"><header><h3>今日工作量</h3><span>{{ detail.workStartTime }} - {{ detail.workEndTime }}</span></header><div class="work-table table-head"><span>工作内容</span><span>数量</span><span>时长</span><span>备注</span></div><div v-for="item in [{ label: '电话沟通', value: detail.phoneCalls }, { label: '客户微信沟通', value: detail.wechatContacts }, { label: '客户拜访', value: detail.customerVisits }, { label: '查找名单', value: detail.leadSearches }]" :key="item.label" class="work-table work-row"><strong>{{ item.label }}</strong><b>{{ item.value.quantity }}</b><span>{{ duration(item.value.durationMinutes) }}</span><p>{{ item.value.remark || '—' }}</p></div></section>
          <section class="detail-section"><header><h3>重点服务客户</h3><span>{{ detail.keyServiceCustomers.length }} 个</span></header><template v-if="detail.keyServiceCustomers.length"><div class="customer-table-wrap"><div class="customer-table table-head"><span>企业名称</span><span>开始</span><span>结束</span><span>服务内容</span><span>服务结果</span></div><div v-for="(customer,index) in detail.keyServiceCustomers" :key="`${customer.companyName}-${index}`" class="customer-table customer-row"><strong>{{ customer.companyName }}</strong><span>{{ customer.startTime || '—' }}</span><span>{{ customer.endTime || '—' }}</span><p>{{ customer.serviceContent || '—' }}</p><p>{{ customer.serviceResult || '—' }}</p></div></div></template><p v-else class="section-empty">当天未填写重点服务客户</p></section>
          <section class="detail-section"><header><h3>今日自我评价</h3></header><div class="self-review"><div><b>优秀的地方</b><p>{{ detail.strengths || '—' }}</p></div><div><b>需要改进的地方</b><p>{{ detail.improvements || '—' }}</p></div></div></section>
          <section class="detail-section"><header><h3>当日业务记录</h3><span>{{ detail.businesses.length }} 条</span></header><template v-if="detail.businesses.length"><div class="business-table table-head"><span>客户名称</span><span>所做业务</span><span>金额</span><span>贡献额</span><span>状态</span></div><div v-for="(business,index) in detail.businesses" :key="`${business.customerName}-${index}`" class="business-table business-row"><strong>{{ business.customerName }}</strong><span>{{ business.businessType }}</span><b>{{ money(business.amount) }}</b><b class="contribution">{{ money(business.contributionAmount) }}</b><em :class="business.completed ? 'done' : 'ongoing'">{{ business.completed ? '已完成' : changeLabel(business.changeType) }}</em></div></template><p v-else class="section-empty">当天没有新增或更新业务记录</p></section>
        </template>
      </section>
    </div>
  </div>
</template>

<style scoped>
.history-page{max-width:1400px}.range-panel{display:flex;align-items:flex-end;gap:12px;margin-top:24px;padding:18px;border-top:3px solid #3c8dbc}.range-panel label{display:grid;gap:6px;color:#71829a;font-size:11px}.range-panel input{height:38px;padding:0 10px;border:1px solid #d6e1ed;border-radius:7px;color:#365271;background:#fff;outline:0}.range-panel>span{padding-bottom:11px;color:#9aa8b8;font-size:11px}.range-panel button{height:38px;padding:0 16px;border:0;border-radius:7px;color:#fff;background:#326aaf;cursor:pointer;font-size:11px;font-weight:700}.range-panel button:disabled{cursor:wait;opacity:.65}.range-panel>p{margin:0 0 11px auto;color:#8291a4;font-size:11px}.section-head{display:flex;align-items:center;justify-content:space-between;padding-bottom:16px;border-bottom:1px solid #e7edf3}.section-head h2{margin:5px 0 0;color:#2b405c;font-size:20px}.section-head p{margin:7px 0 0;color:#8b99aa;font-size:11px}.section-head>b{padding:9px 12px;border-radius:9px;color:#2e67b2;background:#edf4ff;font-size:12px}.section-kicker{color:#4277bd;font-size:10px;font-weight:800;letter-spacing:.12em}.key-client-history,.archive{margin-top:18px;padding:22px}.key-client-list{display:grid;gap:10px;margin-top:18px}.key-client-item{overflow:hidden;border:1px solid #e1e9f2;border-radius:11px;background:#fbfdff}.key-client-item summary{display:flex;align-items:center;gap:13px;padding:15px 17px;color:#60738c;cursor:pointer;list-style:none}.key-client-item summary::-webkit-details-marker{display:none}.key-client-item summary::before{content:'+';display:grid;width:24px;height:24px;place-items:center;border-radius:7px;color:#2d6ab1;background:#e9f2ff;font-size:17px;font-weight:700}.key-client-item[open] summary::before{content:'−'}.key-client-item summary strong{flex:1;color:#2b4665;font-size:13px}.key-client-item summary span{font-size:11px}.key-client-item summary>b{padding:5px 10px;border-radius:20px;color:#2d6ab1;background:#e9f2ff;font-size:10px}.key-client-records{padding:0 17px 12px;border-top:1px solid #edf2f7}.key-client-record{display:grid;grid-template-columns:140px 1fr 1fr;gap:18px;align-items:start;padding:14px 0;border-bottom:1px solid #edf2f7}.key-client-record:last-child{border-bottom:0}.key-client-record>div strong,.key-client-record>div small{display:block}.key-client-record>div strong{color:#334c68;font-size:12px}.key-client-record>div small{margin-top:4px;color:#8b99aa;font-size:10px}.key-client-record p{margin:0;color:#5b6c81;font-size:11px;line-height:1.65}.key-client-record p b{display:block;margin-bottom:3px;color:#8795a7;font-size:10px}.history-table{display:grid;min-width:980px;grid-template-columns:.8fr .62fr .78fr .62fr .62fr 2.2fr .7fr;align-items:center;gap:12px;padding:12px 15px}.table-head{margin-top:18px;border-radius:8px;color:#7f8da2;background:#f3f6fa;font-size:10px}.history-row{width:100%;min-height:70px;border:0;border-bottom:1px solid #edf0f4;color:inherit;background:transparent;text-align:left;cursor:pointer}.history-row:hover{background:#f8fbff}.history-row>strong{color:#275a9f;font-size:16px;text-align:center}.history-row>strong small{display:block;margin-top:4px;color:#8b99aa;font-size:10px;font-weight:400}.date-cell b,.date-cell small{display:block}.date-cell b{color:#34455e;font-size:13px}.date-cell small{margin-top:4px;color:#9aa5b4;font-size:10px}.history-row .remark{overflow:hidden;color:#59677d;font-size:11px;line-height:1.6;text-overflow:ellipsis;white-space:nowrap}.history-row .view{color:#2868b4;font-size:11px;font-weight:700}.empty{padding:60px 20px;color:#8b98aa;text-align:center}.notice{padding:12px 14px;border-radius:8px}.notice.error{margin-top:16px;color:#b13e4b;background:#fff0f1}.modal-mask{position:fixed;z-index:60;inset:0;display:grid;place-items:center;padding:24px;background:rgba(11,27,51,.48);backdrop-filter:blur(4px)}.detail-modal{width:min(1120px,100%);max-height:calc(100vh - 48px);overflow:auto;padding:24px;box-shadow:0 30px 70px rgba(4,18,40,.25)}.modal-head{display:flex;align-items:flex-start;justify-content:space-between;gap:20px;padding-bottom:19px;border-bottom:1px solid #e8edf4}.modal-head h2{margin:4px 0;color:#273850;font-size:21px}.modal-head p{margin:0;color:#929ead;font-size:11px}.modal-head>button{display:grid;width:35px;height:35px;place-items:center;border:0;border-radius:9px;color:#6f7f95;background:#f0f3f7;cursor:pointer;font-size:20px}.detail-section{margin-top:23px}.detail-section>header{display:flex;align-items:center;justify-content:space-between;margin-bottom:10px}.detail-section h3{margin:0;color:#2d425e;font-size:16px}.detail-section>header span{color:#8795a7;font-size:11px}.work-table{display:grid;grid-template-columns:1.5fr .65fr .85fr 3fr;align-items:center;gap:12px;padding:12px 14px}.work-row{min-height:52px;border-bottom:1px solid #edf0f4}.work-row strong{color:#2d4565;font-size:13px}.work-row b{color:#2867b4;font-size:14px}.work-row p{margin:0;color:#68788e;font-size:11px}.customer-table{display:grid;grid-template-columns:1.3fr .65fr .65fr 1.7fr 1.7fr;align-items:center;gap:12px;padding:12px 14px}.customer-row{border-bottom:1px solid #edf0f4}.customer-row strong{color:#2d4565;font-size:11px}.customer-row span,.customer-row p{margin:0;color:#68788e;font-size:11px;line-height:1.5}.self-review{display:grid;grid-template-columns:1fr 1fr;gap:14px}.self-review>div{padding:15px;border-left:3px solid #3c91c9;background:#f4f8fc}.self-review>div+div{border-left-color:#f1a43b}.self-review b{color:#2f537c;font-size:12px}.self-review p{margin:9px 0 0;color:#62748a;font-size:11px;line-height:1.7}.business-table{display:grid;grid-template-columns:1.3fr 1.2fr .9fr .9fr .8fr;align-items:center;gap:12px;padding:12px 14px}.business-row{border-bottom:1px solid #edf0f4}.business-row strong,.business-row span,.business-row b{font-size:11px}.business-row strong{color:#2d4565}.business-row span{color:#63758b}.business-row b{color:#2867b4}.business-row em{justify-self:start;padding:4px 8px;border-radius:12px;font-size:10px;font-style:normal}.business-row em.done{color:#19734d;background:#e7f7ef}.business-row em.ongoing{color:#a66a12;background:#fff5df}.section-empty{padding:20px;color:#9aa6b5;font-size:11px;text-align:center}@media(max-width:900px){.range-panel{align-items:stretch;flex-direction:column}.range-panel>span{padding:0;text-align:center}.range-panel>p{margin:0}.key-client-history,.archive{overflow:auto}.self-review{grid-template-columns:1fr}.detail-modal{max-height:calc(100vh - 20px);padding:17px}.key-client-record{grid-template-columns:1fr}.key-client-item summary{align-items:flex-start;flex-wrap:wrap}.key-client-item summary strong{min-width:100%}}
.status-button{border:0;border-radius:7px;padding:7px 10px;font-size:10px;font-weight:700;cursor:pointer}.status-button:disabled{cursor:wait;opacity:.6}.status-button.pause{color:#9c6612;background:#fff3db}.status-button.pause:hover{background:#ffe8b7}.status-button.restore{color:#247252;background:#e7f7ef}.status-button.restore:hover{background:#cef0df}
.inactive-client-section{margin-top:24px;padding-top:20px;border-top:1px dashed #dbe4ee}.inactive-client-head{display:flex;align-items:center;justify-content:space-between;gap:16px}.inactive-client-head h3{margin:0;color:#53657b;font-size:15px}.inactive-client-head p{margin:6px 0 0;color:#91a0b1;font-size:11px}.inactive-client-head>span{padding:7px 10px;border-radius:14px;color:#75869a;background:#f0f3f6;font-size:10px}.key-client-item.inactive{background:#fafbfc;border-color:#e5e9ee}.key-client-item.inactive summary strong{color:#667588}.key-client-item.inactive summary>b{color:#788898;background:#eef1f4}
</style>
