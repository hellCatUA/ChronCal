package org.onekash.kashcal

import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.reminder.device.DeviceCalendarReminderNotificationManager
import org.onekash.kashcal.reminder.device.DeviceCalendarReminderScheduler
import org.onekash.kashcal.reminder.notification.ReminderNotificationManager
import org.onekash.kashcal.reminder.scheduler.ReminderScheduler
import org.onekash.kashcal.sync.adapter.KashCalAuthenticator
import org.onekash.kashcal.sync.adapter.KashCalContactsAuthenticator
import org.onekash.kashcal.testutil.KotlinSourceText
import org.onekash.kashcal.testutil.resolveProjectRoot
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * Checks that every name ChronCal registers with Android is its own, so it installs and runs next
 * to KashCal, which it is built from. The code keeps KashCal's package names; the application id
 * and everything Android treats as global to the device do not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppIdentityTest {

    private val context = RuntimeEnvironment.getApplication()
    private val pm: PackageManager = context.packageManager
    private val packageInfo = pm.getPackageInfo(
        context.packageName,
        PackageManager.GET_PROVIDERS or PackageManager.GET_PERMISSIONS or PackageManager.MATCH_DISABLED_COMPONENTS,
    )

    @Test
    fun `the application id is ChronCal's`() {
        assertEquals("com.hellcatua.chroncal", context.packageName)
        assertEquals("com.hellcatua.chroncal", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun `provider authorities and declared permissions carry the application id`() {
        val authorities = packageInfo.providers.orEmpty().flatMap { it.authority.split(";") }
        assertTrue("the FileProvider is declared", "$APP_ID.fileprovider" in authorities)
        val declared = authorities + packageInfo.permissions.orEmpty().map { it.name }
        declared.forEach { assertTrue("$it is not ChronCal's own", it.startsWith("$APP_ID.")) }
    }

    @Test
    fun `account types match in the code, the authenticators and the sync adapters`() {
        assertEquals(APP_ID, KashCalAuthenticator.ACCOUNT_TYPE)
        assertEquals("$APP_ID.contacts", KashCalContactsAuthenticator.ACCOUNT_TYPE)
        listOf(R.xml.kashcal_authenticator, R.xml.kashcal_syncadapter).forEach {
            assertEquals(KashCalAuthenticator.ACCOUNT_TYPE, accountTypeIn(it))
        }
        listOf(R.xml.kashcal_contacts_authenticator, R.xml.kashcal_contacts_syncadapter).forEach {
            assertEquals(KashCalContactsAuthenticator.ACCOUNT_TYPE, accountTypeIn(it))
        }
    }

    @Test
    fun `reminder actions are ChronCal's own and reach the receivers declared for them`() {
        listOf(
            ReminderScheduler.ACTION_REMINDER_ALARM,
            ReminderNotificationManager.ACTION_SNOOZE,
            ReminderNotificationManager.ACTION_DISMISS,
            DeviceCalendarReminderScheduler.ACTION_DEVICE_REMINDER_ALARM,
            DeviceCalendarReminderNotificationManager.ACTION_DEVICE_SNOOZE,
            DeviceCalendarReminderNotificationManager.ACTION_DEVICE_DISMISS,
        ).forEach { action ->
            assertTrue("$action is not ChronCal's own", action.startsWith("$APP_ID."))
            val receivers = pm.queryBroadcastReceivers(android.content.Intent(action), 0)
            assertEquals("receivers for $action", 1, receivers.size)
        }
    }

    @Test
    fun `app shortcuts open an activity of this app`() {
        val targets = attributesOf(R.xml.shortcuts, "intent") { parser ->
            val target = { name: String -> parser.getAttributeValue(ANDROID_NS, name) }
            ComponentName(target("targetPackage"), target("targetClass"))
        }
        assertFalse("shortcuts.xml has intents", targets.isEmpty())
        targets.forEach { target ->
            assertEquals(APP_ID, target.packageName)
            assertEquals(MainActivity::class.java.name, pm.getActivityInfo(target, 0).name)
        }
    }

    @Test
    fun `the names KashCal uses with servers and Android don't come back with a merge`() {
        val scanned = listOf("kotlin", "res/xml", "AndroidManifest.xml")
            .flatMap { File(resolveProjectRoot(), "app/src/main/$it").walk() }
            .filter { it.isFile }
        assertTrue("reads the sources, found ${scanned.size}", scanned.size > 500)
        val found = scanned.flatMap { file ->
            KASHCAL_IDENTITY.findAll(file.readText()).map { "${file.name}: ${it.value}" }
        }
        assertEquals("KashCal's own identifiers are back", emptyList<String>(), found)
    }

    @Test
    fun `no class name is built from the application id`() {
        // KashCal writes packageName + ".SomeActivity". The classes here keep KashCal's package, so
        // that names a class this app doesn't have.
        val found = codeLines { NAME_FROM_APP_ID in it && "AUTHORITY_SUFFIX" !in it }
        assertEquals("Take the name from the class, as LauncherAliases.className does", emptyList<String>(), found)
    }

    @Test
    fun `no text in the code calls this app KashCal`() {
        val found = codeLines { KASHCAL_TEXT in it && NOT_SHOWN.none(it::contains) }
        assertEquals("Write ChronCal, or list the text in NOT_SHOWN", emptyList<String>(), found)
    }

    /** The lines of the app's Kotlin sources, without comments, that fit [test]. */
    private fun codeLines(test: (String) -> Boolean): List<String> {
        val files = File(resolveProjectRoot(), "app/src/main/kotlin").walk().filter { it.extension == "kt" }.toList()
        assertTrue("reads the sources, found ${files.size}", files.size > 500)
        return files.flatMap { file ->
            KotlinSourceText.commentFreeLines(file.readText()).withIndex()
                .filter { test(it.value) }
                .map { "${file.name}:${it.index + 1}: ${it.value.trim()}" }
        }
    }

    private fun accountTypeIn(xml: Int): String =
        listOf("account-authenticator", "sync-adapter")
            .flatMap { tag -> attributesOf(xml, tag) { it.getAttributeValue(ANDROID_NS, "accountType") } }
            .single()

    private fun <T> attributesOf(xml: Int, tag: String, read: (XmlResourceParser) -> T): List<T> {
        val found = mutableListOf<T>()
        context.resources.getXml(xml).use { parser ->
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == tag) found += read(parser)
            }
        }
        return found
    }

    private companion object {
        const val APP_ID = "com.hellcatua.chroncal"
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

        /** KashCal's User-Agent, PRODID, event UID domain, intent actions, account names or links. */
        val KASHCAL_IDENTITY = Regex(
            """KashCal/\d|-//KashCal|@kashcal\.onekash\.org|org\.onekash\.kashcal\.[A-Z][A-Z_]{2,}""" +
                """|ACCOUNT_TYPE = "org\.|ACCOUNT_NAME = "KashCal|github\.com/KashCal""",
        )

        /** The application id with more text joined to it, by + or inside a string. */
        val NAME_FROM_APP_ID = Regex(
            """(packageName|APPLICATION_ID)\s*\+|\$\{[^}]*(packageName|APPLICATION_ID)\}[.$]|[$](packageName|APPLICATION_ID)[.$]""",
        )

        /** KashCal's name as a word, or at the start of a file name. */
        val KASHCAL_TEXT = Regex("""\bKashCal\b|"kashcal-""")

        /** The sample text of the share card's previews, and an id used only while a rule is expanded. */
        val NOT_SHOWN = listOf("\"Made with KashCal\"", "\"kashcal-expand\"")
    }
}
