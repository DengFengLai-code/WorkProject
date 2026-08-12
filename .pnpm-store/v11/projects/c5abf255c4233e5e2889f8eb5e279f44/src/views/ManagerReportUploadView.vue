<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { apiFetch } from '@/services/auth'

interface DailyWork { quantity: number; durationMinutes: number; remark: string }
interface KeyCustomer { companyName: string; startTime: string; endTime: string; serviceContent: string; serviceResult: string }
interface TeamWorkItem { teamWork: string; startTime: string; endTime: string; workContent: string; workResult: string }

const now = new Date()
const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
const saving = ref(false)
const successMessage = ref('')
const errorMessage = ref('')

const blankKeyCustomer = (): KeyCustomer => ({ companyName: '', startTime: '', endTime: '', serviceContent: '', serviceResult: '' })
const blankTeamWork = (): TeamWorkItem => ({ teamWork: '', startTime: '', endTime: '', workContent: '', workResult: '' })

const form = reactive({
  reportDate: today,
  workStartTime: '09:00',
  workEndTime: '17:50',
  phoneCalls: { quantity: 0, durationMinutes: 0, remark: '' } as DailyWork,
  wechatContacts: { quantity: 0, durationMinutes: 0, remark: '' } as DailyWork,
  customerVisits: { quantity: 0, durationMinutes: 0, remark: '' } as DailyWork,
  keyServiceCustomers: [blankKeyCustomer()] as KeyCustomer[],
  teamWorkItems: [blankTeamWork()] as TeamWorkItem[],
})

const workRows: Array<{ key: 'phoneCalls' | 'wechatContacts' | 'customerVisits'; label: string; hint: string }> = [
  { key: 'phoneCalls', label: '电话沟通', hint: '当天有效拨打或接听数量' },
  { key: 'wechatContacts', label: '客户微信沟通', hint: '当天通过微信沟通的客户数量' },
  { key: 'customerVisits', label: '客户拜访', hint: '当天拜访或接待客户数量' },
]

function durationText(startTime: string, endTime: string) {
  if (!startTime || !endTime) return '—'
  const [startHour = 0, startMinute = 0] = startTime.split(':').map(Number)
  const [endHour = 0, endMinute = 0] = endTime.split(':').map(Number)
  const minutes = endHour * 60 + endMinute - startHour * 60 - startMinute
  if (minutes <= 0) return '时间有误'
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  if (!hours) return `${rest} 分钟`
  return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
}

function applyLoaded(data: typeof form) {
  Object.assign(form, data)
  form.keyServiceCustomers = data.keyServiceCustomers?.length ? data.keyServiceCustomers : [blankKeyCustomer()]
  form.teamWorkItems = data.teamWorkItems?.length ? data.teamWorkItems : [blankTeamWork()]
}

function resetReportContents() {
  form.workStartTime = '09:00'
  form.workEndTime = '17:50'
  form.phoneCalls = { quantity: 0, durationMinutes: 0, remark: '' }
  form.wechatContacts = { quantity: 0, durationMinutes: 0, remark: '' }
  form.customerVisits = { quantity: 0, durationMinutes: 0, remark: '' }
  form.keyServiceCustomers = [blankKeyCustomer()]
  form.teamWorkItems = [blankTeamWork()]
}

