package com.xeno.mupa.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaGitHubUpdaterTest {

    @Test
    fun `isNewerVersion compares semver tags accurately`() {
        assertTrue(MupaGitHubUpdater.isNewerVersion("v2.5.0", "2.4.0"))
        assertTrue(MupaGitHubUpdater.isNewerVersion("v2.4.1", "2.4.0"))
        assertTrue(MupaGitHubUpdater.isNewerVersion("3.0.0", "2.9.9"))
        assertTrue(MupaGitHubUpdater.isNewerVersion("v2.5.0-beta1", "2.4.0"))
        assertFalse(MupaGitHubUpdater.isNewerVersion("v2.4.0", "2.4.0"))
        assertFalse(MupaGitHubUpdater.isNewerVersion("v2.3.9", "2.4.0"))
        assertFalse(MupaGitHubUpdater.isNewerVersion("v1.0.0-preview", "2.4.0"))
        assertFalse(MupaGitHubUpdater.isNewerVersion("", "2.4.0"))
    }
}
