package app.sage.launcher

import app.sage.launcher.data.AppCategory
import app.sage.launcher.data.LauncherApp
import app.sage.launcher.data.NowItem
import app.sage.launcher.data.StarterApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterAppsTest {

  private fun app(
    label: String,
    packageName: String,
    isProfileCopy: Boolean = false,
    userId: Long = 0L,
  ) = LauncherApp(
    packageName = packageName,
    activityName = "$packageName.Main",
    label = label,
    icon = null,
    category = AppCategory.OTHER,
    userId = userId,
    isProfileCopy = isProfileCopy,
  )

  private val installed = listOf(
    app("Android Control MCP", "com.example.androidcontrolmcp"),
    app("浏览器", "com.huawei.browser"),
    app("相机", "com.huawei.camera"),
    app("设置", "com.android.settings"),
    app("电话", "com.huawei.dialer"),
    app("信息", "com.android.mms"),
    app("图库", "com.huawei.photos"),
    app("DeepSeek", "com.deepseek.chat"),
  )

  @Test
  fun picksEverydayAppsFirst() {
    val result = StarterApps.select(installed, excludedPackages = emptySet(), limit = 6)
    assertEquals(
      listOf(
        "com.huawei.dialer",
        "com.android.mms",
        "com.huawei.camera",
        "com.huawei.browser",
        "com.huawei.photos",
        "com.android.settings",
      ),
      result.map { it.packageName },
    )
  }

  @Test
  fun respectsExclusionsAndLimit() {
    val result = StarterApps.select(
      apps = installed,
      excludedPackages = setOf("com.huawei.dialer", "com.huawei.camera"),
      limit = 2,
    )
    assertEquals(2, result.size)
    assertTrue(result.none { it.packageName == "com.huawei.dialer" })
    assertTrue(result.none { it.packageName == "com.huawei.camera" })
  }

  @Test
  fun returnsNothingWhenLimitIsZero() {
    assertTrue(StarterApps.select(installed, emptySet(), 0).isEmpty())
  }

  @Test
  fun keepsPersonalAndProfileCopiesAsSeparateApps() {
    val personal = app("Chat", "com.example.chat")
    val work = app("Chat", "com.example.chat", isProfileCopy = true, userId = 10L)

    assertTrue(personal.key != work.key)
    assertTrue(NowItem.App(personal).key != NowItem.App(work).key)
    assertEquals(
      listOf(personal.key, work.key),
      StarterApps.select(listOf(personal, work), emptySet(), 2).map { it.key },
    )
  }
}
