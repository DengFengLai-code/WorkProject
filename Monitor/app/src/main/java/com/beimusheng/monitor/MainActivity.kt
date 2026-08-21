package com.beimusheng.monitor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.IdRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import com.beimusheng.monitor.ui.dashboard.DashboardUiState
import com.beimusheng.monitor.ui.dashboard.DashboardViewModel

/** 应用首页：只负责展示状态、接收用户操作，不放采集规则或存储逻辑。 */
class MainActivity : AppCompatActivity() {
    private lateinit var viewModel: DashboardViewModel

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissionState(this) }

    /** 创建界面、绑定按钮，并开始观察界面状态。 */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        viewModel = ViewModelProvider(this)[DashboardViewModel::class.java]
        bindActions()
        observeDashboard()
        viewModel.refreshPermissionState(this)
    }

    /** 用户从系统授权页返回后，刷新授权状态。 */
    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) viewModel.refreshPermissionState(this)
    }

    /** 把按钮操作交给 ViewModel，保持 Activity 仅作为界面入口。 */
    private fun bindActions() {
        findViewById<Button>(R.id.button_toggle_monitoring).setOnClickListener {
            requestNotificationPermissionIfNeeded()
            viewModel.toggleMonitoring(this)
        }
        findViewById<Button>(R.id.button_open_usage_settings).setOnClickListener {
            viewModel.openUsageAccessSettings(this)
        }
    }

    /** Android 13+ 首次启动前台通知时，向用户申请通知权限。 */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** 将 ViewModel 产生的状态渲染到页面。 */
    private fun observeDashboard() {
        viewModel.uiState.observe(this) { render(it) }
    }

    /** 根据当前状态更新文字、按钮和统计卡片。 */
    private fun render(state: DashboardUiState) {
        findViewById<TextView>(R.id.text_monitor_status).text = getString(
            if (state.monitoringEnabled) R.string.monitoring_running else R.string.monitoring_stopped
        )
        findViewById<Button>(R.id.button_toggle_monitoring).text = getString(
            if (state.monitoringEnabled) R.string.stop_monitoring else R.string.start_monitoring
        )
        findViewById<TextView>(R.id.text_usage_access_status).text = getString(
            if (state.usageAccessGranted) R.string.usage_access_granted else R.string.usage_access_not_granted
        )
        findViewById<Button>(R.id.button_open_usage_settings).visibility =
            if (state.usageAccessGranted) View.GONE else View.VISIBLE
        renderStat(R.id.stat_work, R.id.stat_work_value, getString(R.string.stat_work_time), state.summary.workMinutes)
        renderStat(R.id.stat_idle, R.id.stat_idle_value, getString(R.string.stat_idle_time), state.summary.idleMinutes)
        renderStat(R.id.stat_events, R.id.stat_events_value, getString(R.string.stat_event_count), state.summary.reviewEvents)
    }

    /** 填充一张统计卡片的标题和值。 */
    private fun renderStat(@IdRes cardId: Int, @IdRes valueId: Int, title: String, value: Int) {
        findViewById<View>(cardId).findViewById<TextView>(R.id.stat_title).text = title
        findViewById<View>(cardId).findViewById<TextView>(valueId).text = when (valueId) {
            R.id.stat_events_value -> getString(R.string.stat_events_format, value)
            else -> getString(R.string.stat_minutes_format, value)
        }
    }
}
