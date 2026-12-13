package it.privacyshield

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrivacyShieldRobolectricTest {

    @Test
    fun `app name matches PrivacyShield AI and manifest has zero INTERNET permission`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("PrivacyShield AI", context.getString(R.string.app_name))

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse("INTERNET permission must not be present", requested.contains(Manifest.permission.INTERNET))
    }
}
