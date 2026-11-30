package com.limelight

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.limelight.binding.input.capture.AndroidNativePointerCaptureProvider
import com.limelight.binding.input.capture.InputCaptureManager
import com.limelight.binding.input.evdev.EvdevListener
import com.limelight.ui.StreamView
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy

@RunWith(AndroidJUnit4::class)
class ExternalPointerCaptureTargetTest {
    @Test
    fun externalFactoryBindsTheExternalViewAndDestroyCancelsCapture() {
        assumeTrue(Build.VERSION.SDK_INT >= 26 && !BuildConfig.ROOT_BUILD)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val listener = Proxy.newProxyInstance(
            EvdevListener::class.java.classLoader, arrayOf(EvdevListener::class.java)
        ) { _, _, _ -> null } as EvdevListener
        val intent = Intent(context, HelpActivity::class.java).setData(Uri.parse("about:blank"))
        ActivityScenario.launch<HelpActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val local = StreamView(activity).apply { id = R.id.surfaceView }
                activity.setContentView(local)
                val external = StreamView(activity)
                val provider = InputCaptureManager.getInputCaptureProviderForExternalDisplay(
                    activity, listener, external
                )
                try {
                    assertTrue(provider is AndroidNativePointerCaptureProvider)
                    val field = AndroidNativePointerCaptureProvider::class.java
                        .getDeclaredField("targetView").apply { isAccessible = true }
                    assertSame(external, field.get(provider) as View)
                } finally {
                    provider.destroy()
                }
                assertTrue(!provider.isCapturingEnabled())
            }
        }
    }
}
