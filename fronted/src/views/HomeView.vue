<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { apiFetch, getSession } from '@/services/auth'

interface Overview {
  summary: {
    todayReportCount: number
    monthReportCount: number
    activeSalespeople: number
    myTodaySubmitted: boolean
    myMonthReports: number
    myYesterdayPhoneRank: number
  }
  stackedBar: {
    names: string[]
    phoneCalls: number[]
    wechatContacts: number[]
    customerVisits: number[]
    leadSearches: number[]
  }
  monthlyLine: {
    dates: string[]
    series: Array<{ name: string; values: number[] }>
  }
}

const session = getSession()!
const overview = ref<Overview | null>(null)
const loading = ref(true)
const error = ref('')
const stackedCanvas = ref<HTMLCanvasElement | null>(null)
const lineCanvas = ref<HTMLCanvasElement | null>(null)
interface TooltipItem { label: string; value: string; color: string }
interface ChartTooltip { visible: boolean; left: number; top: number; title: string; items: TooltipItem[] }
const stackedTooltip = ref<ChartTooltip>({ visible: false, left: 0, top: 0, title: '', items: [] })
const lineTooltip = ref<ChartTooltip>({ visible: false, left: 0, top: 0, title: '', items: [] })
let stackedHitRegions: Array<{ left: number; right: number; top: number; bottom: number; index: number }> = []
let lineHitLayout: { left: number; right: number; top: number; bottom: number; pointXs: number[] } | null = null
let resizeObserver: ResizeObserver | null = null

const isSalesperson = session.role === 'SALESPERSON'
const description = computed(() => {
  if (isSalesperson) return '看见自己每天的积累，也看见团队里值得追赶的目标。'
  if (session.role === 'MANAGER') return '用真实日报数据了解团队节奏，及时鼓励每一次有效推进。'
  return '从团队工作量与业务走势中，把握经营节奏和增长机会。'
})

const cards = computed(() => {
  const data = overview.value?.summary
  if (isSalesperson) {
    return [
      { value: data?.myTodaySubmitted ? '已提交' : '待提交', label: '今日日报', tip: data?.myTodaySubmitted ? '今天的记录已完成' : '记得在下班前提交', color: data?.myTodaySubmitted ? 'green' : 'amber' },
      { value: String(data?.myMonthReports ?? '—'), label: '本月提交天数', tip: '坚持记录，持续复盘', color: 'blue' },
      { value: data?.myYesterdayPhoneRank ? `第 ${data.myYesterdayPhoneRank} 名` : '暂无', label: '昨日电话量排名', tip: '排名范围：全部业务员', color: 'violet' },
    ]
  }
  return [
    { value: String(data?.todayReportCount ?? '—'), label: '今日已提交', tip: '业务员日报数量', color: 'green' },
    { value: String(data?.activeSalespeople ?? '—'), label: '在岗业务员', tip: '当前参与排名人数', color: 'blue' },
    { value: String(data?.monthReportCount ?? '—'), label: '本月日报总数', tip: '截至今天累计提交', color: 'violet' },
  ]
})

function setupCanvas(canvas: HTMLCanvasElement, height: number) {
  const width = Math.max(canvas.parentElement?.clientWidth || 480, 320)
  const ratio = window.devicePixelRatio || 1
  canvas.width = width * ratio
  canvas.height = height * ratio
  canvas.style.width = `${width}px`
  canvas.style.height = `${height}px`
  const context = canvas.getContext('2d')!
  context.setTransform(ratio, 0, 0, ratio, 0, 0)
  context.clearRect(0, 0, width, height)
  return { context, width, height }
}

