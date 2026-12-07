package com.example

import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.data.policies.GamePolicies
import com.example.i18n.AppLanguage
import com.example.i18n.stringsForLanguage
import com.example.ui.theme.WorldThemes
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
    fun `all 15 languages produce non-blank core strings and valid 1000 world catalog`() {
        assertEquals(1000, WorldCatalog.worlds.size)
        assertEquals(50_000, WorldCatalog.TOTAL_LEVELS)
        for (world in WorldCatalog.worlds) {
            assertNotEquals(0, world.imageRes)
            assertTrue(world.name.isNotBlank())
        }
        // World 4 must look distinctly different from World 1, and Fantastic World 801 distinct from both
        assertNotEquals(WorldThemes.themeFor(1), WorldThemes.themeFor(4))
        assertNotEquals(WorldThemes.themeFor(1), WorldThemes.themeFor(801))
        assertNotEquals(WorldThemes.themeFor(4), WorldThemes.themeFor(801))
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
    fun `store priority list includes palm store, aha games, uptodown and excludes play store`() {
        val pkgs = StoreDistributionHelper.priorityStores.map { it.packageName }
        assertEquals(listOf("com.transsnet.palmstore", "com.transsnet.ahagames", "com.uptodown"), pkgs)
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

    @Test
    fun `shop pricing and copy match updated rules`() {
        assertEquals(8_500L, UserProfile.PRICE_HINT_POINTS)
        assertEquals(7_500L, UserProfile.PRICE_BONUS_MOVES_POINTS)
        assertEquals(500L, UserProfile.PRICE_LIFE_1_DIAMONDS)
        assertEquals(1_300L, UserProfile.PRICE_LIVES_3_DIAMONDS)
        assertEquals(30L, UserProfile().undos)
        assertEquals(2L, UserProfile.UNDOS_REWARD_PER_AD)
        val fantasticTracks = com.example.audio.MusicTrackChoice.playableTracks.filter { it.isSynthesizedFantastic }
        assertTrue("Expected at least 4 Fantastic Mode music tracks", fantasticTracks.size >= 4)
        val fr = stringsForLanguage(AppLanguage.FR)
        assertTrue(fr.shopPassNavBtn.contains("💎"))
    }
}
