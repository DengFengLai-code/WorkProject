package com.beimusheng.monitor.domain.model

/** 监控首页展示的当日汇总数据；第一版仅使用本地占位数据。 */
data class DailyMonitorSummary(
    val workMinutes: Int = 0,
    val idleMinutes: Int = 0,
    val reviewEvents: Int = 0
)
