import { createRouter, createWebHistory } from 'vue-router'
import { getSession, homePathForRole } from '@/services/auth'
import type { UserRole } from '@/types/auth'
import DashboardLayout from '@/layouts/DashboardLayout.vue'
import LoginView from '@/views/LoginView.vue'
import HomeView from '@/views/HomeView.vue'
import ReportUploadView from '@/views/ReportUploadView.vue'
import SalesHistoryView from '@/views/SalesHistoryView.vue'
import ManagerReportUploadView from '@/views/ManagerReportUploadView.vue'
import ReportsView from '@/views/ReportsView.vue'
import BusinessOverviewView from '@/views/BusinessOverviewView.vue'
import BusinessManagementView from '@/views/BusinessManagementView.vue'
import ChangePasswordView from '@/views/ChangePasswordView.vue'
import EmployeeManagementView from '@/views/EmployeeManagementView.vue'
import DepartmentManagementView from '@/views/DepartmentManagementView.vue'
import DepartmentEmployeesView from '@/views/DepartmentEmployeesView.vue'
import WeeklyBusinessView from '@/views/WeeklyBusinessView.vue'
import PeriodReviewView from '@/views/PeriodReviewView.vue'


const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/login' },
    { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
    {
      path: '/sales',
      component: DashboardLayout,
      meta: { roles: ['SALESPERSON'] satisfies UserRole[] }, // 看看角色是否满足
      children: [
        { path: '', redirect: '/sales/home' },
        { path: 'home', component: HomeView, meta: { title: '首页' } },
        { path: 'upload-report', component: ReportUploadView, meta: { title: '上传日报' } },
        { path: 'history-reports', component: SalesHistoryView, meta: { title: '我的历史日报' } },
        { path: 'business-management', component: BusinessManagementView, meta: { title: '业务管理' } },
        { path: 'change-password', component: ChangePasswordView, meta: { title: '修改密码' } },
      ],
    },
    {
      path: '/manager',
      component: DashboardLayout,
      meta: { roles: ['MANAGER'] satisfies UserRole[] },
      children: [
        { path: '', redirect: '/manager/home' },
        { path: 'home', component: HomeView, meta: { title: '首页' } },
        { path: 'upload-report', component: ManagerReportUploadView, meta: { title: '上传日报' } },
        { path: 'department-reports', component: ReportsView, meta: { title: '查看部门日报' } },
        { path: 'business', component: BusinessOverviewView, meta: { title: '查看部门业务' } },
        { path: 'department-employees', component: DepartmentEmployeesView, meta: { title: '所属部门员工' } },
        { path: 'change-password', component: ChangePasswordView, meta: { title: '修改密码' } },
      ],
    },
    {
      path: '/general-manager',
      component: DashboardLayout,
      meta: { roles: ['GENERAL_MANAGER'] satisfies UserRole[] },
      children: [
        { path: '', redirect: '/general-manager/home' },
        { path: 'home', component: HomeView, meta: { title: '首页' } },
        { path: 'reports', component: ReportsView, meta: { title: '查看日报' } },
        { path: 'period-review', component: PeriodReviewView, meta: { title: '周报总评' } },
        { path: 'weekly-business', component: WeeklyBusinessView, meta: { title: '查看周报' } },
        { path: 'business', component: BusinessOverviewView, meta: { title: '查看业务情况' } },
        { path: 'employees', component: EmployeeManagementView, meta: { title: '员工管理' } },
        { path: 'departments', component: DepartmentManagementView, meta: { title: '部门管理' } },
        { path: 'change-password', component: ChangePasswordView, meta: { title: '修改密码' } },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach((to) => {
  const session = getSession()

  if (to.meta.public) {
    return session ? homePathForRole(session.role) : true
  }

  if (!session) return { name: 'login', query: { redirect: to.fullPath } }

  const roles = to.matched.flatMap((record) => (record.meta.roles || []) as UserRole[])
  if (roles.length && !roles.includes(session.role)) return homePathForRole(session.role)

  return true
})

export default router
