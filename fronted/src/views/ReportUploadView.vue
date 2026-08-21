<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { apiFetch, getSession } from '@/services/auth'

interface DailyWork { quantity: number; durationMinutes: number; remark: string }
interface KeyCustomer { companyName: string; startTime: string; endTime: string; serviceContent: string; serviceResult: string }
interface BusinessFields { customerName: string; businessType: string; unitPrice: string; amount: number; contributionAmount: number; expectedCompletionDate: string }
interface ExistingBusiness extends BusinessFields { businessKey: string; versionNo: number; completed: boolean }

const session = getSession()!
const isManager = session.role === 'MANAGER'
const now = new Date()
const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
const saving = ref(false)
const successMessage = ref('')
const errorMessage = ref('')

const blankKeyCustomer = (): KeyCustomer => ({ companyName: '', startTime: '', endTime: '', serviceContent: '', serviceResult: '' })
const blankBusiness = (): BusinessFields => ({ customerName: '', businessType: '', unitPrice: '', amount: 0, contributionAmount: 0, expectedCompletionDate: '' })
const originalExisting = ref<Record<string, string>>({})
const originalBusinessValues = ref<Record<string, BusinessFields>>({})
const editingBusinessKeys = ref<string[]>([])

const form = reactive({
  reportDate: today,
  workStartTime: '10:00',
  workEndTime: '17:30',
  phoneCalls: { quantity: 0, durationMinutes: 0, remark: '' } as DailyWork,
  wechatContacts: { quantity: 0, durationMinutes: 0, remark: '' } as DailyWork,
  customerVisits: { quantity: 0, durationMinutes: 0, remark: '' } as DailyWork,
  leadSearches: { quantity: 0, durationMinutes: 0, remark: '' } as DailyWork,
  strengths: '',
  improvements: '',
  keyServiceCustomers: [blankKeyCustomer()] as KeyCustomer[],
  existingBusinesses: [] as ExistingBusiness[],
  newBusinesses: [blankBusiness()] as BusinessFields[],
})

const workRows: Array<{ key: 'phoneCalls' | 'wechatContacts' | 'customerVisits' | 'leadSearches'; label: string; hint: string }> = [
  { key: 'phoneCalls', label: '电话沟通', hint: '当天有效拨打或接听数量' },
  { key: 'wechatContacts', label: '客户微信沟通', hint: '当天通过微信沟通的客户数量' },
  { key: 'customerVisits', label: '面访客户', hint: '当天线下拜访客户数量' },
  { key: 'leadSearches', label: '查找名单', hint: '当天新增查找的客户名单数量' },
]

const allBusinesses = computed(() => [...form.existingBusinesses, ...form.newBusinesses.filter((row) => row.customerName.trim())])
const totalAmount = computed(() => allBusinesses.value.reduce((sum, row) => sum + Number(row.amount || 0), 0))
const totalContribution = computed(() => allBusinesses.value.reduce((sum, row) => sum + Number(row.contributionAmount || 0), 0))

function formatMoney(value: number) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 2 }).format(value)
}

function businessPayload(business: BusinessFields) {
  return {
    customerName: business.customerName.trim(),
    businessType: business.businessType.trim(),
    unitPrice: business.unitPrice.trim(),
    amount: Number(business.amount || 0),
    contributionAmount: Number(business.contributionAmount || 0),
    expectedCompletionDate: business.expectedCompletionDate.trim(),
  }
}

function setExistingBusinesses(records: ExistingBusiness[]) {
  form.existingBusinesses = records.map((record) => ({ ...record }))
  originalExisting.value = Object.fromEntries(records.map((record) => [record.businessKey, JSON.stringify(businessPayload(record))]))
  originalBusinessValues.value = Object.fromEntries(records.map((record) => [record.businessKey, businessPayload(record)]))
  editingBusinessKeys.value = []
}

function isEditingBusiness(businessKey: string) {
  return editingBusinessKeys.value.includes(businessKey)
}

function originalBusiness(business: ExistingBusiness) {
  return originalBusinessValues.value[business.businessKey] ?? business
}

function startEditingBusiness(businessKey: string) {
  if (!isEditingBusiness(businessKey)) editingBusinessKeys.value.push(businessKey)
}

