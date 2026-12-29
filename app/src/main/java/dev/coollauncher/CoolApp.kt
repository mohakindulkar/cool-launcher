package dev.coollauncher

import android.app.Application
import dev.coollauncher.system.PhoneSetup

/** Shizuku may start this process by itself after a reboot, with no screen or service open to listen for it. */
class CoolApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PhoneSetup.watch(this)
    }
}
