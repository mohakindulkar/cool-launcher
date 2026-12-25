package dev.coollauncher

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.coollauncher.data.Accent
import dev.coollauncher.data.Backup
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.NeonClock
import dev.coollauncher.data.Prefs
import dev.coollauncher.data.SwipeSlot
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A backup is only worth having if it comes back whole, tells nobody your secrets, and can't break the launcher. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()
    private val sp = ctx.getSharedPreferences("launcher", 0)
    private val prefs get() = Prefs(ctx)

    @Before fun clean() { sp.edit().clear().commit() }

    private fun mine() = prefs.apply {
        accent.set(Accent.Ice); clock.set(NeonClock.Stack); ads.set(false)
        setSwipePackage(SwipeSlot.LeftTop, "a.game"); setSwipePackage(SwipeSlot.RightTop, "secret.app")
        setHidden("secret.app", true); setHidden("other.secret", true)
        setGroupOverride("a.game", "Fun"); setGroupOverride("secret.app", "Money")
        groupRenames.set(mapOf("Watch" to "Películas 映画"))
        setFavorites(listOf("a.game/.Main#0", "secret.app/.Main#0")); foodApp.set("other.secret")
        setPurgeRule("secret.app", 1); setPurgeRule("a.game", 2); setGame("other.secret", true); setGame("a.game", true)
        weatherPlace.set("Downtown, Night City|19.07|72.87"); contactsAsked.set(true); permissionsIntroShown.set(true)
    }

    private fun Prefs.everything() = saved().toSortedMap().toString()

    @Test fun everythingComesBackOnANewPhone() {
        val before = mine()
        val want = before.everything()
        val text = Backup.write(before, "0.7.13", forFriend = false)
        sp.edit().clear().putBoolean("city_motion", false).putInt("edge_handle", 2).commit()
        assertTrue(prefs.restore(Backup.read(prefs, text)!!))
        assertEquals(want, prefs.everything())
        assertEquals(mapOf("Watch" to "Películas 映画"), prefs.groupRenames.value)
        assertTrue("a default setting was not put back", prefs.cityMotion.value)
        assertFalse("a new phone has to ask its own questions", prefs.contactsAsked.value || prefs.permissionsIntroShown.value)
    }

    /** Every setting is in the file except the three that belong to one phone, so a new one can't be forgotten. */
    @Test fun nothingIsForgotten() {
        val keys = Regex("""(?:on|text|packages|choice|map|rule)\((?:"([a-z_]+)"|([A-Z][A-Za-z.]+))""")
            .findAll(java.io.File("src/main/java/dev/coollauncher/data/Prefs.kt").readText().substringAfter("// ---- Look ----")).count()
        assertEquals(keys - 3, prefs.saved().size)
    }

    /** The setting is stored by position: old "Groups" becomes the cards, A to Z stays A to Z. */
    @Test fun theOldDrawerSettingStillMeansTheSame() {
        for ((stored, mode) in listOf(null to DrawerMode.Cards, 0 to DrawerMode.Cards, 1 to DrawerMode.AtoZ, 2 to DrawerMode.Signs)) {
            sp.edit().apply { if (stored == null) remove("drawer_mode") else putInt("drawer_mode", stored) }.commit()
            assertEquals(mode, prefs.drawerMode.value)
        }
    }

    @Test fun aFriendsCopyKeepsYourSecrets() {
        val text = Backup.write(mine(), "0.7.13", forFriend = true)
        for (secret in listOf("secret", "Night City", "19.07", "hidden_packages", "vault_lock", "weather_place")) assertFalse("$secret is in there", secret in text)
        assertTrue("a.game" in text)
        // On the friend's phone, their own private things stay as they were.
        sp.edit().clear().commit()
        prefs.apply { setHidden("their.secret", true); weatherPlace.set("Goa|15.5|73.8"); accent.set(Accent.Blood) }
        // Even if someone added a line to the file by hand.
        val b = Backup.read(prefs, text.replace("\"settings\": {", "\"settings\": { \"hidden_packages\": [\"x\"], \"vault_lock\": false,"))!!
        assertTrue(b.forFriend && !b.touchesVault)
        prefs.restore(b)
        assertEquals(setOf("their.secret"), prefs.hiddenPackages.value)
        assertEquals("Goa|15.5|73.8", prefs.weatherPlace.value)
        assertEquals(Accent.Ice, prefs.accent.value)
        assertEquals(mapOf("LeftTop" to "a.game"), prefs.swipePackages.value)
    }

    @Test fun aBrokenFileChangesNothing() {
        val good = Backup.write(mine(), "0.7.13", forFriend = false)
        for (bad in listOf("", "hello", "[]", "{}", good.dropLast(good.length / 3), good.replace("Cool Launcher", "Some App"), good.replace("\"format\": 1", "\"format\": 9"), "\u0000\u0001PNG"))
            assertNull(bad.take(30), Backup.read(prefs, bad))
    }

    /** Android crashes on a stored value of the wrong type, and a launcher that crashes on start is a bricked home screen. */
    @Test fun aTamperedFileCannotStopTheLauncherStarting() {
        val o = JSONObject(Backup.write(mine(), "0.7.13", forFriend = false))
        val s = o.getJSONObject("settings")
        val junk = listOf("text", 7, -1, 999, 1.5, true, 99999999999L, JSONArray(listOf(1, 2)), JSONArray(listOf("x")), JSONArray(listOf(JSONObject.NULL)), JSONObject(), JSONObject.NULL)
        for (value in junk) {
            for (key in s.keys().asSequence().toList()) s.put(key, value)
            s.put("made_up", value)
            Backup.read(prefs, o.toString())?.let { prefs.restore(it) }
            assertNotNull(prefs.everything())
            assertFalse("made_up" in sp)
            sp.edit().clear().commit()
        }
    }
}