async function loadReport() {
  successMessage.value = ''
  errorMessage.value = ''
  resetReportContents()
  try {
    const data = await apiFetch<typeof form>(`/api/manager/reports?date=${form.reportDate}`)
    applyLoaded(data)
  } catch {
    // 当天尚未提交时继续展示空白表单。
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
    const result = await apiFetch<{ message: string }>('/api/manager/reports', {
      method: 'POST',
      body: JSON.stringify({
        ...form,
        keyServiceCustomers: form.keyServiceCustomers.filter((item) => item.companyName.trim()),
        teamWorkItems: form.teamWorkItems.filter((item) => item.teamWork.trim()),
      }),
    })
    successMessage.value = result.message
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } catch (reason) {
    errorMessage.value = reason instanceof Error ? reason.message : '提交失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

onMounted(loadReport)
</script>

<template>
  <div>
    <p class="eyebrow">MANAGER DAILY SUBMISSION</p>
    <h1 class="page-title">上传经理日报</h1>
    <p class="page-subtitle">记录今日工作量、重点服务客户和经理团队工作；同一天再次提交会更新当天日报。</p>

    <form class="report-form" @submit.prevent="submit">
      <div v-if="successMessage" class="message success">{{ successMessage }}</div>
      <div v-if="errorMessage" class="message error">{{ errorMessage }}</div>

      <section class="form-section panel">
        <header class="section-title">
          <div><span>01 · WORKLOAD</span><h2>今日工作量</h2><p>填写电话沟通、客户微信沟通和客户拜访情况</p></div>
          <div class="date-fields">
            <label>日报日期<input v-model="form.reportDate" type="date" :max="today" @change="loadReport" /></label>
            <label>工作时间<div><input v-model="form.workStartTime" type="time" /><i>至</i><input v-model="form.workEndTime" type="time" /></div></label>
          </div>
        </header>
        <div class="table-scroll work-table">
          <div class="work-row table-head"><span>工作内容</span><span>数量</span><span>时长（分钟）</span><span>备注</span></div>
          <div v-for="row in workRows" :key="row.key" class="work-row">
            <div class="work-name"><strong>{{ row.label }}</strong><small>{{ row.hint }}</small></div>
            <input v-model.number="form[row.key].quantity" type="number" min="0" required />
            <input v-model.number="form[row.key].durationMinutes" type="number" min="0" required />
            <input v-model="form[row.key].remark" placeholder="可填写补充说明" />
          </div>
        </div>
      </section>

      <section class="form-section panel">
        <header class="section-title">
          <div><span>02 · KEY CLIENTS</span><h2>重点服务客户</h2><p>持续或断续服务超过 10 分钟的客户</p></div>
          <button type="button" class="add-button" @click="form.keyServiceCustomers.push(blankKeyCustomer())">＋ 添加客户</button>
        </header>
        <article v-for="(customer, index) in form.keyServiceCustomers" :key="index" class="entry-card">
          <div class="card-index"><span>{{ String(index + 1).padStart(2, '0') }}</span><button v-if="form.keyServiceCustomers.length > 1" type="button" @click="form.keyServiceCustomers.splice(index, 1)">删除</button></div>
          <div class="key-grid">
            <label class="company">企业名称<input v-model="customer.companyName" placeholder="请输入重点服务的企业名称" /></label>
            <label>开始时间<input v-model="customer.startTime" type="time" /></label>
            <label>结束时间<input v-model="customer.endTime" type="time" /></label>
            <label class="half">服务内容<textarea v-model="customer.serviceContent" rows="3" placeholder="本次服务或沟通内容"></textarea></label>
            <label class="half">服务结果<textarea v-model="customer.serviceResult" rows="3" placeholder="本次服务结果或下一步安排"></textarea></label>
          </div>
        </article>
      </section>

      <section class="form-section panel team-section">
        <header class="section-title">
          <div><span>03 · TEAM WORK</span><h2>经理团队工作</h2><p>记录团队管理事项、工作内容和形成的成果</p></div>
          <button type="button" class="add-button" @click="form.teamWorkItems.push(blankTeamWork())">＋ 添加工作</button>
        </header>
        <article v-for="(item, index) in form.teamWorkItems" :key="index" class="entry-card team-card">
          <div class="card-index"><span>{{ String(index + 1).padStart(2, '0') }}</span><button v-if="form.teamWorkItems.length > 1" type="button" @click="form.teamWorkItems.splice(index, 1)">删除</button></div>
          <div class="team-grid">
            <label class="team-name">团队工作<input v-model="item.teamWork" placeholder="例如：制定目标" /></label>
            <label>开始时间<input v-model="item.startTime" type="time" /></label>
            <label>结束时间<input v-model="item.endTime" type="time" /></label>
            <div class="duration-box"><span>自动计算时长</span><strong>{{ durationText(item.startTime, item.endTime) }}</strong></div>
            <label class="half">工作内容<textarea v-model="item.workContent" rows="3" placeholder="例如：制定本月团队目标并细分实现"></textarea></label>
            <label class="half">工作成果<textarea v-model="item.workResult" rows="3" placeholder="例如：明天开会落实每个人的业绩"></textarea></label>
          </div>
        </article>
      </section>

      <footer class="form-footer panel">
        <div><strong>提交前请检查</strong><span>同一天重复提交会更新当天的经理日报，不会新增重复记录。</span></div>
        <button class="primary-button" type="submit" :disabled="saving">{{ saving ? '正在提交…' : '提交经理日报' }}</button>
      </footer>
    </form>
  </div>
</template>

<style scoped>
.report-form { margin-top: 26px; }.message { margin-bottom: 14px; padding: 13px 16px; border-radius: 10px; font-size: 12px; }.message.success { color: #147553; background: #eaf8f2; }.message.error { color: #b33e3e; background: #fff0f0; }
.form-section { margin-bottom: 16px; padding: 26px; }.section-title { display: flex; align-items: flex-start; justify-content: space-between; gap: 24px; padding-bottom: 21px; border-bottom: 1px solid var(--line); }.section-title span { color: #3b6db6; font-size: 9px; font-weight: 800; letter-spacing: .13em; }.section-title h2 { margin: 4px 0; color: #243650; font-size: 19px; }.section-title p { margin: 0; color: #929daf; font-size: 11px; }
.date-fields { display: flex; gap: 10px; }.date-fields label { color: #6f7d92; font-size: 10px; }.date-fields label > input,.date-fields label > div { display: flex; height: 38px; align-items: center; margin-top: 6px; border: 1px solid #e0e5ed; border-radius: 8px; background: #fafbfd; }.date-fields input { min-width: 120px; height: 36px; padding: 0 10px; border: 0; outline: 0; color: #34435b; background: transparent; }.date-fields label > div input { min-width: 82px; }.date-fields i { color: #9aa5b5; font-style: normal; }
.table-scroll { overflow-x: auto; }.work-table { margin-top: 18px; }.work-row { display: grid; min-width: 720px; grid-template-columns: 1.35fr .5fr .65fr 1.2fr; align-items: center; gap: 12px; min-height: 66px; padding: 8px 14px; border-bottom: 1px solid #edf0f4; }.table-head { min-height: 40px; border: 0; border-radius: 8px; color: #7a879b; background: #f5f7fa; font-size: 10px; }.work-name strong,.work-name small { display: block; }.work-name strong { color: #2f405b; font-size: 13px; }.work-name small { margin-top: 3px; color: #a0a9b8; font-size: 9px; }
input,textarea { width: 100%; border: 1px solid #dfe5ed; border-radius: 8px; outline: 0; color: #2f3e56; background: white; transition: .15s ease; }input { height: 39px; padding: 0 11px; }textarea { padding: 10px 11px; resize: vertical; font: inherit; }input:focus,textarea:focus { border-color: #5c8ddd; box-shadow: 0 0 0 3px rgba(47,109,224,.08); }input::placeholder,textarea::placeholder { color: #b2bac6; font-size: 10px; }
.add-button { flex: 0 0 auto; min-height: 36px; padding: 0 13px; border-radius: 8px; color: #3266b3; background: #eaf2fd; cursor: pointer; font-size: 11px; font-weight: 700; }.entry-card { margin-top: 16px; padding: 17px; border: 1px solid #e5eaf1; border-radius: 12px; background: #fcfdff; }.card-index { display: flex; align-items: center; justify-content: space-between; margin-bottom: 13px; }.card-index span { color: #8aa4ca; font-family: Georgia,serif; font-size: 19px; }.card-index button { color: #b36666; background: transparent; cursor: pointer; font-size: 10px; }
.key-grid,.team-grid { display: grid; grid-template-columns: repeat(4,1fr); gap: 13px; }.key-grid label,.team-grid label { color: #68758b; font-size: 10px; }.key-grid label input,.key-grid label textarea,.team-grid label input,.team-grid label textarea { margin-top: 6px; }.company,.team-name { grid-column: span 2; }.half { grid-column: span 2; }.team-section { border-top: 3px solid #2e68bd; }.team-card { border-color: #dbe6f5; background: #f9fbff; }.duration-box { display: flex; flex-direction: column; justify-content: center; min-height: 61px; padding: 9px 12px; border-left: 3px solid #3c78d2; border-radius: 0 8px 8px 0; background: #edf4ff; }.duration-box span { color: #8192aa; font-size: 9px; }.duration-box strong { margin-top: 4px; color: #295a9c; font-size: 12px; }
.form-footer { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 19px 24px; }.form-footer strong,.form-footer span { display: block; }.form-footer strong { color: #34445d; font-size: 12px; }.form-footer span { margin-top: 4px; color: #929daf; font-size: 10px; }
@media (max-width: 850px) { .form-section { padding: 19px 15px; }.section-title { align-items: stretch; flex-direction: column; }.date-fields { flex-wrap: wrap; }.key-grid,.team-grid { grid-template-columns: 1fr 1fr; }.company,.team-name,.half { grid-column: span 2; }.form-footer { align-items: stretch; flex-direction: column; }.form-footer button { width: 100%; } }
</style>
