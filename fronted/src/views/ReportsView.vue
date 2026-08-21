<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { apiFetch, getSession } from '@/services/auth'

type ReportRole = 'ALL' | 'SALESPERSON' | 'MANAGER'
type EvaluationRating = 'EXCELLENT' | 'QUALIFIED' | 'UNQUALIFIED'
type EvaluationActorRole = 'MANAGER' | 'GENERAL_MANAGER'

interface ReportSummary {
  userId: number
  displayName: string
  role: Exclude<ReportRole, 'ALL'>
  roleName: string
  departmentId: number | null
  departmentName: string
  reportDate: string
  submitted: boolean
  status: string
  submittedAt: string | null
  phoneCallCount: number
  phoneCallMinutes: number
  wechatContactCount: number
  wechatContactMinutes: number
  customerVisitCount: number
  customerVisitMinutes: number
  leadSearchCount: number | null
  leadSearchMinutes: number | null
  combinedRemark: string
  evaluationRating: EvaluationRating | null
  evaluatedAt: string | null
  evaluationEvaluatorId: number | null
  evaluationEvaluatorName: string | null
  evaluationEvaluatorRole: EvaluationActorRole | null
}

interface ReportListResult {
  selectedDate: string
  role: ReportRole
  totalCount: number
  submittedCount: number
  reports: ReportSummary[]
}

interface HistoryDay {
  reportDate: string
  submitted: boolean
  phoneCallCount: number
  wechatContactCount: number
  customerVisitCount: number
  leadSearchCount: number | null
  combinedRemark: string
}

interface ReportHistory {
  userId: number
  displayName: string
  role: Exclude<ReportRole, 'ALL'>
  roleName: string
  startDate: string
  endDate: string
  days: HistoryDay[]
}

interface KeyServiceCustomer {
  companyName: string
  startTime: string
  endTime: string
  serviceContent: string
  serviceResult: string
}

interface KeyClientResult {
  userId: number
  displayName: string
  role: Exclude<ReportRole, 'ALL'>
  roleName: string
  reportDate: string
  submitted: boolean
  customers: KeyServiceCustomer[]
}

interface WorkDetail { quantity: number; durationMinutes: number; remark: string }
interface DailyDetail {
  userId: number
  displayName: string
  role: Exclude<ReportRole, 'ALL'>
  roleName: string
  reportDate: string
  submitted: boolean
  evaluationRating: EvaluationRating | null
  evaluationEvaluatorId: number | null
  evaluationEvaluatorName: string | null
  evaluationEvaluatorRole: EvaluationActorRole | null
  evaluatedAt: string | null
  workStartTime: string
  workEndTime: string
  phoneCalls: WorkDetail
  wechatContacts: WorkDetail
  customerVisits: WorkDetail
  leadSearches: WorkDetail
  keyServiceCustomers: KeyServiceCustomer[]
  strengths: string
  improvements: string
  businesses: Array<{ businessKey: string; versionNo: number; customerName: string; businessType: string; unitPrice: string; amount: number; contributionAmount: number; expectedCompletionDate: string; completed: boolean }>
}

interface AiAnalysisResult {
  content: string
  model: string
}

const now = new Date()
const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
const tabs: Array<{ label: string; value: ReportRole }> = [
  { label: '全部日报', value: 'ALL' },
  { label: '业务员日报', value: 'SALESPERSON' },
  { label: '经理日报', value: 'MANAGER' },
]

const session = getSession()!
const isDepartmentManager = session.role === 'MANAGER'
const canEvaluate = session.role === 'GENERAL_MANAGER' || session.role === 'MANAGER'
const canRunAi = session.role === 'GENERAL_MANAGER'
const reportsApiBase = isDepartmentManager ? '/api/manager/department-reports' : '/api/general-manager/reports'
const visibleTabs = computed(() => isDepartmentManager ? tabs.filter((tab) => tab.value === 'SALESPERSON') : tabs)

const roleFilter = ref<ReportRole>('SALESPERSON')
const selectedDate = ref(today)
const draftDate = ref(today)
const showDateFilter = ref(false)
const keyword = ref('')
const loading = ref(true)
const errorMessage = ref('')
const listResult = ref<ReportListResult>({ selectedDate: today, role: 'SALESPERSON', totalCount: 0, submittedCount: 0, reports: [] })
const history = ref<ReportHistory | null>(null)
const historyLoading = ref(false)
const historyError = ref('')
const historyStartDate = ref(today)
const historyEndDate = ref(today)
const keyClients = ref<KeyClientResult | null>(null)
const keyClientsLoading = ref(false)
const keyClientsError = ref('')
const dailyDetail = ref<DailyDetail | null>(null)
const dailyDetailLoading = ref(false)
const dailyDetailError = ref('')
const detailReport = ref<ReportSummary | null>(null)
const overallAnalysis = ref('')
const overallAnalysisLoading = ref(false)
const overallAnalysisError = ref('')
const individualAnalysis = ref('')
const individualAnalysisLoading = ref(false)
const individualAnalysisError = ref('')
const evaluationSaving = ref<number | null>(null)
const evaluationError = ref('')
const evaluationOptions: Array<{ value: EvaluationRating; label: string }> = [
  { value: 'EXCELLENT', label: '优秀' },
  { value: 'QUALIFIED', label: '合格' },
  { value: 'UNQUALIFIED', label: '不合格' },
]

const filteredReports = computed(() => {
  const value = keyword.value.trim().toLowerCase()
  if (!value) return listResult.value.reports
  return listResult.value.reports.filter((report) =>
    report.displayName.toLowerCase().includes(value) || report.roleName.includes(value),
  )
})

const reportGroups = computed(() => {
  const groups = new Map<string, { key: string; name: string; reports: ReportSummary[] }>()
  for (const report of filteredReports.value) {
    const key = report.departmentId === null ? 'unassigned' : String(report.departmentId)
    const name = report.departmentName || '未分配部门'
    const group = groups.get(key) || { key, name, reports: [] }
    group.reports.push(report)
    groups.set(key, group)
  }
  return [...groups.values()].sort((left, right) => {
    if (left.key === 'unassigned') return 1
    if (right.key === 'unassigned') return -1
    return left.name.localeCompare(right.name, 'zh-CN')
  })
})

