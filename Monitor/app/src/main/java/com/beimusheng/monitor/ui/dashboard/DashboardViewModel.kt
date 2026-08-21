package com.beimusheng.monitor.ui.dashboard

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.beimusheng.monitor.core.permission.UsageAccessNavigator
import com.beimusheng.monitor.data.repository.LocalMonitoringRepository
import com.beimusheng.monitor.data.repository.MonitoringRepository
import com.beimusheng.monitor.monitoring.service.MonitoringForegroundService

/**
 * 首页的状态协调器。
 *
 * 它负责把本地设置、系统授权和前台服务的状态组合成页面可直接显示的数据。
 * 当前版本只保存用户是否明确开启服务；不采集屏幕、聊天内容或键盘输入。
 */
class DashboardViewModel : ViewModel() {
    private lateinit var appContext: Context
    private lateinit var repository: MonitoringRepository

    private val mutableUiState = MutableLiveData(DashboardUiState())

    /** 供 Activity 观察的只读页面状态。 */
    val uiState: LiveData<DashboardUiState> = mutableUiState

    /**
     * 重新读取系统授权和本地保存的开关状态。
     * 在页面首次打开、从系统设置返回以及用户点击开关后调用。
     */
    fun refreshPermissionState(context: Context) {
        ensureInitialized(context)
        publishState()
    }

    /**
     * 切换用户主动开启的监控服务。
     * 若没有“使用情况访问”授权则不启动服务，仍保留清晰的授权提示。
     */
    fun toggleMonitoring(context: Context) {
        ensureInitialized(context)
        val shouldEnable = !repository.isMonitoringEnabled()
        if (shouldEnable && !UsageAccessNavigator.hasUsageAccess(appContext)) {
            publishState()
            return
        }
        repository.setMonitoringEnabled(shouldEnable)
        if (shouldEnable) MonitoringForegroundService.start(appContext)
        else MonitoringForegroundService.stop(appContext)
        publishState()
    }

    /** 打开 Android 系统的“使用情况访问”授权页面。 */
    fun openUsageAccessSettings(context: Context) {
        ensureInitialized(context)
        UsageAccessNavigator.openSettings(appContext)
    }

    /** 首次使用时创建依赖，确保统一使用应用级 Context。 */
    private fun ensureInitialized(context: Context) {
        if (::repository.isInitialized) return
        appContext = context.applicationContext
        repository = LocalMonitoringRepository(appContext)
    }

    /** 将当前仓库和授权状态汇总后发布给界面。 */
    private fun publishState() {
        mutableUiState.value = DashboardUiState(
            monitoringEnabled = repository.isMonitoringEnabled(),
            usageAccessGranted = UsageAccessNavigator.hasUsageAccess(appContext),
            summary = repository.getTodaySummary()
        )
    }
}
