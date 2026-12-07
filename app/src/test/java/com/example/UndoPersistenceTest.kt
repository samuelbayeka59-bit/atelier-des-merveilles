package com.example

import com.example.data.firebase.UndoSyncPolicy
import com.example.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoPersistenceTest {

    @Test
    fun `missing server undos field never resets spent local undos to 30`() {
        val decision = UndoSyncPolicy.resolve(
            rawServerUndos = UserProfile.DEFAULT_INITIAL_UNDOS,
            serverHasUndos = false,
            serverUndos = null,
            serverAdsWatched = 0L,
            localUndos = 24L,
            localAdsWatched = 0L,
            hasPendingUndoSync = false,
            isServerAck = true
        )
        assertEquals(24L, decision.resolvedUndos)
        assertTrue(decision.needsCloudUndoSync)
        assertTrue(decision.shouldMarkPendingSync)
        assertFalse(decision.shouldClearPendingSync)
    }

    @Test
    fun `pending offline undo spend survives stale cloud 30 until server acks matching balance`() {
        // Stale cache / stale server still says 30 while user spent down to 27 offline
        val staleServerDecision = UndoSyncPolicy.resolve(
            rawServerUndos = 30L,
            serverHasUndos = true,
            serverUndos = 30L,
            serverAdsWatched = 0L,
            localUndos = 27L,
            localAdsWatched = 0L,
            hasPendingUndoSync = true,
            isServerAck = true
        )
        assertEquals(27L, staleServerDecision.resolvedUndos)
        assertTrue(staleServerDecision.needsCloudUndoSync)
        assertFalse(staleServerDecision.shouldClearPendingSync)

        // Once server acknowledges 27, pending flag clears cleanly
        val ackedDecision = UndoSyncPolicy.resolve(
            rawServerUndos = 27L,
            serverHasUndos = true,
            serverUndos = 27L,
            serverAdsWatched = 0L,
            localUndos = 27L,
            localAdsWatched = 0L,
            hasPendingUndoSync = true,
            isServerAck = true
        )
        assertEquals(27L, ackedDecision.resolvedUndos)
        assertFalse(ackedDecision.needsCloudUndoSync)
        assertTrue(ackedDecision.shouldClearPendingSync)
    }

    @Test
    fun `reconnecting after pseudo change or long idle preserves spent undos against default 30`() {
        val decision = UndoSyncPolicy.resolve(
            rawServerUndos = 30L,
            serverHasUndos = true,
            serverUndos = 30L,
            serverAdsWatched = 1L,
            localUndos = 22L,
            localAdsWatched = 1L,
            hasPendingUndoSync = false,
            isServerAck = true
        )
        assertEquals(22L, decision.resolvedUndos)
        assertTrue(decision.needsCloudUndoSync)
        assertTrue(decision.shouldMarkPendingSync)
    }

    @Test
    fun `real rewarded video ad increase from another session syncs upward cleanly`() {
        val decision = UndoSyncPolicy.resolve(
            rawServerUndos = 32L,
            serverHasUndos = true,
            serverUndos = 32L,
            serverAdsWatched = 2L,
            localUndos = 28L,
            localAdsWatched = 1L,
            hasPendingUndoSync = false,
            isServerAck = true
        )
        assertEquals(32L, decision.resolvedUndos)
        assertFalse(decision.needsCloudUndoSync)
        assertFalse(decision.shouldMarkPendingSync)
    }
}