function cancelEditingBusiness(business: ExistingBusiness) {
  const original = originalBusinessValues.value[business.businessKey]
  if (original) Object.assign(business, original)
  editingBusinessKeys.value = editingBusinessKeys.value.filter((key) => key !== business.businessKey)
}

function applyLoaded(data: typeof form) {
  Object.assign(form, data)
  form.keyServiceCustomers = data.keyServiceCustomers.map((customer) => ({
    companyName: customer.companyName,
    startTime: customer.startTime,
    endTime: customer.endTime,
    serviceContent: customer.serviceContent,
    serviceResult: customer.serviceResult,
  }))
  if (!form.keyServiceCustomers.length) form.keyServiceCustomers.push(blankKeyCustomer())
  setExistingBusinesses(data.existingBusinesses)
  form.newBusinesses = [blankBusiness()]
}

async function loadExisting() {
  if (isManager) return
  try {
    const data = await apiFetch<typeof form>(`/api/sales/reports?date=${form.reportDate}`)
    applyLoaded(data)
  } catch {
    try {
      const result = await apiFetch<{ records: ExistingBusiness[] }>('/api/sales/businesses?status=OPEN')
      setExistingBusinesses(result.records)
    } catch {
      // 暂无历史业务时保持空列表。
    }
  }
}

