package com.beimusheng.monitor.data.repository

import com.beimusheng.monitor.domain.model.DailyMonitorSummary

/** 定义监控设置与汇总数据的读取方式，方便后续替换成数据库或服务端。 */
interface MonitoringRepository {
    fun isMonitoringEnabled(): Boolean
    fun setMonitoringEnabled(enabled: Boolean)
    fun getTodaySummary(): DailyMonitorSummary
}
