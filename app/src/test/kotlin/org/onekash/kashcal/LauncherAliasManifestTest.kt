package org.onekash.kashcal

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.ui.appicon.DayIcons
import org.onekash.kashcal.ui.appicon.LauncherAliases
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Checks the launcher activity-aliases in the manifest: every alias the icon switch toggles
 * exists under the component name the switch uses, only the default one is enabled at install,
 * each carries the long-press shortcuts, the day aliases read "Calendar" while the default one
 * keeps the app label, and each day alias shows its own day icon.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherAliasManifestTest {

    private val context = RuntimeEnvironment.getApplication()
    private val pm: PackageManager = context.packageManager
    private val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_META_DATA

    private fun info(suffix: String) =
        pm.getActivityInfo(LauncherAliases.componentName(context, suffix), flags)

    @Test
    fun `alias components pair the application id with the package the classes are in`() {
        assertNotEquals("the two packages differ", CODE_PACKAGE, context.packageName)
        assertEquals(
            ComponentName(context.packageName, "$CODE_PACKAGE.MainActivityDay7"),
            LauncherAliases.componentName(context, ".MainActivityDay7"),
        )
    }

    @Test
    fun `every alias exists and only the default alias is enabled at install`() {
        LauncherAliases.ALL.forEach { suffix ->
            assertEquals(
                "$suffix enabled at install",
                suffix == ".MainActivityDefault",
                info(suffix).enabled,
            )
        }
    }

    @Test
    fun `every alias carries the app shortcuts`() {
        LauncherAliases.ALL.forEach { suffix ->
            assertEquals(
                "$suffix shortcuts",
                R.xml.shortcuts,
                info(suffix).metaData?.getInt("android.app.shortcuts"),
            )
        }
    }

    @Test
    fun `day aliases read Calendar, the default one the app name`() {
        val appName = context.getString(R.string.app_name)
        val calendar = context.getString(R.string.app_icon_label_calendar)
        LauncherAliases.ALL.forEach { suffix ->
            val expected = if (suffix in LauncherAliases.DAYS) calendar else appName
            assertEquals("$suffix label", expected, info(suffix).loadLabel(pm).toString())
        }
    }

    @Test
    fun `each day alias shows that day's icon`() {
        (1..31).forEach { day ->
            assertEquals("day $day icon", DayIcons.mipmapFor(day), info(".MainActivityDay$day").icon)
        }
    }

    @Test
    fun `every alias is a launcher entry once enabled`() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val names = pm.queryIntentActivities(intent, PackageManager.MATCH_DISABLED_COMPONENTS)
            .filter { it.activityInfo.packageName == context.packageName }
            .map { it.activityInfo.name }
            .toSet()
        LauncherAliases.ALL.forEach { suffix ->
            assertTrue("$suffix resolves MAIN + LAUNCHER", CODE_PACKAGE + suffix in names)
        }
    }

    private companion object {
        /** The namespace, which the manifest puts before a name that starts with a dot. */
        const val CODE_PACKAGE = "org.onekash.kashcal"
    }
}