async function submit() {
  successMessage.value = ''
  errorMessage.value = ''
  if (!form.workStartTime || !form.workEndTime || form.workEndTime <= form.workStartTime) {
    errorMessage.value = '请正确填写工作开始和结束时间'
    return
  }
  saving.value = true
  try {
    const changedExisting = form.existingBusinesses
      .filter((item) => JSON.stringify(businessPayload(item)) !== originalExisting.value[item.businessKey])
      .map((item) => ({ businessKey: item.businessKey, business: businessPayload(item) }))
    const newBusinesses = form.newBusinesses.filter((item) => item.customerName.trim()).map(businessPayload)
    const result = await apiFetch<{ message: string; updatedBusinesses: number; insertedBusinessVersions: number; sameDayUpdatedBusinesses: number; newBusinesses: number }>('/api/sales/reports', {
      method: 'POST',
      body: JSON.stringify({
        ...form,
        keyServiceCustomers: form.keyServiceCustomers.filter((item) => item.companyName.trim()),
        existingBusinesses: changedExisting,
        newBusinesses,
      }),
    })
    const insertedVersions = result.insertedBusinessVersions ?? result.updatedBusinesses
    const sameDayUpdates = result.sameDayUpdatedBusinesses ?? 0
    const updateDetail = result.updatedBusinesses
      ? `（新增今日版本 ${insertedVersions} 条，当天覆盖保存 ${sameDayUpdates} 条）`
      : ''
    successMessage.value = `${result.message}；更新旧业务 ${result.updatedBusinesses} 条${updateDetail}，新增业务 ${result.newBusinesses} 条`
    const refreshed = await apiFetch<{ records: ExistingBusiness[] }>('/api/sales/businesses?status=OPEN')
    setExistingBusinesses(refreshed.records)
    form.newBusinesses = [blankBusiness()]
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } catch (reason) {
    errorMessage.value = reason instanceof Error ? reason.message : '提交失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

onMounted(loadExisting)
</script>

<template>
  <div>
    <p class="eyebrow">DAILY SUBMISSION</p>
    <h1 class="page-title">上传日报</h1>
    <p class="page-subtitle">{{ isManager ? '经理日报仍保留独立入口，具体表单等你下一步确认。' : '仅可填写和提交今日日报；历史日报请在“历史日报”中只读查看。' }}</p>

    <section v-if="isManager" class="manager-placeholder panel">
      <span>经理日报</span><h2>表单内容待确认</h2><p>业务员日报已经可以正常填写和提交，经理日报会继续使用独立的数据结构。</p>
    </section>

    <form v-else class="report-form" @submit.prevent="submit">
      <div v-if="successMessage" class="message success">{{ successMessage }}</div>
      <div v-if="errorMessage" class="message error">{{ errorMessage }}</div>

      <section class="form-section panel">
        <header class="section-title">
          <div><span>01 · WORKLOAD</span><h2>今日工作量</h2><p>记录四项日常工作内容的数量、投入时长和备注</p></div>
          <div class="date-fields"><label>日报日期<input v-model="form.reportDate" type="date" :min="today" :max="today" /></label><label>工作时间<div><input v-model="form.workStartTime" type="time" /><i>至</i><input v-model="form.workEndTime" type="time" /></div></label></div>
        </header>
        <div class="work-table table-scroll">
          <div class="table-row table-head"><span>工作内容</span><span>数量</span><span>时长（分钟）</span><span>备注</span></div>
          <div v-for="row in workRows" :key="row.key" class="table-row">
            <div class="work-name"><strong>{{ row.label }}</strong><small>{{ row.hint }}</small></div>
            <input v-model.number="form[row.key].quantity" type="number" min="0" required />
            <input v-model.number="form[row.key].durationMinutes" type="number" min="0" required />
            <input v-model="form[row.key].remark" placeholder="可填写补充说明" />
          </div>
        </div>
      </section>

      <section class="form-section panel">
        <header class="section-title">
          <div><span>02 · KEY CLIENTS</span><h2>重点服务客户</h2><p>持续或断续服务超过 20 分钟的客户</p></div>
          <button type="button" class="add-button" @click="form.keyServiceCustomers.push(blankKeyCustomer())">＋ 添加客户</button>
        </header>
        <div class="customer-list">
          <article v-for="(customer, index) in form.keyServiceCustomers" :key="index" class="customer-card">
            <div class="card-index"><span>{{ String(index + 1).padStart(2, '0') }}</span><button v-if="form.keyServiceCustomers.length > 1" type="button" @click="form.keyServiceCustomers.splice(index, 1)">删除</button></div>
            <div class="field-grid key-grid">
              <label class="wide">企业名称<input v-model="customer.companyName" placeholder="请输入重点服务的企业名称" /></label>
              <label>开始时间<input v-model="customer.startTime" type="time" /></label>
              <label>结束时间<input v-model="customer.endTime" type="time" /></label>
              <label class="half">服务内容<textarea v-model="customer.serviceContent" rows="3" placeholder="本次为客户处理或沟通了什么"></textarea></label>
              <label class="half">服务结果<textarea v-model="customer.serviceResult" rows="3" placeholder="本次沟通形成的结果或下一步安排"></textarea></label>
            </div>
          </article>
        </div>
      </section>

      <section class="form-section panel">
        <header class="section-title">
          <div><span>03 · BUSINESS</span><h2>预计业务</h2><p>旧业务先展示当前内容；点击“修改”后填写本次的新内容</p></div>
        </header>
        <div class="business-summary"><div><span>当前累计业务金额</span><strong>{{ formatMoney(totalAmount) }}</strong></div><div><span>当前累计贡献额</span><strong>{{ formatMoney(totalContribution) }}</strong></div><small>包含旧业务与本次准备新增的业务</small></div>

        <div class="business-block">
          <div class="business-block-title"><div><b>旧业务</b><span>默认只读展示，不修改可直接提交日报</span></div><em>{{ form.existingBusinesses.length }} 条未完结</em></div>
          <div v-if="form.existingBusinesses.length" class="existing-business-list">
            <article v-for="customer in form.existingBusinesses" :key="customer.businessKey" class="existing-business-card" :class="{ editing: isEditingBusiness(customer.businessKey) }">
              <div class="current-record-label"><span>当前记录</span><small>数据库中的最新内容</small></div>
              <div class="existing-display-grid">
                <div class="display-main"><small>客户名称</small><strong>{{ originalBusiness(customer).customerName }}</strong></div>
                <div><small>所做业务</small><span>{{ originalBusiness(customer).businessType || '—' }}</span></div>
                <div><small>单价</small><span>{{ originalBusiness(customer).unitPrice || '—' }}</span></div>
                <div><small>金额</small><span>{{ formatMoney(originalBusiness(customer).amount) }}</span></div>
                <div><small>贡献额</small><span>{{ formatMoney(originalBusiness(customer).contributionAmount) }}</span></div>
                <div><small>预计完成</small><span>{{ originalBusiness(customer).expectedCompletionDate || '—' }}</span></div>
                <div class="record-actions">
                  <span class="version-tag">v{{ customer.versionNo }}</span>
                  <button v-if="!isEditingBusiness(customer.businessKey)" type="button" class="edit-button" @click="startEditingBusiness(customer.businessKey)">修改</button>
                  <span v-else class="editing-tag">修改中</span>
                </div>
              </div>

              <div v-if="isEditingBusiness(customer.businessKey)" class="edit-panel">
                <div class="edit-panel-head">
                  <div><b>本次修改后的内容</b><span>已自动带入当前值，只需改动有变化的字段</span></div>
                  <button type="button" @click="cancelEditingBusiness(customer)">取消修改</button>
                </div>
                <div class="edit-grid">
                  <label>客户名称<input v-model="customer.customerName" placeholder="客户名称" /></label>
                  <label>所做业务<input v-model="customer.businessType" placeholder="业务类型" /></label>
                  <label>单价<input v-model="customer.unitPrice" placeholder="如 6000元/件" /></label>
                  <label>金额<input v-model.number="customer.amount" type="number" min="0" step="0.01" /></label>
                  <label>贡献额<input v-model.number="customer.contributionAmount" type="number" min="0" step="0.01" /></label>
                  <label>预计完成<input v-model="customer.expectedCompletionDate" placeholder="如 预计8.10" /></label>
                </div>
              </div>
            </article>
          </div>
          <div v-else class="empty-business">当前没有未完结的旧业务</div>
        </div>

        <div class="business-block new-business-block">
          <div class="business-block-title"><div><b>新增业务</b><span>本次新增的客户业务将创建第一条记录</span></div><button type="button" class="add-button" @click="form.newBusinesses.push(blankBusiness())">＋ 添加业务</button></div>
          <div class="table-scroll business-table-wrap">
            <div class="business-table table-head"><span>客户名称</span><span>所做业务</span><span>单价</span><span>金额</span><span>贡献额</span><span>预计完成</span><span></span></div>
            <div v-for="(customer, index) in form.newBusinesses" :key="index" class="business-table business-row">
              <input v-model="customer.customerName" placeholder="客户名称" />
              <input v-model="customer.businessType" placeholder="业务类型" />
              <input v-model="customer.unitPrice" placeholder="如 6000元/件" />
              <input v-model.number="customer.amount" type="number" min="0" step="0.01" />
              <input v-model.number="customer.contributionAmount" type="number" min="0" step="0.01" />
              <input v-model="customer.expectedCompletionDate" placeholder="如 预计8.10" />
              <button v-if="form.newBusinesses.length > 1" type="button" @click="form.newBusinesses.splice(index, 1)">×</button>
            </div>
          </div>
        </div>
      </section>

      <section class="form-section panel self-evaluation-section">
        <header class="section-title">
          <div><span>04 · SELF REVIEW</span><h2>今日自我评价</h2><p>记录今天做得好的地方，以及下一步需要改进的地方。</p></div>
        </header>
        <div class="self-evaluation-grid">
          <label>今天优秀的地方<textarea v-model="form.strengths" rows="4" placeholder="例如：重点客户跟进及时，电话沟通完成质量较高" /></label>
          <label>今天需要改进的地方<textarea v-model="form.improvements" rows="4" placeholder="例如：客户拜访数量偏少，明天需要提前安排拜访计划" /></label>
        </div>
      </section>

      <footer class="form-footer panel">
        <div><strong>提交前请检查</strong><span>旧业务当天首次修改新增版本；当天再次修改更新今日版本，跨天修改再新增版本。</span></div>
        <button class="primary-button" type="submit" :disabled="saving">{{ saving ? '正在提交…' : '提交今日日报' }}</button>
      </footer>
    </form>
  </div>
</template>

<style scoped>
.manager-placeholder { margin-top: 26px; padding: 48px; text-align: center; }.manager-placeholder span { color: var(--brand); font-size: 11px; font-weight: 700; }.manager-placeholder h2 { margin: 8px 0; color: #263852; }.manager-placeholder p { color: #8995a7; font-size: 12px; }
.report-form { margin-top: 26px; }.message { margin-bottom: 14px; padding: 13px 16px; border-radius: 10px; font-size: 12px; }.message.success { color: #147553; background: #eaf8f2; }.message.error { color: #b33e3e; background: #fff0f0; }
.form-section { margin-bottom: 16px; padding: 26px; }.section-title { display: flex; align-items: flex-start; justify-content: space-between; gap: 24px; padding-bottom: 21px; border-bottom: 1px solid var(--line); }.section-title span { color: #3b6db6; font-size: 9px; font-weight: 800; letter-spacing: .13em; }.section-title h2 { margin: 4px 0; color: #243650; font-size: 19px; }.section-title p { margin: 0; color: #929daf; font-size: 11px; }
.date-fields { display: flex; gap: 10px; }.date-fields label { color: #6f7d92; font-size: 10px; }.date-fields label > input,.date-fields label > div { display: flex; height: 38px; align-items: center; margin-top: 6px; border: 1px solid #e0e5ed; border-radius: 8px; background: #fafbfd; }.date-fields input { min-width: 120px; height: 36px; padding: 0 10px; border: 0; outline: 0; color: #34435b; background: transparent; }.date-fields label > div input { min-width: 82px; }.date-fields i { color: #9aa5b5; font-style: normal; }
.table-scroll { overflow-x: auto; }.work-table { margin-top: 18px; }.table-row { display: grid; min-width: 720px; grid-template-columns: 1.35fr .5fr .65fr 1.2fr; align-items: center; gap: 12px; min-height: 66px; padding: 8px 14px; border-bottom: 1px solid #edf0f4; }.table-head { min-height: 40px; border: 0; border-radius: 8px; color: #7a879b; background: #f5f7fa; font-size: 10px; }.work-name strong,.work-name small { display: block; }.work-name strong { color: #2f405b; font-size: 13px; }.work-name small { margin-top: 3px; color: #a0a9b8; font-size: 9px; }
input,textarea { width: 100%; border: 1px solid #dfe5ed; border-radius: 8px; outline: 0; color: #2f3e56; background: white; transition: .15s ease; }input { height: 39px; padding: 0 11px; }textarea { padding: 10px 11px; resize: vertical; font: inherit; }input:focus,textarea:focus { border-color: #5c8ddd; box-shadow: 0 0 0 3px rgba(47,109,224,.08); }input::placeholder,textarea::placeholder { color: #b2bac6; font-size: 10px; }
.add-button { flex: 0 0 auto; min-height: 36px; padding: 0 13px; border-radius: 8px; color: #3266b3; background: #eaf2fd; cursor: pointer; font-size: 11px; font-weight: 700; }.customer-card { margin-top: 16px; padding: 17px; border: 1px solid #e5eaf1; border-radius: 12px; background: #fcfdff; }.card-index { display: flex; align-items: center; justify-content: space-between; margin-bottom: 13px; }.card-index span { color: #8aa4ca; font-family: Georgia, serif; font-size: 19px; }.card-index button { color: #b36666; background: transparent; cursor: pointer; font-size: 10px; }
.field-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 13px; }.field-grid label { color: #68758b; font-size: 10px; }.field-grid label input,.field-grid label textarea { margin-top: 6px; }.field-grid .wide { grid-column: span 2; }.field-grid .half { grid-column: span 2; }
.self-evaluation-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; margin-top: 18px; }.self-evaluation-grid label { color: #68758b; font-size: 10px; }.self-evaluation-grid textarea { display: block; min-height: 104px; margin-top: 7px; }
.business-summary { display: flex; align-items: center; gap: 42px; margin: 17px 0; padding: 14px 17px; border-left: 3px solid #3774d3; border-radius: 0 9px 9px 0; background: #f5f8fd; }.business-summary span,.business-summary strong { display: block; }.business-summary span { color: #7a8799; font-size: 9px; }.business-summary strong { margin-top: 3px; color: #284d84; font-size: 16px; }.business-summary small { margin-left: auto; color: #9ca6b5; font-size: 9px; }.business-table-wrap { padding-bottom: 5px; }.business-table { display: grid; min-width: 970px; grid-template-columns: 1.45fr 1.15fr 1fr .75fr .75fr .85fr 30px; align-items: center; gap: 9px; padding: 8px 12px; }.business-row { min-height: 58px; border-bottom: 1px solid #edf0f4; }.business-row button { color: #b36060; background: transparent; cursor: pointer; font-size: 20px; }
.business-block { margin-top: 20px; padding: 17px; border: 1px solid #e2e8f1; border-radius: 12px; background: #fbfcfe; }.new-business-block { border-color: #d7e4f7; background: #f8fbff; }.business-block-title { display: flex; align-items: center; justify-content: space-between; gap: 15px; margin-bottom: 11px; }.business-block-title div b,.business-block-title div span { display: block; }.business-block-title div b { color: #2e405c; font-size: 13px; }.business-block-title div span { margin-top: 3px; color: #929dad; font-size: 9px; }.business-block-title em { padding: 6px 10px; border-radius: 20px; color: #426a9e; background: #e9f1fc; font-size: 9px; font-style: normal; }.version-tag { justify-self: center; padding: 5px 8px; border-radius: 15px; color: #5476a7; background: #eaf1fb; font-size: 9px; }.empty-business { padding: 28px; border: 1px dashed #dce4ef; border-radius: 9px; color: #95a0b0; text-align: center; font-size: 11px; }
.existing-business-list { display: grid; gap: 11px; }.existing-business-card { overflow: hidden; border: 1px solid #e0e6ef; border-left: 3px solid #9aa9bd; border-radius: 10px; background: #fff; transition: border-color .18s, box-shadow .18s; }.existing-business-card.editing { border-color: #bcd0ee; border-left-color: #2f70d6; box-shadow: 0 8px 22px rgba(42,91,166,.08); }.current-record-label { display: flex; align-items: center; gap: 8px; padding: 9px 14px 0; }.current-record-label span { color: #6f7d92; font-size: 9px; font-weight: 800; letter-spacing: .08em; }.current-record-label small { color: #a3acb9; font-size: 9px; }.existing-display-grid { display: grid; min-width: 970px; grid-template-columns: 1.45fr 1.15fr 1fr .75fr .75fr .85fr 94px; align-items: center; gap: 9px; padding: 10px 14px 14px; }.existing-display-grid > div { min-width: 0; }.existing-display-grid small,.existing-display-grid span,.existing-display-grid strong { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }.existing-display-grid small { margin-bottom: 5px; color: #9aa5b4; font-size: 9px; }.existing-display-grid span,.existing-display-grid strong { color: #425069; font-size: 11px; }.display-main strong { color: #263b5b; font-size: 12px; }.record-actions { display: flex; align-items: center; justify-content: flex-end; gap: 7px; }.edit-button { min-height: 29px; padding: 0 10px; border-radius: 7px; color: #2864bd; background: #edf4ff; cursor: pointer; font-size: 10px; font-weight: 700; }.editing-tag { color: #287257 !important; font-size: 9px !important; font-weight: 700; }.edit-panel { border-top: 1px solid #dce7f6; padding: 14px; background: linear-gradient(90deg,#f5f9ff,#fbfdff); }.edit-panel-head { display: flex; align-items: center; justify-content: space-between; gap: 15px; margin-bottom: 12px; }.edit-panel-head b,.edit-panel-head span { display: block; }.edit-panel-head b { color: #28558f; font-size: 12px; }.edit-panel-head span { margin-top: 3px; color: #8799b2; font-size: 9px; }.edit-panel-head button { color: #8c6870; background: transparent; cursor: pointer; font-size: 10px; }.edit-grid { display: grid; grid-template-columns: 1.45fr 1.15fr 1fr .75fr .75fr .85fr; gap: 9px; }.edit-grid label { color: #718097; font-size: 9px; }.edit-grid input { margin-top: 6px; background: #fff; }
.form-footer { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 19px 24px; }.form-footer strong,.form-footer span { display: block; }.form-footer strong { color: #34445d; font-size: 12px; }.form-footer span { margin-top: 4px; color: #929daf; font-size: 10px; }
@media (max-width: 850px) { .form-section { padding: 19px 15px; }.section-title { align-items: stretch; flex-direction: column; }.date-fields { flex-wrap: wrap; }.field-grid { grid-template-columns: 1fr 1fr; }.self-evaluation-grid { grid-template-columns: 1fr; }.business-summary { align-items: flex-start; flex-direction: column; gap: 10px; }.business-summary small { margin-left: 0; }.form-footer { align-items: stretch; flex-direction: column; }.form-footer button { width: 100%; }.field-grid .wide,.field-grid .half { grid-column: span 2; }.existing-business-card { overflow-x: auto; }.edit-panel { min-width: 720px; }.edit-grid { grid-template-columns: repeat(3,1fr); } }
</style>
