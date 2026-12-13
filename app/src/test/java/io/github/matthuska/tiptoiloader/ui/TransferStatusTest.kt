package io.github.matthuska.tiptoiloader.ui

import io.github.matthuska.tiptoiloader.transfer.Transfer
import io.github.matthuska.tiptoiloader.transfer.TransferState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class TransferStatusTest {
    private fun t(state: TransferState) = Transfer(UUID.randomUUID(), "Book", "Book", 1, state, 0f, null, null)

    @Test
    fun withThePenTheCardShowsWheneverThereAreTransfers() {
        assertTrue(showTransferStatus(penReady = true, listOf(t(TransferState.DONE))))
        assertTrue(showTransferStatus(penReady = true, listOf(t(TransferState.COPYING))))
        assertFalse(showTransferStatus(penReady = true, emptyList()))
    }

    @Test
    fun withoutThePenOnlyUnfinishedTransfersShowIt() {
        assertFalse(showTransferStatus(penReady = false, listOf(t(TransferState.DONE), t(TransferState.FAILED))))
        assertTrue(showTransferStatus(penReady = false, listOf(t(TransferState.DONE), t(TransferState.PAUSED))))
        assertFalse(showTransferStatus(penReady = false, emptyList()))
    }
}
