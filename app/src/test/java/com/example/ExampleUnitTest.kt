package com.example

import com.example.core.AppUpdateManager
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun appUpdate_versionComparisonWorks() {
    assertTrue(AppUpdateManager.isRemoteNewer("1.0", 1, "v1.1.0", null))
    assertTrue(AppUpdateManager.isRemoteNewer("1.0", 1, "1.0.1", null))
    assertTrue(AppUpdateManager.isRemoteNewer("1.0", 1, "1.0", 2))
    assertFalse(AppUpdateManager.isRemoteNewer("1.0", 1, "v1.0.0", null))
    assertFalse(AppUpdateManager.isRemoteNewer("1.2.0", 3, "1.1.9", null))
  }

  @Test
  fun appUpdate_githubRepoNormalizationWorks() {
    assertEquals("alice/ToolCuts-Raft", AppUpdateManager.normalizeGitHubRepo("https://github.com/alice/ToolCuts-Raft.git"))
    assertEquals("alice/ToolCuts-Raft", AppUpdateManager.normalizeGitHubRepo("alice/ToolCuts-Raft"))
    assertNull(AppUpdateManager.normalizeGitHubRepo("invalid"))
  }
}
