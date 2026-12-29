package dev.coollauncher

import android.app.Application
import android.app.role.RoleManager
import android.content.pm.PackageInfo
import android.os.Binder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.coollauncher.edge.EdgeLog
import dev.coollauncher.edge.ShizukuTasks
import dev.coollauncher.system.PhoneSetup
import java.io.File
import java.lang.reflect.Proxy
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import rikka.shizuku.Shizuku

/** Shell commands with real processes, and what runs after a reboot against a stand-in for Shizuku's service. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ShizukuShellTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()
    private val ran = java.util.Collections.synchronizedList(mutableListOf<String>())
    @Volatile private var says = "com.vivo.appstore:deny"
    @Volatile private var granted = true
    /** Commands naming this fail, and with [dead] none of them get through. */
    @Volatile private var fails = "nothing"
    @Volatile private var dead = false

    private fun sh(cmd: String) = ProcessBuilder("sh", "-c", cmd).start()

    @Before fun setUp() {
        ShadowBuild.setModel("I2301")
        shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = ShizukuTasks.SHIZUKU_PACKAGE })
        val type = Class.forName("moe.shizuku.server.IShizukuService")
        ReflectionHelpers.setStaticField(Shizuku::class.java, "service", Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, m, args ->
            when (m.name) {
                "checkSelfPermission" -> granted
                "newProcess" -> { @Suppress("UNCHECKED_CAST") val cmd = (args[0] as Array<String>).last(); ran += cmd; if (dead) throw android.os.DeadObjectException(); remote(when { " get-" in cmd -> "$says\nexit=0"; fails in cmd -> "java.lang.SecurityException: no\nexit=255"; else -> "exit=0" }) }
                else -> null
            }
        })
        ReflectionHelpers.setStaticField(Shizuku::class.java, "permissionGranted", false)
        ReflectionHelpers.setStaticField(Shizuku::class.java, "binder", Binder())
        ctx.getSharedPreferences("launcher", 0).edit().clear().commit()
        ReflectionHelpers.setStaticField(Shizuku::class.java, "binderReady", false)
        // Shizuku's listeners outlive a test; only this test's app may answer.
        for (f in listOf("RECEIVED_LISTENERS", "PERMISSION_LISTENERS")) ReflectionHelpers.getStaticField<MutableList<Any>>(Shizuku::class.java, f).clear()
        ctx.onCreate()
    }

    @After fun tearDown() {
        for (f in listOf("service", "binder")) ReflectionHelpers.setStaticField(Shizuku::class.java, f, null)
        ReflectionHelpers.setStaticField(Shizuku::class.java, "permissionGranted", false)
    }

    private fun remote(out: String): Any {
        val type = Class.forName("moe.shizuku.server.IRemoteProcess")
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, m, _ ->
            when (m.name) {
                "getInputStream", "getErrorStream" -> ParcelFileDescriptor.open(
                    File.createTempFile("out", null).apply { writeText(if (m.name == "getInputStream") out else "") }, ParcelFileDescriptor.MODE_READ_ONLY)
                "asBinder" -> Binder()
                "waitFor", "exitValue" -> 0
                "alive", "waitForTimeout" -> false
                else -> null
            }
        }
    }

    /** What Shizuku does when its service reaches the app. */
    private fun shizukuStarts() {
        ReflectionHelpers.callStaticMethod<Unit>(Shizuku::class.java, "scheduleBinderReceivedListeners")
        settle()
    }
    /** Until no setup is running any more. */
    private fun settle() = repeat(3) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.getAllStackTraces().keys.filter { it.name == "phone-setup" }.forEach { it.join() }
    }

    private val setup = PhoneSetup.STEPS + PhoneSetup.CHECK
    private fun commands() = ran.map { it.substringBefore(" 2>&1") }

    @Test fun thePhoneIsSetUpOncePerShizukuStart() {
        shizukuStarts()
        assertEquals(setup, commands())
        repeat(3) { PhoneSetup.apply(ctx) }; settle()
        assertEquals("tried again on the same connection", setup.size, ran.size)
        assertTrue(EdgeLog.read(ctx).single().endsWith("V-Appstore offline: com.vivo.appstore:deny"))
        shizukuStarts()
        assertEquals("a new Shizuku start", setup + setup, commands())
    }

    @Test fun otherPhonesAreLeftAlone() {
        ShadowBuild.setModel("I2202")
        shizukuStarts(); PhoneSetup.apply(ctx); settle()
        assertEquals(emptyList<String>(), ran.toList())
        assertEquals(emptyList<String>(), EdgeLog.read(ctx))
    }

    @Test fun aRestartHalfwayNeverMixesTheSteps() {
        repeat(2) { ReflectionHelpers.callStaticMethod<Unit>(Shizuku::class.java, "scheduleBinderReceivedListeners"); shadowOf(Looper.getMainLooper()).idle(); while (ran.size < 2) Thread.sleep(1) }
        settle()
        assertEquals(setup + setup, commands())
    }

    @Test fun oneFailureStopsNothingElse() {
        fails = "READ_PHONE_STATE"; says = "com.vivo.appstore:allow"
        shizukuStarts()
        assertEquals(setup, commands())
        val (check, failed) = EdgeLog.read(ctx)
        assertTrue(check, check.endsWith("V-Appstore NOT offline: com.vivo.appstore:allow"))
        assertTrue(failed, "2 of 7 failed: pm revoke" in failed && "SecurityException" in failed)
    }

    /** V-Appstore must keep running, and only the two apps asked for are ever named. */
    @Test fun theStoreIsNeverStoppedAndNoOtherAppIsTouched() {
        for (c in setup.filter { PhoneSetup.STORE in it }) assertFalse(c, Regex("suspend|force-stop|disable|uninstall|clear|kill").containsMatchIn(c))
        assertEquals(setOf(PhoneSetup.STORE, "com.microsoft.appmanager"), setup.flatMap { Regex("com\\.[a-z.]+").findAll(it).map { m -> m.value } }.toSet())
    }

    @Test fun nothingRunsUntilPermissionIsGranted() {
        granted = false
        shizukuStarts()
        assertEquals(emptyList<String>(), ran.toList())
        assertEquals(emptyList<String>(), EdgeLog.read(ctx))
        granted = true
        ReflectionHelpers.callStaticMethod<Unit>(Shizuku::class.java, "scheduleRequestPermissionResultListener",
            ClassParameter.from(Int::class.java, ShizukuTasks.PERMISSION_CODE), ClassParameter.from(Int::class.java, 0))
        settle()
        assertEquals(setup, commands())
    }

    @Test fun aShizukuThatDiesHalfwayIsOnlyLogged() {
        dead = true
        shizukuStarts()
        assertTrue(EdgeLog.read(ctx).joinToString(), "7 of 7 failed" in EdgeLog.read(ctx)[1])
    }

    /** Two quick taps clear once, and V-Appstore is left alone even if it is on the "always" list. */
    @Test fun clearingRamTwiceRunsOnceAndSkipsTheStore() {
        shadowOf(ctx.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_HOME)
        val vm = LauncherViewModel(ctx)
        vm.prefs.setPurgeRule(PhoneSetup.STORE, 2); vm.prefs.setPurgeRule("some.app", 2)
        val ui = LauncherUi(vm, ctx, View(ctx), CoroutineScope(Dispatchers.Main))
        settle(); ran.clear()
        ui.clearRam(); ui.clearRam()
        repeat(200) { if (ui.purging) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(20) } }
        assertFalse(ui.purging)
        assertEquals(listOf("am force-stop some.app", "am kill-all", "am force-stop com.android.launcher3"), ran.toList())
    }

    /** More than a pipe holds on both sides: it only ends if both are emptied. */
    @Test fun aNoisyCommandStillFinishes() {
        val out = ShizukuTasks.run(8000) { sh("head -c 300000 /dev/zero | tr '\\0' e >&2; head -c 300000 /dev/zero | tr '\\0' o") }
        assertEquals(300000, out?.length)
        assertEquals(null, ShizukuTasks.run(4000) { sh("exit 3") })
    }

    @Test fun aCommandThatHangsIsDestroyed() {
        val p = sh("exec sleep 30")
        assertEquals(null, ShizukuTasks.run(200) { p })
        assertTrue("still running", p.waitFor(3, TimeUnit.SECONDS))
    }

    @Test fun aCommandThatStartsTooLateIsDestroyedToo() {
        val gate = CountDownLatch(1); val p = sh("exec sleep 30")
        assertEquals(null, ShizukuTasks.run(200) { while (gate.count > 0) runCatching { gate.await() }; p })
        assertTrue(p.isAlive)
        gate.countDown()
        assertTrue("still running", p.waitFor(3, TimeUnit.SECONDS))
        assertFalse(p.isAlive)
    }
}
