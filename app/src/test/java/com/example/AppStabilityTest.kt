package com.example

import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.data.policies.GamePolicies
import com.example.i18n.AppLanguage
import com.example.i18n.stringsForLanguage
import com.example.util.ExternalLinkOpener
import com.example.util.LinkPreflightResult
import com.example.util.StoreDistributionHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStabilityTest {

    @Test
    fun `all 15 languages produce non-blank core strings and valid world catalogs`() {
        assertEquals(100, WorldCatalog.worlds.size)
        for (world in WorldCatalog.worlds) {
            assertNotEquals(0, world.imageRes)
            assertTrue(world.name.isNotBlank())
        }
        for (lang in AppLanguage.entries) {
            val s = stringsForLanguage(lang)
            assertTrue("appTitle blank for $lang", s.appTitle.isNotBlank())
            assertTrue("chooseLanguageTitle blank for $lang", s.chooseLanguageTitle.isNotBlank())
            assertTrue("playLevelBtn blank for $lang", s.playLevelBtn(1).isNotBlank())
        }
    }

    @Test
    fun `leaderboard snapshot handles fresh default profile without fake bots`() {
        val defaultProfile = UserProfile(userId = "nx_test1", displayName = "Samuel")
        val snap = WorldCatalog.buildLeaderboardSnapshot(defaultProfile, emptyList(), isCloudMode = false)
        assertEquals(1, snap.topHundred.size)
        assertEquals(1, snap.totalParticipantsCount)
        assertTrue(snap.currentUserRow.isCurrentUser)
        assertTrue(snap.topHundred.none { it.userId.startsWith("league_bot_") })
    }

    @Test
    fun `external link preflight rejects malformed urls cleanly`() = runBlocking {
        val res = ExternalLinkOpener.checkUrlReachable("ftp://example.com")
        assertEquals(LinkPreflightResult.InvalidUrl, res)
    }

    @Test
    fun `store priority list includes five official stores and excludes play store`() {
        val pkgs = StoreDistributionHelper.priorityStores.map { it.packageName }
        assertEquals(
            listOf(
                "com.transsnet.store",
                "net.bat.store",
                "com.sec.android.app.samsungapps",
                "com.huawei.appmarket",
                "com.xiaomi.mipicks"
            ),
            pkgs
        )
        assertTrue("Play Store must be excluded", "com.android.vending" !in pkgs)
    }

    @Test
    fun `policies contain no test simulation or google play billing copy`() {
        val forbidden = listOf("Google Play", "1,99", "5,00", "mode aperçu", "10 secondes en test")
        for (doc in GamePolicies.documents) {
            val combined = (listOf(doc.title, doc.shortDescription) + doc.paragraphs).joinToString("\n")
            for (token in forbidden) {
                assertTrue("Found forbidden token '$token' in ${doc.id}", !combined.contains(token, ignoreCase = true))
            }
        }
    }
}