function drawStackedBar() {
  if (!stackedCanvas.value || !overview.value) return
  const data = overview.value.stackedBar
  const { context: ctx, width, height } = setupCanvas(stackedCanvas.value, 290)
  const pad = { left: 46, right: 20, top: 24, bottom: 42 }
  const chartW = width - pad.left - pad.right
  const chartH = height - pad.top - pad.bottom
  const valueAt = (values: number[], index: number) => values[index] ?? 0
  const totals = data.names.map((_, index) => valueAt(data.phoneCalls, index) + valueAt(data.wechatContacts, index) + valueAt(data.customerVisits, index) + valueAt(data.leadSearches, index))
  const max = Math.max(50, ...totals) * 1.12
  const colors = ['#2f6de0', '#55a3f3', '#24b58a', '#f0ad3d']
  const sets = [data.phoneCalls, data.wechatContacts, data.customerVisits, data.leadSearches]
  stackedHitRegions = []

  ctx.font = '11px Microsoft YaHei'
  for (let i = 0; i <= 4; i++) {
    const y = pad.top + chartH - (chartH * i) / 4
    ctx.strokeStyle = '#edf1f6'
    ctx.lineWidth = 1
    ctx.beginPath(); ctx.moveTo(pad.left, y); ctx.lineTo(width - pad.right, y); ctx.stroke()
    ctx.fillStyle = '#94a0b2'
    ctx.textAlign = 'right'
    ctx.fillText(String(Math.round((max * i) / 4)), pad.left - 9, y + 4)
  }

  const slot = chartW / Math.max(data.names.length, 1)
  const barW = Math.min(54, slot * 0.52)
  data.names.forEach((name, index) => {
    let bottom = pad.top + chartH
    const barLeft = pad.left + slot * index + (slot - barW) / 2
    const barTop = bottom - (totals[index] ?? 0) / max * chartH
    stackedHitRegions.push({ left: barLeft, right: barLeft + barW, top: barTop, bottom, index })
    sets.forEach((set, setIndex) => {
      const barH = (valueAt(set, index) / max) * chartH
      ctx.fillStyle = colors[setIndex] ?? '#2f6de0'
      ctx.fillRect(barLeft, bottom - barH, barW, barH)
      bottom -= barH
    })
    ctx.fillStyle = '#617087'
    ctx.textAlign = 'center'
    ctx.fillText(name, pad.left + slot * index + slot / 2, height - 16)
  })
}

function drawMonthlyLine() {
  if (!lineCanvas.value || !overview.value) return
  const data = overview.value.monthlyLine
  const { context: ctx, width, height } = setupCanvas(lineCanvas.value, 290)
  const pad = { left: 58, right: 24, top: 24, bottom: 42 }
  const chartW = width - pad.left - pad.right
  const chartH = height - pad.top - pad.bottom
  const allValues = data.series.flatMap((series) => series.values)
  const max = Math.max(10000, ...allValues) * 1.12
  const colors = ['#2f6de0', '#ef7a55', '#24a87d', '#8b6de0', '#e6a534']

  ctx.font = '11px Microsoft YaHei'
  for (let i = 0; i <= 4; i++) {
    const y = pad.top + chartH - (chartH * i) / 4
    ctx.strokeStyle = '#edf1f6'
    ctx.beginPath(); ctx.moveTo(pad.left, y); ctx.lineTo(width - pad.right, y); ctx.stroke()
    ctx.fillStyle = '#94a0b2'; ctx.textAlign = 'right'
    ctx.fillText(`${Math.round((max * i) / 40000)}万`, pad.left - 8, y + 4)
  }

  const pointX = (index: number) => pad.left + (data.dates.length <= 1 ? chartW / 2 : (chartW * index) / (data.dates.length - 1))
  lineHitLayout = {
    left: pad.left,
    right: width - pad.right,
    top: pad.top,
    bottom: pad.top + chartH,
    pointXs: data.dates.map((_, index) => pointX(index)),
  }
  data.series.forEach((series, seriesIndex) => {
    const seriesColor = colors[seriesIndex % colors.length] ?? '#2f6de0'
    ctx.strokeStyle = seriesColor
    ctx.lineWidth = 2.4
    ctx.lineJoin = 'round'
    ctx.beginPath()
    series.values.forEach((value, index) => {
      const x = pointX(index)
      const y = pad.top + chartH - (value / max) * chartH
      index === 0 ? ctx.moveTo(x, y) : ctx.lineTo(x, y)
    })
    ctx.stroke()
    series.values.forEach((value, index) => {
      const x = pointX(index)
      const y = pad.top + chartH - (value / max) * chartH
      ctx.fillStyle = '#fff'; ctx.strokeStyle = seriesColor; ctx.lineWidth = 2
      ctx.beginPath(); ctx.arc(x, y, 3.5, 0, Math.PI * 2); ctx.fill(); ctx.stroke()
    })
  })

  const labelStep = Math.max(1, Math.ceil(data.dates.length / 7))
  data.dates.forEach((date, index) => {
    if (index % labelStep !== 0 && index !== data.dates.length - 1) return
    ctx.fillStyle = '#78869a'; ctx.textAlign = 'center'
    ctx.fillText(date, pointX(index), height - 16)
  })
}

