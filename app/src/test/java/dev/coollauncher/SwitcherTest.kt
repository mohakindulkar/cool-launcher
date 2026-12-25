package dev.coollauncher

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.os.Binder
import android.os.Bundle
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.coollauncher.edge.EdgeBarService
import dev.coollauncher.edge.HandleView
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import rikka.shizuku.Shizuku

/** Stands in for Android's task manager, which the app reaches by reflection. Newest first. */
class FakeTasks {
    @Volatile var open = listOf<Pair<Int, String>>()
    /** What a switch answers, and whether it really happens. */
    @Volatile var answer = 0
    @Volatile var works = true
    val asked = java.util.Collections.synchronizedList(mutableListOf<Int>())

    @Suppress("unused", "UNUSED_PARAMETER")
    fun getRecentTasks(max: Int, flags: Int, user: Int): List<ActivityManager.RecentTaskInfo> {
        Thread.sleep(20)
        return open.map { (id, pkg) -> ActivityManager.RecentTaskInfo().apply { taskId = id; baseActivity = ComponentName(pkg, "$pkg.Main") } }
    }

    @Suppress("unused", "UNUSED_PARAMETER")
    fun startActivityFromRecents(id: Int, options: Bundle?): Int {
        asked += id
        val task = open.firstOrNull { it.first == id } ?: throw IllegalArgumentException("Task $id not found")
        if (works) { open = listOf(task) + (open - task); EdgeBarService.homeInFront = false }
        return answer
    }
}

