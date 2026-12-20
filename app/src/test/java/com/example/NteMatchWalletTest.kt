package com.example

import com.example.ui.components.matchWalletAmount
import org.junit.Assert.*
import org.junit.Test

class NteMatchWalletTest {
    @Test fun unknownAndNegativeAreNotShownAsZero() {
        assertEquals("—", matchWalletAmount(null))
        assertEquals("—", matchWalletAmount(-1))
        assertEquals("0", matchWalletAmount(0))
    }
    @Test fun smallBalancesAreExact() {
        assertEquals("20", matchWalletAmount(20, compact = true))
        assertEquals("8", matchWalletAmount(8, compact = true))
        assertEquals("2", matchWalletAmount(2, compact = true))
    }
    @Test fun compactNeverRoundsUpAndDetailsKeepFullInteger() {
        assertEquals("1,2M", matchWalletAmount(1_299_999, compact = true))
        assertEquals("1T", matchWalletAmount(1_000_000_000_000, compact = true))
        assertEquals("1299999", matchWalletAmount(1_299_999).filter { it.isDigit() })
    }
}