function drawCharts() {
  drawStackedBar()
  drawMonthlyLine()
}

function tooltipPosition(x: number, y: number, width: number) {
  return {
    left: Math.max(8, Math.min(x + 14, width - 205)),
    top: Math.max(8, y - 28),
  }
}

function showStackedTooltip(event: PointerEvent) {
  if (!overview.value || !stackedCanvas.value) return
  const rect = stackedCanvas.value.getBoundingClientRect()
  const x = event.clientX - rect.left
  const y = event.clientY - rect.top
  const hit = stackedHitRegions.find((region) => x >= region.left - 7 && x <= region.right + 7 && y >= region.top - 7 && y <= region.bottom + 7)
  if (!hit) {
    stackedTooltip.value.visible = false
    stackedCanvas.value.style.cursor = 'default'
    return
  }

  const data = overview.value.stackedBar
  const index = hit.index
  const phone = data.phoneCalls[index] ?? 0
  const wechat = data.wechatContacts[index] ?? 0
  const visits = data.customerVisits[index] ?? 0
  const leads = data.leadSearches[index] ?? 0
  const position = tooltipPosition(x, y, rect.width)
  stackedTooltip.value = {
    visible: true,
    ...position,
    title: `${data.names[index] ?? '业务员'} · 合计 ${phone + wechat + visits + leads}`,
    items: [
      { label: '电话沟通', value: `${phone} 次`, color: '#2f6de0' },
      { label: '客户微信', value: `${wechat} 次`, color: '#55a3f3' },
      { label: '面访客户', value: `${visits} 次`, color: '#24b58a' },
      { label: '查找名单', value: `${leads} 个`, color: '#f0ad3d' },
    ],
  }
  stackedCanvas.value.style.cursor = 'pointer'
}

function showLineTooltip(event: PointerEvent) {
  if (!overview.value || !lineCanvas.value || !lineHitLayout?.pointXs.length) return
  const rect = lineCanvas.value.getBoundingClientRect()
  const x = event.clientX - rect.left
  const y = event.clientY - rect.top
  if (x < lineHitLayout.left - 10 || x > lineHitLayout.right + 10 || y < lineHitLayout.top - 10 || y > lineHitLayout.bottom + 10) {
    lineTooltip.value.visible = false
    lineCanvas.value.style.cursor = 'default'
    return
  }

  let dateIndex = 0
  let distance = Number.POSITIVE_INFINITY
  lineHitLayout.pointXs.forEach((point, index) => {
    const currentDistance = Math.abs(point - x)
    if (currentDistance < distance) {
      distance = currentDistance
      dateIndex = index
    }
  })
  const data = overview.value.monthlyLine
  const colors = ['#2f6de0', '#ef7a55', '#24a87d', '#8b6de0', '#e6a534']
  const position = tooltipPosition(x, y, rect.width)
  lineTooltip.value = {
    visible: true,
    ...position,
    title: `${data.dates[dateIndex] ?? ''} · 业务金额`,
    items: data.series.map((series, index) => ({
      label: series.name,
      value: new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY', maximumFractionDigits: 0 }).format(series.values[dateIndex] ?? 0),
      color: colors[index % colors.length] ?? '#2f6de0',
    })),
  }
  lineCanvas.value.style.cursor = 'crosshair'
}

function hideStackedTooltip() {
  stackedTooltip.value.visible = false
  if (stackedCanvas.value) stackedCanvas.value.style.cursor = 'default'
}

function hideLineTooltip() {
  lineTooltip.value.visible = false
  if (lineCanvas.value) lineCanvas.value.style.cursor = 'default'
}

async function loadOverview() {
  try {
    overview.value = await apiFetch<Overview>('/api/dashboard/sales-overview')
    await nextTick()
    drawCharts()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '首页数据加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadOverview()
  resizeObserver = new ResizeObserver(drawCharts)
  if (stackedCanvas.value?.parentElement) resizeObserver.observe(stackedCanvas.value.parentElement)
  if (lineCanvas.value?.parentElement) resizeObserver.observe(lineCanvas.value.parentElement)
})

onBeforeUnmount(() => resizeObserver?.disconnect())
</script>

