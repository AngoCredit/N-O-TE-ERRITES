package com.example

import com.example.ui.components.WalletResource
import com.example.ui.components.WALLET_SUPPORT_PHONE
import com.example.ui.components.walletCanRequest
import com.example.ui.components.walletSupportLink
import java.net.URI
import java.net.URLDecoder
import org.junit.Assert.*
import org.junit.Test

class NteWalletContactTest {
    @Test fun onlyConfirmedZeroShowsPlus() {
        assertTrue(walletCanRequest(0L))
        assertFalse(walletCanRequest(null))
        assertFalse(walletCanRequest(-1L))
        assertFalse(walletCanRequest(1L))
        assertFalse(walletCanRequest(1000L))
    }
    @Test fun everyResourceTargetsTheConfirmedSupportNumber() {
        assertEquals("+351 936 924 849", WALLET_SUPPORT_PHONE)
        for (resource in WalletResource.values()) {
            val link = URI(walletSupportLink(resource))
            assertEquals("https", link.scheme)
            assertEquals("wa.me", link.host)
            assertEquals("/351936924849", link.path)
            val message = URLDecoder.decode(link.rawQuery.substringAfter("text="), "UTF-8")
            assertTrue(message.contains(resource.requested))
            assertFalse(message.contains("uid="))
        }
    }
}
