package com.dicar.vehicle

import android.app.Application
import android.content.Context
import com.dicar.vehicle.data.SettingsStore
import com.dicar.vehicle.data.VehicleRepository
import com.dicar.vehicle.data.hardware.HardwareInspector
import com.dicar.vehicle.data.hardware.HardwareMonitor
import com.dicar.vehicle.data.source.bydauto.BydAutoDataSource
import com.dicar.vehicle.data.source.bydauto.BydAutoProbe
import com.dicar.vehicle.data.source.bydauto.adb.AdbTransport
import com.dicar.vehicle.data.source.diplus.DiPlusDataSource
import com.dicar.vehicle.data.source.mock.MockDataSource
import com.dicar.vehicle.data.update.UpdateChecker

class VehicleApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        AppLanguage.apply(this)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLanguage.apply(this)
    }

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency injection; the app does not use Hilt or Koin. */
class AppContainer(context: Context) {
    val settings = SettingsStore(context)
    private val adbTransport = AdbTransport(context)
    private val bydAuto = BydAutoDataSource(context, adbTransport)
    val repository = VehicleRepository(
        context = context.applicationContext,
        settings = settings,
        sources = listOf(bydAuto, DiPlusDataSource(context.applicationContext), MockDataSource(context.applicationContext)),
    )
    val remote = com.dicar.vehicle.data.remote.RemoteConnector(context.applicationContext, repository)
    val probe = BydAutoProbe(context) { bydAuto.acquireAccess() }
    val updateChecker = UpdateChecker(context = context.applicationContext, currentVersion = BuildConfig.VERSION_NAME)
    val hardwareInspector = HardwareInspector(context)
    // Stateful: utilization requires the difference between consecutive /proc/stat samples, so share one instance.
    val hardwareMonitor = HardwareMonitor(context)
}

val Context.appContainer: AppContainer
    get() = (applicationContext as VehicleApp).container
