package nl.nanartravel.app.ui.updates

import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.i18n.updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatesTest {

    @Test
    fun `history entries are non-empty, descending, redesign-only, and match current build`() {
        val entries = AppUpdateHistory.entries
        assertTrue(entries.isNotEmpty())
        assertEquals(BuildConfig.VERSION_CODE, entries.first().versionCode)
        assertEquals(BuildConfig.VERSION_NAME, entries.first().versionName)

        val versionCodes = entries.map { it.versionCode }
        assertEquals(versionCodes.sortedDescending(), versionCodes)
        assertEquals(versionCodes.toSet().size, versionCodes.size)
        assertEquals(entries.map { it.versionName }.toSet().size, entries.size)

        entries.forEach { entry ->
            assertTrue(
                "${entry.versionName} (${entry.versionCode}) must be from redesign onward",
                entry.versionCode >= UpdateSummaryLogic.REDESIGN_START_VERSION_CODE,
            )
            assertTrue(entry.versionName.isNotBlank())
            assertTrue(entry.headlineNl.isNotBlank())
            assertTrue(entry.headlineEn.isNotBlank())
            assertTrue(entry.items.isNotEmpty())
            entry.items.forEach { item ->
                assertTrue(item.titleNl.isNotBlank())
                assertTrue(item.detailNl.isNotBlank())
                assertTrue(item.titleEn.isNotBlank())
                assertTrue(item.detailEn.isNotBlank())
            }
        }
    }

    @Test
    fun `shouldAutoShow checks version upgrade and skips deep link launches`() {
        assertTrue(UpdateSummaryLogic.shouldAutoShow(lastSeenVersionCode = 0, currentVersionCode = 41, hasDeepLink = false))
        assertTrue(UpdateSummaryLogic.shouldAutoShow(lastSeenVersionCode = 40, currentVersionCode = 41, hasDeepLink = false))
        assertFalse(UpdateSummaryLogic.shouldAutoShow(lastSeenVersionCode = 41, currentVersionCode = 41, hasDeepLink = false))
        assertFalse(UpdateSummaryLogic.shouldAutoShow(lastSeenVersionCode = 40, currentVersionCode = 41, hasDeepLink = true))
    }

    @Test
    fun `updatesFor returns latest on fresh install and missed versions on multi-version jump`() {
        val entries = AppUpdateHistory.entries

        val fresh = UpdateSummaryLogic.updatesFor(entries, lastSeenVersionCode = 0, currentVersionCode = 41)
        assertEquals(listOf(41), fresh.map { it.versionCode })

        val jumped = UpdateSummaryLogic.updatesFor(entries, lastSeenVersionCode = 38, currentVersionCode = 41)
        assertEquals(listOf(41, 40, 39), jumped.map { it.versionCode })

        val alreadySeen = UpdateSummaryLogic.updatesFor(entries, lastSeenVersionCode = 41, currentVersionCode = 41)
        assertEquals(listOf(41), alreadySeen.map { it.versionCode })
    }

    @Test
    fun `localized update strings are complete in Dutch and English`() {
        for (lang in listOf(AppLanguage.NL, AppLanguage.EN)) {
            val u = stringsFor(lang).updates
            assertTrue(u.sheetTitle.isNotBlank())
            assertTrue(u.historyTitle.isNotBlank())
            assertTrue(u.tabLatest.isNotBlank())
            assertTrue(u.tabHistory.isNotBlank())
            assertTrue(u.viewHistory.isNotBlank())
            assertTrue(u.gotIt.isNotBlank())
            assertTrue(u.close.isNotBlank())
            assertTrue(u.currentBadge.isNotBlank())
            assertTrue(u.newBadge.isNotBlank())
            assertTrue(u.improvedBadge.isNotBlank())
            assertTrue(u.fixedBadge.isNotBlank())
            assertTrue(u.settingsRowTitle.isNotBlank())
            assertTrue(u.settingsRowSubtitle("1.0.0-alpha24").contains("alpha24"))
            assertTrue(u.subtitleSingle("1.0.0-alpha24").contains("alpha24"))
            assertTrue(u.subtitleMultiple(3).contains("3"))
            assertTrue(u.historySubtitle.isNotBlank())
        }
    }
}