/** The app switcher against a list of open apps that changes behind its back, driven by touches on the real strip. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-port-420dpi")
class SwitcherTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()
    private val tasks = FakeTasks()
    private lateinit var service: ServiceController<EdgeBarService>
    private val bar get() = service.get()

    @Before fun setUp() {
        shadowOf(ctx.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName, AppOpsManager.MODE_ALLOWED)
        ctx.getSharedPreferences("launcher", 0).edit().clear().commit()
        for (pkg in listOf(ShizukuTasks.SHIZUKU_PACKAGE, "app.a", "app.b", "app.c", SETTINGS)) install(pkg)
        ReflectionHelpers.setStaticField(Shizuku::class.java, "binder", Binder())
        ReflectionHelpers.setStaticField(Shizuku::class.java, "permissionGranted", true)
        ReflectionHelpers.setField(ShizukuTasks, "taskManager", tasks)
        assertEquals(ShizukuState.Ready, ShizukuTasks.state(ctx))
        EdgeBarService.homeInFront = true
        tasks.open = listOf(1 to "app.a", 2 to "app.b")
        service = Robolectric.buildService(EdgeBarService::class.java).create()
        pass(2_000)
    }

    @After fun tearDown() {
        service.destroy()
        EdgeBarService.homeInFront = false
        ReflectionHelpers.setStaticField(Shizuku::class.java, "binder", null)
        ReflectionHelpers.setStaticField(Shizuku::class.java, "permissionGranted", false)
        ReflectionHelpers.setField(ShizukuTasks, "taskManager", null)
    }

    private fun install(pkg: String) = shadowOf(ctx.packageManager).run {
        installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg; name = pkg } })
        val main = ComponentName(pkg, "$pkg.Main")
        addActivityIfNotPresent(main)
        addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    /** The clock here is a fake one, so each step waits for the real thread that reads Recents, or a busy machine would make it look slow. */
    private fun pass(ms: Long) = repeat((ms / 50).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        ReflectionHelpers.getField<ExecutorService>(bar, "switching").submit {}.get()
    }

    private fun touch(action: Int, up: Float) {
        val strip = ReflectionHelpers.getField<HandleView>(bar, "handleView")
        val now = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(now, now, action, 0f, 1000f - up * bar.dp(46f), 0)
        strip.onTouchEvent(e); e.recycle()
    }

    /** Slides [rows] up at a normal speed and holds there. */
    private fun slide(rows: Int) {
        touch(MotionEvent.ACTION_DOWN, 0f)
        repeat(8) { pass(50); touch(MotionEvent.ACTION_MOVE, rows * (it + 1) / 8f + 0.45f * (1 - it / 7f)) }
    }
    private fun letGo() { touch(MotionEvent.ACTION_UP, 0f); pass(3_000) }
    private fun listed() = bar.ui.items.drop(1).map { it.pkg }
    private fun openedByName() = shadowOf(ctx).nextStartedActivity?.component?.packageName

    @Test fun appsOpenedSinceTheLastSlideAreListed() {
        tasks.open = listOf(3 to "app.c", 1 to "app.a", 2 to "app.b")
        val stuck = CountDownLatch(1) // a slow shell command, as on the phone
        ReflectionHelpers.getField<ExecutorService>(bar, "io").execute { stuck.await() }
        slide(1)
        stuck.countDown()
        assertEquals(listOf("app.c", "app.a", "app.b"), listed())
        letGo()
        assertEquals(listOf(1), tasks.asked.toList())
    }

    /** The blade flies only when letting go really opens something. */
    @Test fun theBladeFliesOnlyWhenSomethingOpens() {
        slide(1); letGo(); assertEquals("switched to an app", true, bar.ui.switched)
        assertEquals(false, EdgeBarService.homeInFront)
        slide(0); letGo(); assertEquals("let go on the app you're in", false, bar.ui.switched)
        slide(1); bar.cancelSwitch(); assertEquals("turned into Back", false, bar.ui.switched); letGo()
        tasks.open = emptyList(); pass(200)
        slide(1); letGo(); assertEquals("nothing open", false, bar.ui.switched)
    }

    @Test fun afterClearingRamNothingIsListed() {
        val usage = shadowOf(ctx.getSystemService(UsageStatsManager::class.java))
        for (pkg in listOf("app.a", "app.b", "app.c")) usage.addEvent(pkg, System.currentTimeMillis() - 60_000, Event.ACTIVITY_RESUMED)
        tasks.open = emptyList()
        slide(1); assertEquals(emptyList<String>(), listed()); letGo()
        slide(1); assertEquals("the second slide", emptyList<String>(), listed()); letGo()
        assertNull(openedByName())
    }

    @Test fun anAppClosedAndOpenedAgainStillSwitches() {
        tasks.open = listOf(1 to "app.a", 9 to "app.b")
        slide(1); letGo()
        assertEquals("app.b", tasks.open.first().second)
        assertEquals("it went through the closed one first", listOf(9), tasks.asked.toList())
    }

    @Test fun aSlowCommandDoesNotHoldUpASwitch() {
        val stuck = CountDownLatch(1)
        ReflectionHelpers.getField<ExecutorService>(bar, "io").execute { stuck.await() }
        slide(1); letGo()
        val switched = tasks.asked.toList()
        stuck.countDown()
        assertEquals(listOf(2), switched)
    }

    @Test fun aRefusedSwitchOpensTheAppByName() {
        tasks.works = false; tasks.answer = 102 // START_ABORTED
        slide(1); letGo()
        assertEquals("app.b", openedByName())
    }

    @Test fun aSwitchThatDoesNothingIsNoticed() {
        tasks.works = false
        slide(1); letGo()
        assertEquals("app.b", openedByName())
    }

    /** From home, the top app is already first in the list, so only leaving home shows that it opened. */
    @Test fun openingTheTopAppFromHomeIsNoticedToo() {
        tasks.works = false
        slide(0); letGo()
        assertEquals("app.a", openedByName())
    }

    @Test fun aSwitchThatWorksOpensNothingTwice() {
        slide(1); letGo()
        assertEquals("app.b", tasks.open.first().second)
        assertNull(openedByName())
        EdgeBarService.homeInFront = true; pass(300)
        slide(0); EdgeBarService.homeInFront = true; letGo()
        assertNull("home again, and it was dragged back", openedByName())
    }

    /** Settings answers for "home" on the way out of a restart, but it isn't a launcher. */
    @Test fun settingsIsListed() {
        shadowOf(ctx.packageManager).addIntentFilterForActivity(ComponentName(SETTINGS, "$SETTINGS.Main"), IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) })
        tasks.open = listOf(5 to SETTINGS, 1 to "app.a")
        assertEquals(listOf(SETTINGS, "app.a"), ShizukuTasks.recentTasks(ctx).map { it.packageName })
    }

    private companion object { const val SETTINGS = "com.android.settings" }
}
