<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getSession, logout } from '@/services/auth'

const route = useRoute()
const router = useRouter()
const session = getSession()!
const sidebarOpen = ref(false)

const menus = computed(() => {
  const home = { label: '首页', icon: '首', path: `/${roleSlug.value}/home` }
  if (session.role === 'GENERAL_MANAGER') {
    return [
      home,
      { label: '查看日报', icon: '报', path: '/general-manager/reports' },
      { label: '周报总评', icon: '评', path: '/general-manager/period-review' },
      { label: '查看周报', icon: '周', path: '/general-manager/weekly-business' },
      { label: '查看业务情况', icon: '业', path: '/general-manager/business' },
      { label: '员工管理', icon: '人', path: '/general-manager/employees' },
      { label: '部门管理', icon: '部', path: '/general-manager/departments' },
      { label: '修改密码', icon: '锁', path: '/general-manager/change-password' },
    ]
  }
  if (session.role === 'SALESPERSON') {
    return [
      home,
      { label: '上传日报', icon: '报', path: '/sales/upload-report' },
      { label: '历史日报', icon: '历', path: '/sales/history-reports' },
      { label: '业务管理', icon: '业', path: '/sales/business-management' },
      { label: '修改密码', icon: '锁', path: '/sales/change-password' },
    ]
  }
  return [
    home,
    { label: '上传日报', icon: '报', path: `/${roleSlug.value}/upload-report` },
    { label: '查看部门日报', icon: '览', path: '/manager/department-reports' },
    { label: '查看部门业务', icon: '业', path: '/manager/business' },
    { label: '所属部门员工', icon: '人', path: '/manager/department-employees' },
    { label: '修改密码', icon: '锁', path: '/manager/change-password' },
  ]
})

const roleSlug = computed(() => {
  if (session.role === 'SALESPERSON') return 'sales'
  if (session.role === 'MANAGER') return 'manager'
  return 'general-manager'
})

const today = new Intl.DateTimeFormat('zh-CN', {
  month: 'long',
  day: 'numeric',
  weekday: 'long',
}).format(new Date())

function signOut() {
  logout()
  router.replace('/login')
}

function closeSidebar() {
  sidebarOpen.value = false
}
</script>

<template>
  <div class="app-shell">
    <button class="mobile-mask" :class="{ visible: sidebarOpen }" aria-label="关闭菜单" @click="closeSidebar" />
    <aside class="sidebar" :class="{ open: sidebarOpen }">
      <div class="brand">
        <div class="brand-mark"><span>日</span></div>
        <div>
          <strong>日报管理</strong>
          <small>DAILY REPORT</small>
        </div>
      </div>

      <div class="role-card">
        <span>当前工作台</span>
        <strong>{{ session.roleName }}</strong>
      </div>

      <nav class="side-nav" aria-label="主菜单">
        <p>功能菜单</p>
        <RouterLink
          v-for="item in menus"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          @click="closeSidebar"
        >
          <span class="nav-icon">{{ item.icon }}</span>
          <span>{{ item.label }}</span>
          <i>›</i>
        </RouterLink>
      </nav>

      <div class="sidebar-footer">
        <div class="mini-avatar">{{ session.displayName.slice(0, 1) }}</div>
        <div class="identity">
          <strong>{{ session.displayName }}</strong>
          <span>{{ session.username }}</span>
        </div>
        <button title="退出登录" aria-label="退出登录" @click="signOut">退出</button>
      </div>
    </aside>

    <main class="workspace">
      <header class="topbar">
        <button class="menu-toggle" aria-label="打开菜单" @click="sidebarOpen = true">☰</button>
        <div>
          <span class="breadcrumb">工作台 / {{ route.meta.title }}</span>
          <strong>{{ route.meta.title }}</strong>
        </div>
        <div class="topbar-right">
          <span class="date-chip">{{ today }}</span>
          <div class="avatar">{{ session.displayName.slice(0, 1) }}</div>
          <button class="topbar-signout" title="退出登录" @click="signOut">退出</button>
        </div>
      </header>
      <section class="page-content">
        <RouterView />
      </section>
    </main>
  </div>
