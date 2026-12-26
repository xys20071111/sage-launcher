package app.sage.launcher

import app.sage.launcher.data.iconPackComponent
import app.sage.launcher.data.iconPackResourceName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconPackParsingTest {

  @Test
  fun relativeActivityNamesAreExpanded() {
    assertEquals(
      "com.android.settings" to "com.android.settings.HWSettings",
      iconPackComponent("ComponentInfo{com.android.settings/.HWSettings}"),
    )
  }

  @Test
  fun fullyQualifiedAndBareComponentFormsAreAccepted() {
    assertEquals(
      "com.android.deskclock" to "com.android.deskclock.AlarmsMainActivity",
      iconPackComponent("com.android.deskclock/com.android.deskclock.AlarmsMainActivity"),
    )
    assertEquals(
      "com.android.mms" to null,
      iconPackComponent("ComponentInfo{com.android.mms}"),
    )
    assertNull(iconPackComponent("   "))
  }

  @Test
  fun drawableReferencesAreReducedToResourceNames() {
    assertEquals("settings_icon", iconPackResourceName("@drawable/settings_icon"))
    assertEquals("clock_icon", iconPackResourceName("mipmap/clock_icon"))
    assertNull(iconPackResourceName("   "))
  }
}
