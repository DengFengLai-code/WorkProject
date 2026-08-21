package com.beimusheng.monitor.ui.dashboard

import com.beimusheng.monitor.domain.model.DailyMonitorSummary

/**
 * 首页需要展示的全部状态。
 *
 * UI 只读取这个对象，不直接读取 SharedPreferences、权限或服务，
 * 这样后续接入正式数据源时不会把业务逻辑散落在 Activity 中。
 */
data class DashboardUiState(
    val monitoringEnabled: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val summary: DailyMonitorSummary = DailyMonitorSummary()
)