function displayDate(value: string) {
  const [, month, day] = value.split('-')
  return `${Number(month)}月${Number(day)}日`
}

function weekday(value: string) {
  const labels = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
  return labels[new Date(`${value}T00:00:00`).getDay()]
}

function formatDuration(minutes: number | null | undefined) {
  if (typeof minutes !== 'number') return '—'
  if (minutes < 60) return `${minutes} 分钟`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
}

function formatMoney(value: number | null | undefined) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 2 }).format(Number(value || 0))
}

function evaluationLabel(value: EvaluationRating | null | undefined) {
  return evaluationOptions.find((option) => option.value === value)?.label || '待评价'
}

function evaluationSource(role: EvaluationActorRole | null | undefined) {
  if (role === 'GENERAL_MANAGER') return '总经理评'
  if (role === 'MANAGER') return '经理评'
  return ''
}

function isEvaluationLocked(detail: DailyDetail) {
  return isDepartmentManager && detail.evaluationEvaluatorRole === 'GENERAL_MANAGER'
}

function serviceDuration(startTime: string, endTime: string) {
  if (!startTime || !endTime) return '—'
  const [startHour = 0, startMinute = 0] = startTime.split(':').map(Number)
  const [endHour = 0, endMinute = 0] = endTime.split(':').map(Number)
  return formatDuration(endHour * 60 + endMinute - startHour * 60 - startMinute)
}

async function loadReports() {
  loading.value = true
  errorMessage.value = ''
  showDateFilter.value = false
  try {
    const result = await apiFetch<ReportListResult>(
      `${reportsApiBase}?date=${selectedDate.value}&role=${roleFilter.value}`,
    )
    result.reports = await Promise.all(result.reports.map(hydrateReportSummary))
    listResult.value = result
    if (canRunAi && roleFilter.value === 'SALESPERSON') void loadOverallAnalysis()
    else {
      overallAnalysis.value = ''
      overallAnalysisError.value = ''
    }
  } catch (reason) {
    errorMessage.value = reason instanceof Error ? reason.message : '日报加载失败'
  } finally {
    loading.value = false
  }
}

async function loadOverallAnalysis() {
  overallAnalysisLoading.value = true
  overallAnalysisError.value = ''
  try {
    const result = await apiFetch<AiAnalysisResult>(
      `/api/general-manager/ai-analysis/overall?date=${selectedDate.value}`,
    )
    overallAnalysis.value = result.content
  } catch (reason) {
    overallAnalysisError.value = reason instanceof Error ? reason.message : 'AI 总体分析生成失败'
  } finally {
    overallAnalysisLoading.value = false
  }
}

async function hydrateReportSummary(report: ReportSummary): Promise<ReportSummary> {
  if (!report.submitted || typeof report.phoneCallCount === 'number') return report
  try {
    const detail = await apiFetch<ReportHistory>(
      `${reportsApiBase}/${report.userId}/history?endDate=${selectedDate.value}`,
    )
    const selectedDay = detail.days.find((day) => day.reportDate === selectedDate.value)
    if (!selectedDay?.submitted) return report
    return {
      ...report,
      phoneCallCount: selectedDay.phoneCallCount,
      phoneCallMinutes: report.phoneCallMinutes,
      wechatContactCount: selectedDay.wechatContactCount,
      wechatContactMinutes: report.wechatContactMinutes,
      customerVisitCount: selectedDay.customerVisitCount,
      customerVisitMinutes: report.customerVisitMinutes,
      leadSearchCount: selectedDay.leadSearchCount,
      leadSearchMinutes: report.leadSearchMinutes,
      combinedRemark: selectedDay.combinedRemark,
    }
  } catch {
    return report
  }
}

function selectRole(role: ReportRole) {
  roleFilter.value = role
  loadReports()
}

function applyDateFilter() {
  selectedDate.value = draftDate.value
  loadReports()
}

function offsetDate(value: string, days: number) {
  const date = new Date(`${value}T00:00:00`)
  date.setDate(date.getDate() + days)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

async function openHistory(report: ReportSummary) {
  keyClients.value = null
  historyLoading.value = true
  historyError.value = ''
  individualAnalysis.value = ''
  individualAnalysisError.value = ''
  historyEndDate.value = selectedDate.value
  historyStartDate.value = offsetDate(selectedDate.value, -4)
  history.value = {
    userId: report.userId,
    displayName: report.displayName,
    role: report.role,
    roleName: report.roleName,
    startDate: historyStartDate.value,
    endDate: historyEndDate.value,
    days: [],
  }
  await loadHistoryRange()
  if (canRunAi) void loadIndividualAnalysis(report.userId)
}

async function loadHistoryRange() {
  if (!history.value) return
  if (historyStartDate.value > historyEndDate.value) {
    historyError.value = '开始日期不能晚于结束日期'
    return
  }
  historyLoading.value = true
  historyError.value = ''
  try {
    history.value = await apiFetch<ReportHistory>(
      `${reportsApiBase}/${history.value.userId}/history?startDate=${historyStartDate.value}&endDate=${historyEndDate.value}`,
    )
  } catch (reason) {
    historyError.value = reason instanceof Error ? reason.message : '历史日报加载失败'
  } finally {
    historyLoading.value = false
  }
}

async function loadIndividualAnalysis(userId: number) {
  individualAnalysisLoading.value = true
  individualAnalysisError.value = ''
  try {
    const result = await apiFetch<AiAnalysisResult>(
      `/api/general-manager/ai-analysis/individual/${userId}?startDate=${historyStartDate.value}&endDate=${historyEndDate.value}`,
    )
    individualAnalysis.value = result.content
  } catch (reason) {
    individualAnalysisError.value = reason instanceof Error ? reason.message : 'AI 个人分析生成失败'
  } finally {
    individualAnalysisLoading.value = false
  }
}

async function applyHistoryRange() {
  await loadHistoryRange()
  if (canRunAi && history.value) await loadIndividualAnalysis(history.value.userId)
}

async function setEvaluation(report: ReportSummary, rating: EvaluationRating) {
  if (evaluationSaving.value === report.userId) return
  evaluationSaving.value = report.userId
  evaluationError.value = ''
  try {
    const result = await apiFetch<{
      rating: EvaluationRating
      evaluatorId: number
      evaluatorName: string
      evaluatorRole: EvaluationActorRole
    }>(`${reportsApiBase}/${report.userId}/evaluation?date=${selectedDate.value}`, {
      method: 'PUT',
      body: JSON.stringify({ rating }),
    })
    report.evaluationRating = result.rating
    report.evaluatedAt = new Date().toISOString()
    report.evaluationEvaluatorId = result.evaluatorId
    report.evaluationEvaluatorName = result.evaluatorName
    report.evaluationEvaluatorRole = result.evaluatorRole
    if (detailReport.value?.userId === report.userId && dailyDetail.value) {
      dailyDetail.value.evaluationRating = result.rating
      dailyDetail.value.evaluationEvaluatorId = result.evaluatorId
      dailyDetail.value.evaluationEvaluatorName = result.evaluatorName
      dailyDetail.value.evaluationEvaluatorRole = result.evaluatorRole
      dailyDetail.value.evaluatedAt = new Date().toISOString()
    }
  } catch (reason) {
    evaluationError.value = reason instanceof Error ? reason.message : '员工评价保存失败'
  } finally {
    evaluationSaving.value = null
  }
}

async function openKeyClients(report: ReportSummary) {
  history.value = null
  keyClients.value = null
  detailReport.value = report
  dailyDetailLoading.value = true
  dailyDetail.value = null
  dailyDetailError.value = ''
  try {
    dailyDetail.value = await apiFetch<DailyDetail>(
      `${reportsApiBase}/${report.userId}/daily-detail?date=${selectedDate.value}`,
    )
  } catch (reason) {
    dailyDetailError.value = reason instanceof Error ? reason.message : '当日完整日报加载失败'
  } finally {
    dailyDetailLoading.value = false
  }
}

function closeHistory() {
  history.value = null
  historyError.value = ''
  individualAnalysis.value = ''
  individualAnalysisError.value = ''
}

function closeKeyClients() {
  keyClients.value = null
  dailyDetail.value = null
  dailyDetailLoading.value = false
  dailyDetailError.value = ''
  detailReport.value = null
}

function handleEscape(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    closeHistory()
    closeKeyClients()
  }
}