</template>

<style scoped>
.app-shell { min-height: 100vh; background: var(--canvas); }
.sidebar { position: fixed; z-index: 20; inset: 0 auto 0 0; display: flex; width: 252px; flex-direction: column; padding: 26px 18px 18px; color: #dce8ff; background: linear-gradient(180deg, #102d59 0%, #0c2347 100%); }
.brand { display: flex; align-items: center; gap: 12px; padding: 0 8px 25px; }
.brand-mark { display: grid; width: 40px; height: 40px; place-items: center; border: 1px solid rgba(255,255,255,.22); border-radius: 12px; background: linear-gradient(145deg, #4285ff, #1e5bc7); box-shadow: 0 8px 20px rgba(0,0,0,.18); color: white; font-weight: 800; }
.brand strong { display: block; color: white; font-size: 17px; letter-spacing: .08em; }
.brand small { display: block; margin-top: 2px; color: #88a9d6; font-size: 9px; letter-spacing: .16em; }
.role-card { margin: 0 5px 25px; padding: 14px 16px; border: 1px solid rgba(255,255,255,.09); border-radius: 12px; background: rgba(255,255,255,.06); }
.role-card span, .role-card strong { display: block; }
.role-card span { margin-bottom: 3px; color: #86a6d1; font-size: 11px; }
.role-card strong { color: #fff; font-size: 15px; }
.side-nav p { margin: 0 12px 10px; color: #6f91c0; font-size: 11px; letter-spacing: .12em; }
.nav-item { display: flex; align-items: center; gap: 12px; min-height: 50px; margin-bottom: 6px; padding: 0 12px; border-radius: 11px; color: #a9bee0; font-size: 14px; transition: .18s ease; }
.nav-item:hover { color: white; background: rgba(255,255,255,.07); }
.nav-item.router-link-active { color: white; background: #2563eb; box-shadow: 0 9px 22px rgba(13, 67, 171, .38); }
.nav-icon { display: grid; width: 28px; height: 28px; place-items: center; border-radius: 8px; background: rgba(255,255,255,.09); font-size: 12px; font-weight: 700; }
.nav-item i { margin-left: auto; font-size: 20px; font-style: normal; opacity: .55; }
.sidebar-footer { display: flex; align-items: center; gap: 10px; margin-top: auto; padding: 15px 8px 2px; border-top: 1px solid rgba(255,255,255,.1); }
.mini-avatar, .avatar { display: grid; place-items: center; border-radius: 50%; font-weight: 700; }
.mini-avatar { width: 34px; height: 34px; color: #173a70; background: #dce9ff; }
.identity { min-width: 0; flex: 1; }
.identity strong, .identity span { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.identity strong { color: white; font-size: 13px; }
.identity span { color: #7899c6; font-size: 10px; }
.sidebar-footer button { padding: 6px; color: #8eabd1; background: transparent; cursor: pointer; font-size: 11px; }
.workspace { min-height: 100vh; margin-left: 252px; }
.topbar { display: flex; height: 78px; align-items: center; justify-content: space-between; padding: 0 34px; border-bottom: 1px solid var(--line); background: rgba(255,255,255,.9); backdrop-filter: blur(14px); }
.breadcrumb { display: block; margin-bottom: 3px; color: #8c98ab; font-size: 11px; }
.topbar strong { color: #243552; font-size: 16px; }
.topbar-right { display: flex; align-items: center; gap: 16px; }
.date-chip { padding: 8px 13px; border: 1px solid var(--line); border-radius: 9px; color: #63708a; background: white; font-size: 12px; }
.avatar { width: 36px; height: 36px; color: white; background: linear-gradient(145deg, #3d7df2, #1d51ac); }
.page-content { padding: 32px 34px 50px; }
.menu-toggle, .mobile-mask { display: none; }
@media (max-width: 780px) {
  .sidebar { transform: translateX(-100%); transition: transform .22s ease; }
  .sidebar.open { transform: translateX(0); }
  .workspace { margin-left: 0; }
  .mobile-mask.visible { position: fixed; z-index: 15; inset: 0; display: block; background: rgba(8,25,51,.45); }
  .menu-toggle { display: inline-grid; width: 38px; height: 38px; place-items: center; margin-right: 12px; border-radius: 9px; color: #29456f; background: #edf3fc; cursor: pointer; }
  .topbar { justify-content: flex-start; padding: 0 18px; }
  .topbar-right { margin-left: auto; }
  .date-chip { display: none; }
  .page-content { padding: 24px 18px 40px; }
}

/* AdminLTE-inspired shell: compact blue header, dark navigation and flat content boxes. */
.app-shell { background: #ecf0f5; }
.sidebar { width: 230px; padding: 0; color: #b8c7ce; background: #222d32; box-shadow: 2px 0 4px rgba(0,0,0,.08); }
.brand { height: 50px; gap: 8px; padding: 0 15px; background: #367fa9; }
.brand-mark { width: 30px; height: 30px; border: 0; border-radius: 3px; background: rgba(255,255,255,.14); box-shadow: none; font-size: 12px; }
.brand strong { font-size: 15px; letter-spacing: .03em; }
.brand small { color: #d8e8f1; font-size: 8px; }
.role-card { margin: 15px 15px 8px; padding: 10px 12px; border: 0; border-left: 3px solid #3c8dbc; border-radius: 0; background: #1e282c; }
.role-card span { color: #8fa6af; font-size: 10px; }.role-card strong { font-size: 13px; }
.side-nav p { margin: 16px 15px 5px; color: #78909c; font-size: 10px; letter-spacing: .08em; }
.nav-item { min-height: 42px; margin: 0; padding: 0 15px; border-radius: 0; color: #b8c7ce; font-size: 13px; }
.nav-item:hover { color: #fff; background: #1e282c; }.nav-item.router-link-active { color: #fff; background: #1e282c; box-shadow: inset 3px 0 0 #3c8dbc; }
.nav-icon { width: 24px; height: 24px; border-radius: 2px; background: transparent; font-size: 11px; }.nav-item i { font-size: 16px; opacity: .6; }
.sidebar-footer { padding: 12px 15px 15px; border-top: 1px solid #37474f; }.mini-avatar { width: 30px; height: 30px; border-radius: 50%; color: #fff; background: #3c8dbc; }.identity strong { font-size: 12px; }.identity span { color: #91a4ac; }.sidebar-footer button { color: #9fb2ba; }
.workspace { margin-left: 230px; }.topbar { height: 50px; padding: 0 15px; border-bottom: 0; color: #fff; background: #3c8dbc; box-shadow: 0 1px 2px rgba(0,0,0,.12); }.breadcrumb { color: rgba(255,255,255,.72); font-size: 10px; }.topbar strong { color: #fff; font-size: 14px; }.date-chip { padding: 6px 10px; border: 1px solid rgba(255,255,255,.24); border-radius: 3px; color: #fff; background: rgba(255,255,255,.12); font-size: 11px; }.avatar { width: 30px; height: 30px; background: #2f739b; font-size: 12px; }
.topbar-signout { padding: 5px 10px; border-left: 1px solid rgba(255,255,255,.22); color: rgba(255,255,255,.9); background: transparent; cursor: pointer; font-size: 11px; }.topbar-signout:hover { color: #fff; background: rgba(255,255,255,.1); }.sidebar-footer > button { display: none; }
.page-content { padding: 20px 20px 35px; }.page-title { color: #333; font-size: 26px; }.page-subtitle { color: #777; font-size: 13px; }.eyebrow { color: #3c8dbc; font-size: 11px; }
@media (max-width: 780px) { .sidebar { width: 230px; }.workspace { margin-left: 0; }.topbar { height: 50px; }.page-content { padding: 15px; } }
</style>
