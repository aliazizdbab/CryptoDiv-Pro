package com.cryptodivpro.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildConfigTest {

    @Test
    fun packageAndRepositoryMetadataAreConfigured() {
        assertEquals("aliazizdbab", BuildConfig.GITHUB_OWNER)
        assertEquals("CryptoDiv-Pro", BuildConfig.GITHUB_REPO)
        assertTrue(BuildConfig.VERSION_CODE >= 1)
    }
}