onMounted(() => {
  loadReports()
  window.addEventListener('keydown', handleEscape)
})
onUnmounted(() => window.removeEventListener('keydown', handleEscape))
</script>

<template>
  <div>
    <p class="eyebrow">REPORT CENTER</p>
    <h1 class="page-title">{{ isDepartmentManager ? '查看部门日报' : '查看日报' }}</h1>
    <p class="page-subtitle">{{ isDepartmentManager ? '查看所属部门员工日报并完成当日评价。' : '按部门查看每个人的工作数量、合并备注、提交情况和评价结果。' }}</p>

    <section class="toolbar panel">
      <div class="filter-tabs">
        <button v-for="tab in visibleTabs" :key="tab.value" :class="{ active: roleFilter === tab.value }" @click="selectRole(tab.value)">{{ tab.label }}</button>

      </div>
      <div class="toolbar-actions">
        <label class="search-box"><span>查</span><input v-model="keyword" placeholder="搜索人员姓名" /></label>
        <div class="date-filter-wrap">
          <button class="date-filter-button" :class="{ active: showDateFilter }" @click="showDateFilter = !showDateFilter">
            <span>筛</span><b>{{ displayDate(selectedDate) }}</b><i>⌄</i>
          </button>
          <div v-if="showDateFilter" class="date-popover">
            <label>展示日期<input v-model="draftDate" type="date" :max="today" /></label>
            <button @click="applyDateFilter">按此日期查看</button>
          </div>
        </div>
      </div>
    </section>

    <section class="report-overview panel">
      <header class="overview-head">
        <div><span>{{ displayDate(selectedDate) }} · {{ weekday(selectedDate) }}</span><h2>{{ roleFilter === 'SALESPERSON' ? '业务员日报' : roleFilter === 'MANAGER' ? '经理日报' : '全部日报' }}</h2><p>点击人员查看当天完整日报；右侧按钮可按日期范围查看历史日报</p></div>
        <div class="overview-count"><strong>{{ listResult.submittedCount }}</strong><span>/ {{ listResult.totalCount }} 人已提交</span></div>
      </header>

      <p v-if="errorMessage" class="notice error">{{ errorMessage }}</p>
      <p v-if="evaluationError" class="notice error">{{ evaluationError }}</p>
      <div class="department-groups">
        <section v-for="group in reportGroups" :key="group.key" class="department-report-group">
          <header class="department-group-head">
            <div><i>部</i><span><b>{{ group.name }}</b><small>部门日报</small></span></div>
            <p><strong>{{ group.reports.filter((report) => report.submitted).length }}</strong> / {{ group.reports.length }} 人已提交</p>
          </header>
          <div class="report-table-wrap">
            <div class="report-table table-head"><span>业务员</span><span>电话沟通</span><span>时长</span><span>客户微信沟通</span><span>时长</span><span>客户拜访</span><span>时长</span><span>查找名单</span><span>时长</span><span>备注</span><span>提交状态</span><span>操作</span></div>
            <div v-for="report in group.reports" :key="`${report.role}-${report.userId}`" class="report-table report-row" role="button" tabindex="0" @click="openKeyClients(report)" @keydown.enter="openKeyClients(report)" @keydown.space.prevent="openKeyClients(report)">
              <span class="person-cell"><i>{{ report.displayName.slice(0, 1) }}</i><span><b>{{ report.displayName }}</b><small>{{ report.roleName }}</small><em :class="['person-evaluation', (report.evaluationRating || 'unset').toLowerCase()]">{{ evaluationLabel(report.evaluationRating) }}<small v-if="report.evaluationEvaluatorRole"> · {{ evaluationSource(report.evaluationEvaluatorRole) }}</small></em></span></span>
              <strong>{{ report.submitted ? (report.phoneCallCount ?? '—') : '—' }}</strong>
              <span class="duration-cell">{{ report.submitted ? formatDuration(report.phoneCallMinutes) : '—' }}</span>
              <strong>{{ report.submitted ? (report.wechatContactCount ?? '—') : '—' }}</strong>
              <span class="duration-cell">{{ report.submitted ? formatDuration(report.wechatContactMinutes) : '—' }}</span>
              <strong>{{ report.submitted ? (report.customerVisitCount ?? '—') : '—' }}</strong>
              <span class="duration-cell">{{ report.submitted ? formatDuration(report.customerVisitMinutes) : '—' }}</span>
              <strong>{{ report.submitted && report.leadSearchCount !== null ? report.leadSearchCount : '—' }}</strong>
              <span class="duration-cell">{{ report.submitted && report.leadSearchMinutes !== null ? formatDuration(report.leadSearchMinutes) : '—' }}</span>
              <span class="remark-cell">{{ report.submitted ? (report.combinedRemark || '—') : '当日未提交日报' }}</span>
              <span><em :class="report.submitted ? 'submitted' : 'missing'">{{ report.submitted ? '已提交' : '未提交' }}</em></span>
              <button type="button" class="view-action" @click.stop="openHistory(report)">查看历史日报 →</button>
            </div>
          </div>
        </section>
      </div>

      <div v-if="loading" class="empty-state">正在加载日报…</div>
      <div v-else-if="!filteredReports.length" class="empty-state">当前日期和筛选条件下没有人员</div>
    </section>

    <section v-if="canRunAi && roleFilter === 'SALESPERSON'" class="ai-analysis panel">
      <header class="ai-analysis-head">
        <div><span>AI PERFORMANCE ANALYSIS</span><h2>AI 业绩分析</h2><p>基于当前筛选日期所有业务员的日报数据，实时生成整体评价与建议。</p></div>
        <button type="button" :disabled="overallAnalysisLoading" @click="loadOverallAnalysis">{{ overallAnalysisLoading ? '正在分析…' : '重新生成分析' }}</button>
      </header>
      <div v-if="overallAnalysisLoading" class="ai-loading">正在汇总数据并生成 AI 总体评价…</div>
      <p v-else-if="overallAnalysisError" class="notice error">{{ overallAnalysisError }}</p>
      <p v-else-if="overallAnalysis" class="ai-content">{{ overallAnalysis }}</p>
      <p v-else class="ai-empty">等待生成当前业务员整体评价</p>
    </section>

    <div v-if="history" class="modal-mask" @mousedown.self="closeHistory">
      <section class="history-modal panel" role="dialog" aria-modal="true" :aria-label="`${history.displayName}历史日报`">
        <header class="modal-head">
          <div class="modal-person"><span>{{ history.displayName.slice(0, 1) }}</span><div><small>{{ history.roleName }} · 历史日报</small><h2>{{ history.displayName }}</h2><p>{{ displayDate(history.startDate) }} 至 {{ displayDate(history.endDate) }}，按日期从近到远排列</p></div></div>
          <button aria-label="关闭" @click="closeHistory">×</button>
        </header>

        <div class="history-range-filter">
          <label>开始日期<input v-model="historyStartDate" type="date" :max="historyEndDate" /></label>
          <span>至</span>
          <label>结束日期<input v-model="historyEndDate" type="date" :min="historyStartDate" :max="today" /></label>
          <button type="button" :disabled="historyLoading || individualAnalysisLoading" @click="applyHistoryRange">{{ historyLoading || individualAnalysisLoading ? '加载中…' : (canRunAi ? '按日期查看并分析' : '按日期查看') }}</button>
        </div>

        <p v-if="historyError" class="notice error">{{ historyError }}</p>
        <div v-if="historyLoading" class="history-loading">正在整理历史日报…</div>
        <div v-else class="history-table-wrap">
          <div class="history-table history-head" :class="{ manager: history.role === 'MANAGER' }">
            <span>日期</span><span>电话沟通</span><span>客户微信沟通</span><span>客户拜访</span><span v-if="history.role === 'SALESPERSON'">查找名单</span><span>备注</span>
          </div>
          <div v-for="day in history.days" :key="day.reportDate" class="history-table history-row" :class="[{ manager: history.role === 'MANAGER' }, { empty: !day.submitted }]">
            <div class="history-date"><strong>{{ displayDate(day.reportDate) }}</strong><small>{{ weekday(day.reportDate) }}</small></div>
            <strong>{{ day.submitted ? day.phoneCallCount : '—' }}</strong>
            <strong>{{ day.submitted ? day.wechatContactCount : '—' }}</strong>
            <strong>{{ day.submitted ? day.customerVisitCount : '—' }}</strong>
            <strong v-if="history.role === 'SALESPERSON'">{{ day.submitted ? day.leadSearchCount : '—' }}</strong>
            <p>{{ day.submitted ? (day.combinedRemark || '—') : '当日未提交日报' }}</p>
          </div>
        </div>
        <section v-if="canRunAi" class="ai-analysis individual-ai-analysis">
          <header class="ai-analysis-head">
            <div><span>AI INDIVIDUAL ANALYSIS</span><h2>AI 个人区间分析</h2><p>依据该人员 {{ displayDate(history.startDate) }} 至 {{ displayDate(history.endDate) }} 日报的数量、时长、备注与提交情况生成。</p></div>
            <button type="button" :disabled="individualAnalysisLoading" @click="loadIndividualAnalysis(history.userId)">{{ individualAnalysisLoading ? '正在分析…' : '重新生成分析' }}</button>
          </header>
          <div v-if="individualAnalysisLoading" class="ai-loading">正在生成个人区间表现分析…</div>
          <p v-else-if="individualAnalysisError" class="notice error">{{ individualAnalysisError }}</p>
          <p v-else-if="individualAnalysis" class="ai-content">{{ individualAnalysis }}</p>
          <p v-else class="ai-empty">等待生成个人区间评价</p>
        </section>

      </section>
    </div>

    <div v-if="dailyDetail || dailyDetailLoading" class="modal-mask" @mousedown.self="closeKeyClients">
      <section class="daily-detail-modal panel" role="dialog" aria-modal="true">
        <header class="modal-head">
          <div class="modal-person"><span>{{ dailyDetail?.displayName?.slice(0, 1) || '报' }}</span><div><small>{{ dailyDetail?.roleName || '业务员' }} · 当日完整日报</small><h2>{{ dailyDetail?.displayName || '正在加载' }}</h2><p>{{ dailyDetail ? displayDate(dailyDetail.reportDate) : '' }} · 包含工作量、重点服务客户、业务和自我评价</p></div></div>
          <div v-if="dailyDetail && canEvaluate" class="detail-evaluation-card" @click.stop>
            <span>{{ isDepartmentManager ? '经理今日评价' : '员工今日评价' }}</span>
            <small v-if="dailyDetail.evaluationEvaluatorRole" class="evaluation-source">当前由 {{ dailyDetail.evaluationEvaluatorName || evaluationSource(dailyDetail.evaluationEvaluatorRole) }}（{{ evaluationSource(dailyDetail.evaluationEvaluatorRole) }}）完成</small>
            <div class="detail-evaluation">
              <button v-for="option in evaluationOptions" :key="option.value" type="button" :class="['evaluation-badge', option.value.toLowerCase(), { active: dailyDetail.evaluationRating === option.value }]" :disabled="evaluationSaving === dailyDetail.userId || !detailReport || isEvaluationLocked(dailyDetail)" @click="setEvaluation(detailReport!, option.value)">{{ option.label }}</button>
            </div>
            <small v-if="isEvaluationLocked(dailyDetail)" class="evaluation-lock">总经理已评价，经理不可修改</small>
          </div>
          <button aria-label="关闭" @click="closeKeyClients">×</button>
        </header>
        <div v-if="dailyDetailLoading" class="history-loading">正在整理当日完整日报…</div>
        <p v-else-if="dailyDetailError" class="notice error">{{ dailyDetailError }}</p>
        <template v-else-if="dailyDetail">
          <p v-if="!dailyDetail.submitted" class="key-client-empty">该业务员当天未提交日报</p>
          <template v-else>
            <section class="detail-section"><header><h3>今日工作量</h3><span>{{ dailyDetail.workStartTime }} - {{ dailyDetail.workEndTime }}</span></header>
              <div class="daily-work-table table-head"><span>工作内容</span><span>数量</span><span>时长</span><span>备注</span></div>
              <div v-for="item in [{ label: '电话沟通', value: dailyDetail.phoneCalls }, { label: '客户微信沟通', value: dailyDetail.wechatContacts }, { label: '客户拜访', value: dailyDetail.customerVisits }, { label: '查找名单', value: dailyDetail.leadSearches }]" :key="item.label" class="daily-work-table detail-row"><strong>{{ item.label }}</strong><b>{{ item.value.quantity }}</b><span>{{ formatDuration(item.value.durationMinutes) }}</span><p>{{ item.value.remark || '—' }}</p></div>
            </section>
            <section class="detail-section"><header><h3>重点服务客户</h3><span>{{ dailyDetail.keyServiceCustomers.length }} 个</span></header>
              <div v-if="dailyDetail.keyServiceCustomers.length" class="key-client-table-wrap"><div class="key-client-table key-client-head"><span>企业名称</span><span>开始时间</span><span>结束时间</span><span>时长</span><span>服务内容</span><span>服务结果</span></div><div v-for="(customer, index) in dailyDetail.keyServiceCustomers" :key="`${customer.companyName}-${index}`" class="key-client-table key-client-row"><strong>{{ customer.companyName }}</strong><span>{{ customer.startTime || '—' }}</span><span>{{ customer.endTime || '—' }}</span><span>{{ serviceDuration(customer.startTime, customer.endTime) }}</span><p>{{ customer.serviceContent || '—' }}</p><p>{{ customer.serviceResult || '—' }}</p></div></div>
              <p v-else class="key-client-empty">当天未填写重点服务客户</p>
            </section>
            <section class="detail-section"><header><h3>今日自我评价</h3></header><div class="evaluation-grid"><div><b>优秀的地方</b><p>{{ dailyDetail.strengths || '—' }}</p></div><div><b>需要改进的地方</b><p>{{ dailyDetail.improvements || '—' }}</p></div></div></section>
            <section class="detail-section"><header><h3>业务情况</h3><span>{{ dailyDetail.businesses.length }} 条</span></header><div v-if="dailyDetail.businesses.length" class="business-detail-table business-detail-head"><span>客户名称</span><span>所做业务</span><span>金额</span><span>贡献额</span><span>预计完成</span><span>状态</span></div><div v-for="business in dailyDetail.businesses" :key="business.businessKey" class="business-detail-table business-detail-row"><strong>{{ business.customerName }}</strong><span>{{ business.businessType }}</span><span>{{ formatMoney(business.amount) }}</span><span>{{ formatMoney(business.contributionAmount) }}</span><span>{{ business.expectedCompletionDate || '—' }}</span><em :class="business.completed ? 'done' : 'ongoing'">{{ business.completed ? '已完成' : '进行中' }}</em></div><p v-if="!dailyDetail.businesses.length" class="key-client-empty">暂无业务记录</p></section>
          </template>
        </template>
      </section>
    </div>

    <div v-if="keyClients" class="modal-mask" @mousedown.self="closeKeyClients">
      <section class="key-clients-modal panel" role="dialog" aria-modal="true" :aria-label="`${keyClients.displayName}重点服务客户`">
        <header class="modal-head">
          <div class="modal-person"><span>{{ keyClients.displayName.slice(0, 1) }}</span><div><small>{{ keyClients.roleName }} · 当日重点服务客户</small><h2>{{ keyClients.displayName }}</h2><p>{{ displayDate(keyClients.reportDate) }} · 持续或断续服务超过 {{ keyClients.role === 'SALESPERSON' ? '20' : '10' }} 分钟的客户</p></div></div>
          <button aria-label="关闭" @click="closeKeyClients">×</button>
        </header>

        <p v-if="keyClientsError" class="notice error">{{ keyClientsError }}</p>
        <div v-else-if="keyClientsLoading" class="history-loading">正在整理重点服务客户…</div>
        <div v-else-if="!keyClients.submitted" class="key-client-empty">该人员当日未提交日报</div>
        <div v-else-if="!keyClients.customers.length" class="key-client-empty">该人员当日没有填写重点服务客户</div>
        <div v-else class="key-client-table-wrap">
          <div class="key-client-table key-client-head"><span>企业名称</span><span>开始时间</span><span>结束时间</span><span>时长</span><span>服务内容</span><span>服务结果</span></div>
          <div v-for="(customer, index) in keyClients.customers" :key="`${customer.companyName}-${index}`" class="key-client-table key-client-row">
            <strong>{{ customer.companyName }}</strong><span>{{ customer.startTime || '—' }}</span><span>{{ customer.endTime || '—' }}</span><span>{{ serviceDuration(customer.startTime, customer.endTime) }}</span><p>{{ customer.serviceContent || '—' }}</p><p>{{ customer.serviceResult || '—' }}</p>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.toolbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-top: 26px; padding: 14px 16px; }.filter-tabs { display: flex; gap: 6px; }.filter-tabs button,.period-review-link { padding: 9px 14px; border-radius: 8px; color: #728097; background: transparent; cursor: pointer; font-size: 12px; }.filter-tabs button.active { color: white; background: #285fae; box-shadow: 0 6px 15px rgba(40,95,174,.2); }.period-review-link { margin-left: 6px; border-left: 1px solid #e1e7ef; border-radius: 0 8px 8px 0; color: #2f68b4; font-weight: 700; }
.toolbar-actions { display: flex; align-items: center; gap: 9px; }.search-box { display: flex; width: 240px; height: 38px; align-items: center; gap: 9px; padding: 0 12px; border: 1px solid var(--line); border-radius: 8px; background: #fafbfd; }.search-box span { color: #6b83a7; font-size: 10px; font-weight: 700; }.search-box input { min-width: 0; flex: 1; border: 0; outline: 0; background: transparent; font-size: 11px; }.date-filter-wrap { position: relative; }.date-filter-button { display: flex; height: 38px; align-items: center; gap: 7px; padding: 0 11px; border: 1px solid #dfe6f0; border-radius: 8px; color: #526a8e; background: #fff; cursor: pointer; }.date-filter-button.active { border-color: #6f98d6; }.date-filter-button span { display: grid; width: 20px; height: 20px; place-items: center; border-radius: 6px; color: #285fae; background: #eaf2ff; font-size: 9px; }.date-filter-button b { font-size: 10px; }.date-filter-button i { color: #98a4b4; font-style: normal; }.date-popover { position: absolute; z-index: 10; top: 45px; right: 0; width: 220px; padding: 14px; border: 1px solid #dfe6f0; border-radius: 11px; background: #fff; box-shadow: 0 16px 35px rgba(31,54,92,.16); }.date-popover label { display: block; color: #77859a; font-size: 10px; }.date-popover input { width: 100%; height: 38px; margin-top: 7px; padding: 0 9px; border: 1px solid #dfe5ed; border-radius: 8px; outline: 0; }.date-popover button { width: 100%; height: 36px; margin-top: 10px; border-radius: 8px; color: #fff; background: #2b66bd; cursor: pointer; font-size: 11px; font-weight: 700; }
.report-overview { min-height: 360px; margin-top: 16px; padding: 24px; }.overview-head { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 2px 4px 20px; border-bottom: 1px solid #edf0f5; }.overview-head span { color: #4978b9; font-size: 9px; font-weight: 800; letter-spacing: .08em; }.overview-head h2 { margin: 5px 0 3px; color: #253650; font-size: 18px; }.overview-head p { margin: 0; color: #96a1b2; font-size: 10px; }.overview-count { display: flex; align-items: baseline; gap: 6px; padding: 10px 14px; border-radius: 10px; background: #f2f6fc; }.overview-count strong { color: #255fae; font-size: 23px; }.overview-count span { color: #7c899d; letter-spacing: 0; font-size: 10px; font-weight: 400; }
.notice { margin: 14px 0; padding: 11px 14px; border-radius: 9px; font-size: 11px; }.notice.error { color: #b74747; background: #fff0f0; }.department-groups { display: grid; gap: 18px; margin-top: 18px; }.department-report-group { overflow: hidden; border: 1px solid #e4eaf2; border-radius: 12px; background: #fff; }.department-group-head { display: flex; min-height: 58px; align-items: center; justify-content: space-between; gap: 16px; padding: 11px 15px; border-bottom: 1px solid #e7edf5; background: linear-gradient(90deg,#f3f7fd,#fbfdff); }.department-group-head > div { display: flex; align-items: center; gap: 10px; }.department-group-head i { display: grid; width: 32px; height: 32px; place-items: center; border-radius: 9px; color: #fff; background: linear-gradient(145deg,#4384de,#2863b3); font-size: 11px; font-style: normal; font-weight: 800; }.department-group-head b,.department-group-head small { display: block; }.department-group-head b { color: #2c405e; font-size: 13px; }.department-group-head small { margin-top: 2px; color: #8b98aa; font-size: 9px; }.department-group-head p { margin: 0; color: #7c899b; font-size: 10px; }.department-group-head p strong { color: #2863b3; font-size: 15px; }.report-table-wrap { overflow-x: auto; margin-top: 0; }.report-table { display: grid; grid-template-columns: 1.12fr .42fr .52fr .62fr .52fr .56fr .52fr .48fr .52fr 1.72fr .58fr .72fr; align-items: center; gap: 7px; width: 100%; padding: 10px 14px; text-align: left; }.report-table > * { min-width: 0; }.table-head { border-radius: 0; color: #8491a4; background: #f7f9fc; font-size: 9px; }.table-head span { white-space: nowrap; }.report-row { border-bottom: 1px solid #edf0f4; color: #526077; background: transparent; cursor: pointer; font-size: 11px; transition: background .15s; }.report-row:last-child { border-bottom: 0; }.report-row:hover,.report-row:focus { background: #f8fbff; outline: 0; }.report-row > strong { color: #2b5f9f; font-size: 13px; text-align: center; }.duration-cell { color: #74849a; font-size: 9px; white-space: nowrap; }.person-cell { display: flex; align-items: center; gap: 8px; }.person-cell i { display: grid; flex: 0 0 auto; width: 30px; height: 30px; place-items: center; border-radius: 8px; color: #fff; background: linear-gradient(145deg,#3e7be0,#2559aa); font-size: 11px; font-style: normal; font-weight: 700; }.person-cell b,.person-cell small { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }.person-cell b { color: #283a55; font-size: 11px; }.person-cell small { margin-top: 1px; color: #97a1b0; font-size: 8px; }.remark-cell { overflow: hidden; color: #59677d; font-size: 9px; line-height: 1.5; text-overflow: ellipsis; white-space: nowrap; }.report-row em { display: inline-block; padding: 4px 7px; border-radius: 15px; font-size: 8px; font-style: normal; white-space: nowrap; }.report-row em.submitted { color: #147755; background: #e8f7f1; }.report-row em.missing { color: #9a6d25; background: #fff5df; }.view-action { border: 0; color: #3268b6; background: transparent; cursor: pointer; padding: 5px 0; font-size: 9px; font-weight: 700; text-align: left; white-space: nowrap; }.empty-state { padding: 70px 20px; color: #96a1b1; text-align: center; font-size: 12px; }
.ai-analysis { margin-top: 16px; padding: 24px 28px; border-top: 3px solid #4a79cf; background: linear-gradient(115deg,#fff 0%,#f7faff 100%); }.ai-analysis-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; }.ai-analysis-head span { color: #3d70c0; font-size: 9px; font-weight: 800; letter-spacing: .12em; }.ai-analysis-head h2 { margin: 5px 0 4px; color: #243a5b; font-size: 18px; }.ai-analysis-head p { margin: 0; color: #8594a8; font-size: 10px; }.ai-analysis-head button { flex: 0 0 auto; min-height: 34px; padding: 0 12px; border: 1px solid #d2e0f6; border-radius: 8px; color: #3368b6; background: #edf4ff; cursor: pointer; font-size: 10px; font-weight: 700; }.ai-analysis-head button:disabled { cursor: wait; opacity: .65; }.ai-loading,.ai-empty { margin: 17px 0 0; padding: 18px; border-radius: 9px; color: #8090a6; background: #f4f7fb; font-size: 11px; }.ai-content { margin: 17px 0 0; padding: 17px 19px; border-left: 3px solid #3c75c8; border-radius: 0 10px 10px 0; color: #41536d; background: #f5f8fd; font-size: 12px; line-height: 1.9; white-space: pre-line; }.individual-ai-analysis { margin-top: 20px; padding: 20px; border: 1px solid #dbe6f5; border-top: 3px solid #4a79cf; border-radius: 12px; background: #f9fbff; }
.modal-mask { position: fixed; z-index: 60; inset: 0; display: grid; place-items: center; padding: 24px; background: rgba(11,27,51,.48); backdrop-filter: blur(4px); }.history-modal,.key-clients-modal { width: min(1120px,100%); max-height: calc(100vh - 48px); overflow: auto; padding: 24px; box-shadow: 0 30px 70px rgba(4,18,40,.25); }.modal-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; padding-bottom: 19px; border-bottom: 1px solid #e8edf4; }.modal-person { display: flex; align-items: center; gap: 14px; }.modal-person > span { display: grid; width: 46px; height: 46px; place-items: center; border-radius: 13px; color: #fff; background: linear-gradient(145deg,#3d7ee5,#2156a7); font-size: 17px; font-weight: 700; }.modal-person small { color: #4b78b5; font-size: 9px; font-weight: 700; letter-spacing: .08em; }.modal-person h2 { margin: 3px 0; color: #273850; font-size: 20px; }.modal-person p { margin: 0; color: #929ead; font-size: 10px; }.modal-head > button { display: grid; width: 34px; height: 34px; place-items: center; border-radius: 9px; color: #6f7f95; background: #f0f3f7; cursor: pointer; font-size: 19px; }.history-range-filter { display: flex; align-items: flex-end; gap: 9px; margin-top: 16px; padding: 12px 14px; border: 1px solid #e1e8f1; border-radius: 9px; background: #f8fbff; }.history-range-filter label { display: grid; gap: 5px; color: #7c8ba0; font-size: 9px; }.history-range-filter input { height: 33px; padding: 0 8px; border: 1px solid #d6e0ec; border-radius: 6px; color: #3e5878; background: #fff; outline: 0; font-size: 10px; }.history-range-filter > span { padding-bottom: 10px; color: #96a2b2; font-size: 10px; }.history-range-filter button { height: 33px; padding: 0 12px; border-radius: 6px; color: #fff; background: #326aaf; cursor: pointer; font-size: 10px; font-weight: 700; }.history-range-filter button:disabled { cursor: wait; opacity: .65; }.history-loading,.key-client-empty { padding: 80px 20px; color: #8b98aa; text-align: center; }.history-table-wrap,.key-client-table-wrap { overflow-x: auto; margin-top: 18px; }.history-table { display: grid; min-width: 960px; grid-template-columns: .85fr .62fr .75fr .62fr .62fr 2.2fr; align-items: center; gap: 10px; padding: 11px 14px; }.history-table.manager { grid-template-columns: .85fr .62fr .75fr .62fr 2.5fr; }.history-head,.key-client-head { border-radius: 8px; color: #7f8da2; background: #f3f6fa; font-size: 9px; }.history-row { min-height: 68px; border-bottom: 1px solid #edf0f4; }.history-row > strong { color: #275a9f; font-size: 15px; text-align: center; }.history-row p { margin: 0; color: #59677d; font-size: 10px; line-height: 1.65; }.history-row.empty > strong,.history-row.empty p { color: #a7b0bd; }.history-date strong,.history-date small { display: block; }.history-date strong { color: #34455e; font-size: 12px; }.history-date small { margin-top: 3px; color: #9aa5b4; font-size: 9px; }.key-client-table { display: grid; min-width: 980px; grid-template-columns: 1.25fr .6fr .6fr .7fr 1.7fr 1.45fr; gap: 10px; align-items: center; padding: 11px 14px; }.key-client-row { min-height: 72px; border-bottom: 1px solid #e9edf3; }.key-client-row strong { color: #2c405e; font-size: 11px; }.key-client-row span { color: #53657e; font-size: 10px; }.key-client-row p { margin: 0; color: #53657e; font-size: 10px; line-height: 1.65; white-space: pre-line; }.modal-note { margin-top: 15px; padding: 11px 13px; border-left: 3px solid #3c75c8; border-radius: 0 8px 8px 0; color: #75849a; background: #f5f8fd; font-size: 10px; }
@media (max-width: 980px) { .report-table { min-width: 1040px; } } @media (max-width: 780px) { .toolbar { align-items: stretch; flex-direction: column; }.filter-tabs { overflow-x: auto; }.toolbar-actions { align-items: stretch; flex-direction: column; }.search-box { width: 100%; }.date-filter-button { width: 100%; justify-content: center; }.date-popover { right: auto; left: 0; width: 100%; }.overview-head { align-items: flex-start; flex-direction: column; }.modal-mask { padding: 10px; }.history-modal,.key-clients-modal { max-height: calc(100vh - 20px); padding: 17px; }.modal-note { line-height: 1.6; } }
.daily-detail-modal { width: min(1320px, 100%); max-height: calc(100vh - 36px); overflow: auto; padding: 30px; }.detail-section { margin-top: 25px; padding-top: 19px; border-top: 1px solid #e7ebf1; }.detail-section > header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 13px; }.detail-section h3 { margin: 0; color: #2c405c; font-size: 17px; }.detail-section > header span { color: #8492a5; font-size: 12px; }.daily-work-table { display: grid; min-width: 720px; grid-template-columns: 1.25fr .65fr .75fr 2fr; align-items: center; gap: 10px; padding: 12px 15px; }.daily-work-table.table-head { margin-top: 0; border-radius: 3px; color: #7f8da2; background: #f3f6fa; font-size: 11px; }.daily-work-table.detail-row { min-height: 58px; border-bottom: 1px solid #edf0f4; }.daily-work-table b { color: #2d5e9e; font-size: 15px; }.daily-work-table p { margin: 0; color: #5b6a80; font-size: 12px; }.evaluation-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }.evaluation-grid > div { padding: 16px; border-left: 3px solid #3c8dbc; background: #f5f8fb; }.evaluation-grid > div + div { border-left-color: #f39c12; }.evaluation-grid b { color: #3b516e; font-size: 13px; }.evaluation-grid p { min-height: 44px; margin: 9px 0 0; color: #65758a; font-size: 13px; line-height: 1.8; white-space: pre-line; }.business-detail-table { display: grid; min-width: 860px; grid-template-columns: 1.35fr 1.05fr .9fr .9fr 1fr .7fr; align-items: center; gap: 10px; padding: 12px 15px; }.business-detail-head { border-radius: 3px; color: #7f8da2; background: #f3f6fa; font-size: 11px; }.business-detail-row { min-height: 58px; border-bottom: 1px solid #edf0f4; color: #58687d; font-size: 12px; }.business-detail-row strong { color: #2c405e; font-size: 13px; }.business-detail-row em { width: max-content; padding: 5px 9px; border-radius: 12px; font-size: 11px; font-style: normal; }.business-detail-row em.done { color: #167653; background: #e8f7f1; }.business-detail-row em.ongoing { color: #9a6720; background: #fff5df; }
@media (max-width: 780px) { .daily-detail-modal { padding: 17px; }.evaluation-grid { grid-template-columns: 1fr; } }
.report-table { grid-template-columns: 1.12fr .42fr .52fr .62fr .52fr .56fr .52fr .48fr .52fr 1.72fr .58fr .72fr; }
.person-evaluation { display: inline-block; width: max-content; margin-top: 4px; padding: 4px 7px; border-radius: 5px; font-size: 10px !important; font-style: normal; font-weight: 700; }
.person-evaluation small { display: inline; color: inherit; font-size: 8px; }
.person-evaluation.excellent { color: #18815b; background: #e9f8f1; }.person-evaluation.qualified { color: #aa741b; background: #fff5df; }.person-evaluation.unqualified { color: #bf4d4d; background: #fff0f0; }.person-evaluation.unset { color: #8b98aa; background: #f1f4f7; }
.detail-name-line { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; }.detail-name-line h2 { margin-bottom: 0; }.detail-evaluation { display: flex; align-items: center; gap: 4px; }.detail-evaluation > span { margin-right: 3px; color: #8390a2; font-size: 9px; }.detail-evaluation .evaluation-badge { padding: 5px 8px; font-size: 9px; }
.evaluation-options { display: flex; flex-wrap: wrap; gap: 3px; }
.evaluation-badge { padding: 4px 6px; border: 1px solid transparent; border-radius: 5px; cursor: pointer; font-size: 8px; font-weight: 700; transition: .15s ease; }
.evaluation-badge:disabled { cursor: wait; opacity: .55; }
.evaluation-badge.excellent { color: #18815b; background: #e9f8f1; }
.evaluation-badge.qualified { color: #aa741b; background: #fff5df; }
.evaluation-badge.unqualified { color: #bf4d4d; background: #fff0f0; }
.evaluation-badge.active { border-color: currentColor; box-shadow: 0 0 0 2px rgba(41,91,146,.08); transform: translateY(-1px); }
.detail-evaluation-card { min-width: 250px; padding: 12px 15px; border: 1px solid #dce7f4; border-top: 3px solid #3c8dbc; border-radius: 7px; background: #f7faff; }.detail-evaluation-card > span { display: block; margin-bottom: 9px; color: #516b8d; font-size: 11px; font-weight: 700; }.detail-evaluation-card .detail-evaluation { gap: 6px; }.detail-evaluation-card .evaluation-badge { min-width: 55px; padding: 7px 10px; font-size: 11px; }.detail-evaluation-card .evaluation-badge.active { box-shadow: 0 2px 7px rgba(35,80,132,.18); transform: translateY(-1px); }
@media (max-width: 780px) { .daily-detail-modal .modal-head { align-items: stretch; flex-wrap: wrap; }.detail-evaluation-card { width: 100%; min-width: 0; }.detail-evaluation-card .detail-evaluation { flex-wrap: wrap; }.detail-evaluation-card .evaluation-badge { flex: 1; } }
.detail-evaluation-card { min-width: 320px; padding: 16px 18px; }.detail-evaluation-card > span { margin-bottom: 11px; font-size: 14px; }.detail-evaluation-card .detail-evaluation { gap: 8px; }.detail-evaluation-card .evaluation-badge { min-width: 70px; padding: 9px 13px; font-size: 13px; }
.evaluation-source { display: block; margin: -5px 0 10px; color: #7d8da3; font-size: 10px; }.evaluation-lock { display: block; margin-top: 9px; color: #a66d19; font-size: 10px; }.detail-evaluation-card .evaluation-badge:disabled { cursor: not-allowed; }
@media (max-width: 780px) { .detail-evaluation-card { min-width: 0; } }
</style>