<template>
  <div class="home-page">
    <section class="welcome-banner">
      <div>
        <p class="eyebrow">KEEP MOVING FORWARD</p>
        <h1>你好，{{ session.displayName }}</h1>
        <p>{{ description }}</p>
      </div>
      <div class="banner-seal"><span>进</span><small>看见积累 · 激励成长</small></div>
    </section>

    <section class="section-head">
      <div><h2>今日状态</h2><p>数据来自已提交的业务员日报</p></div>
      <span>{{ loading ? '加载中' : '实时数据' }}</span>
    </section>

    <p v-if="error" class="error-tip">{{ error }}</p>
    <section class="stats-grid">
      <article v-for="card in cards" :key="card.label" class="stat-card panel">
        <div :class="['stat-dot', card.color]"></div>
        <div><span>{{ card.label }}</span><strong>{{ card.value }}</strong><small>{{ card.tip }}</small></div>
      </article>
    </section>

    <section class="chart-grid">
      <article class="chart-panel panel">
        <header><div><span>YESTERDAY</span><h3>昨日工作量领先榜</h3><p>按电话沟通数量筛选前五名，四项工作内容堆叠对比</p></div><b>01</b></header>
        <div class="legend"><i class="phone"></i>电话沟通<i class="wechat"></i>客户微信<i class="visit"></i>面访客户<i class="lead"></i>查找名单</div>
        <div class="canvas-wrap">
          <canvas ref="stackedCanvas" aria-label="昨日业务员四项工作量堆叠柱状图" @pointermove="showStackedTooltip" @pointerleave="hideStackedTooltip"></canvas>
          <div v-show="stackedTooltip.visible" class="chart-tooltip" :style="{ left: `${stackedTooltip.left}px`, top: `${stackedTooltip.top}px` }">
            <strong>{{ stackedTooltip.title }}</strong>
            <span v-for="item in stackedTooltip.items" :key="item.label"><i :style="{ background: item.color }"></i>{{ item.label }}<b>{{ item.value }}</b></span>
          </div>
        </div>
      </article>
      <article class="chart-panel panel">
        <header><div><span>THIS MONTH</span><h3>本月业务走势</h3><p>累计未完成业务金额前五名，每日业务金额趋势</p></div><b>02</b></header>
        <div class="legend line-legend"><template v-for="(series, index) in overview?.monthlyLine.series" :key="series.name"><i :class="`line-${index}`"></i>{{ series.name }}</template></div>
        <div class="canvas-wrap">
          <canvas ref="lineCanvas" aria-label="本月业务金额前五名折线图" @pointermove="showLineTooltip" @pointerleave="hideLineTooltip"></canvas>
          <div v-show="lineTooltip.visible" class="chart-tooltip" :style="{ left: `${lineTooltip.left}px`, top: `${lineTooltip.top}px` }">
            <strong>{{ lineTooltip.title }}</strong>
            <span v-for="item in lineTooltip.items" :key="item.label"><i :style="{ background: item.color }"></i>{{ item.label }}<b>{{ item.value }}</b></span>
          </div>
        </div>
      </article>
    </section>
  </div>
</template>

