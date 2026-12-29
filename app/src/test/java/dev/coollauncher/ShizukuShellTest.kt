package dev.coollauncher

import android.app.Application
import android.content.pm.PackageInfo
import android.os.Binder
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.coollauncher.edge.EdgeLog
import dev.coollauncher.edge.ShizukuTasks
import dev.coollauncher.system.StoreBlock
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import rikka.shizuku.Shizuku

/** Shell commands with real processes, and the V-Appstore block against a stand-in for Shizuku's service. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ShizukuShellTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()
    private val ran = java.util.Collections.synchronizedList(mutableListOf<String>())
    @Volatile private var says = "com.vivo.appstore:deny"
    @Volatile private var granted = true

    private fun sh(cmd: String) = ProcessBuilder("sh", "-c", cmd).start()

    @Before fun setUp() {
        shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = ShizukuTasks.SHIZUKU_PACKAGE })
        val type = Class.forName("moe.shizuku.server.IShizukuService")
        ReflectionHelpers.setStaticField(Shizuku::class.java, "service", Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, m, args ->
            when (m.name) {
                "checkSelfPermission" -> granted
                "newProcess" -> { @Suppress("UNCHECKED_CAST") val cmd = (args[0] as Array<String>).last(); ran += cmd; remote(if (" get-" in cmd) says else "") }
                else -> null
            }
        })
        ReflectionHelpers.setStaticField(Shizuku::class.java, "permissionGranted", false)
        ReflectionHelpers.setStaticField(Shizuku::class.java, "binder", Binder())
        ctx.getSharedPreferences("launcher", 0).edit().clear().commit()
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
    private fun settle() = repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }

    private val block = listOf(
        "cmd connectivity set-chain3-enabled true",
        "cmd connectivity set-package-networking-enabled false com.vivo.appstore",
        "cmd connectivity get-package-networking-enabled com.vivo.appstore",
    )

    @Test fun theStoreIsBlockedOncePerShizukuStart() {
        shizukuStarts()
        assertEquals(block, ran.toList())
        repeat(3) { StoreBlock.apply(ctx) }; settle()
        assertEquals("tried again on the same connection", 3, ran.size)
        assertEquals(emptyList<String>(), EdgeLog.read(ctx))
        shizukuStarts()
        assertEquals("a new Shizuku start", block + block, ran.toList())
    }

    @Test fun aBlockThatDoesNotHoldIsLoggedAndLeftAlone() {
        says = "com.vivo.appstore:allow"
        shizukuStarts(); settle()
        assertEquals(3, ran.size)
        assertTrue(EdgeLog.read(ctx).single().endsWith("V-Appstore NOT blocked: com.vivo.appstore:allow"))
    }

    @Test fun nothingRunsUntilPermissionIsGranted() {
        granted = false
        shizukuStarts()
        assertEquals(emptyList<String>(), ran.toList())
        granted = true
        ReflectionHelpers.callStaticMethod<Unit>(Shizuku::class.java, "scheduleRequestPermissionResultListener",
            ClassParameter.from(Int::class.java, ShizukuTasks.PERMISSION_CODE), ClassParameter.from(Int::class.java, 0))
        settle()
        assertEquals(block, ran.toList())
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
