package com.beimusheng.monitor.data.repository

import android.content.Context
import com.beimusheng.monitor.domain.model.DailyMonitorSummary

/** 第一版本地实现：只保存用户是否主动开启监控，不采集或上传任何内容。 */
class LocalMonitoringRepository(context: Context) : MonitoringRepository {
    private val preferences = context.getSharedPreferences("monitor_settings", Context.MODE_PRIVATE)

    /** 读取上次用户保存的开启状态。 */
    override fun isMonitoringEnabled(): Boolean = preferences.getBoolean(KEY_MONITORING_ENABLED, false)

    /** 保存用户主动选择的开启状态。 */
    override fun setMonitoringEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_MONITORING_ENABLED, enabled).apply()
    }

    /** 返回首页汇总。真实统计会在后续替换为数据表查询。 */
    override fun getTodaySummary(): DailyMonitorSummary = DailyMonitorSummary()

    private companion object {
        const val KEY_MONITORING_ENABLED = "monitoring_enabled"
    }
}