<style scoped>
.welcome-banner { position: relative; display: flex; overflow: hidden; min-height: 188px; align-items: center; justify-content: space-between; padding: 34px 44px; border-radius: 20px; color: white; background: radial-gradient(circle at 82% 20%, rgba(111,167,255,.42), transparent 23%), linear-gradient(115deg, #173c72, #2563bd); box-shadow: var(--shadow); }
.welcome-banner::after { position: absolute; right: -90px; bottom: -180px; width: 380px; height: 380px; border: 1px solid rgba(255,255,255,.13); border-radius: 50%; content: ''; }
.welcome-banner .eyebrow { color: #98bfff; }
.welcome-banner h1 { margin: 0; font-size: clamp(28px, 4vw, 39px); }
.welcome-banner p:not(.eyebrow) { max-width: 570px; margin: 12px 0 0; color: #c9d9f0; line-height: 1.8; }
.banner-seal { position: relative; z-index: 1; display: grid; width: 122px; height: 122px; flex: 0 0 auto; place-items: center; border: 1px solid rgba(255,255,255,.23); border-radius: 50%; background: rgba(255,255,255,.07); backdrop-filter: blur(5px); }
.banner-seal span { margin-top: 17px; font-family: STKaiti, KaiTi, serif; font-size: 42px; }
.banner-seal small { margin-top: -22px; color: #bbd1f1; font-size: 9px; letter-spacing: .12em; }
.section-head { display: flex; align-items: flex-end; justify-content: space-between; margin: 28px 2px 14px; }
.section-head h2 { margin: 0; color: #24334e; font-size: 17px; }
.section-head p { margin: 5px 0 0; color: #94a0b2; font-size: 11px; }
.section-head > span { padding: 6px 10px; border-radius: 20px; color: #3f69a6; background: #e9f1fd; font-size: 10px; }
.error-tip { padding: 10px 14px; border-radius: 9px; color: #b94848; background: #fff0f0; font-size: 12px; }
.stats-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; }
.stat-card { display: flex; min-height: 112px; align-items: center; gap: 18px; padding: 21px 24px; }
.stat-dot { width: 7px; height: 51px; border-radius: 8px; }
.stat-dot.blue { background: #3977e8; }.stat-dot.amber { background: #f0a12b; }.stat-dot.green { background: #20a878; }.stat-dot.violet { background: #8367d9; }
.stat-card span,.stat-card strong,.stat-card small { display: block; }.stat-card span { color: #748198; font-size: 12px; }.stat-card strong { margin: 5px 0 3px; color: #1e2e49; font-size: 24px; }.stat-card small { color: #a0aabb; font-size: 10px; }
.chart-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; margin-top: 16px; }
.chart-panel { min-width: 0; padding: 24px 24px 18px; }
.chart-panel header { display: flex; align-items: flex-start; justify-content: space-between; padding-bottom: 15px; border-bottom: 1px solid #edf0f5; }
.chart-panel header span { color: #4d78b8; font-size: 9px; font-weight: 800; letter-spacing: .13em; }.chart-panel h3 { margin: 4px 0 3px; color: #253650; font-size: 16px; }.chart-panel header p { margin: 0; color: #96a0b1; font-size: 10px; }.chart-panel header b { color: #dce4ef; font-family: Georgia, serif; font-size: 27px; }
.legend { display: flex; min-height: 40px; align-items: center; flex-wrap: wrap; gap: 7px; color: #7d899c; font-size: 9px; }.legend i { width: 8px; height: 8px; margin-left: 6px; border-radius: 2px; }.legend i:first-child { margin-left: 0; }.phone { background: #2f6de0; }.wechat { background: #55a3f3; }.visit { background: #24b58a; }.lead { background: #f0ad3d; }
.line-legend i { border-radius: 50%; }.line-0 { background:#2f6de0 }.line-1 { background:#ef7a55 }.line-2 { background:#24a87d }.line-3 { background:#8b6de0 }.line-4 { background:#e6a534 }
.canvas-wrap { position: relative; min-width: 0; overflow: hidden; }.canvas-wrap canvas { display: block; max-width: 100%; touch-action: none; }
.chart-tooltip { position: absolute; z-index: 5; width: 190px; padding: 12px 13px; border: 1px solid rgba(255,255,255,.18); border-radius: 10px; color: white; background: rgba(20,35,59,.94); box-shadow: 0 12px 30px rgba(16,35,66,.2); pointer-events: none; backdrop-filter: blur(8px); }
.chart-tooltip strong { display: block; margin-bottom: 8px; padding-bottom: 7px; border-bottom: 1px solid rgba(255,255,255,.13); font-size: 11px; }.chart-tooltip span { display: grid; grid-template-columns: 7px 1fr auto; align-items: center; gap: 7px; margin-top: 6px; color: #c9d5e7; font-size: 9px; }.chart-tooltip span i { width: 7px; height: 7px; border-radius: 2px; }.chart-tooltip span b { color: white; font-weight: 700; }
@media (max-width: 1120px) { .chart-grid { grid-template-columns: 1fr; } }
@media (max-width: 800px) { .stats-grid { grid-template-columns: 1fr; }.stat-card { min-height: 96px; }.welcome-banner { padding: 30px 24px; }.banner-seal { display: none; }.chart-panel { padding: 20px 14px; } }
.welcome-banner { min-height: 145px; border-radius: 3px; background: #3c8dbc; box-shadow: 0 1px 1px rgba(0,0,0,.1); }
.chart-panel, .stat-card { border-radius: 3px; }
</style>
