package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.configureAppCheck
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `main activity launches without crashing when firebase is uninitialized`() {
    FirebaseApp.clearInstancesForTest()
    val context = ApplicationProvider.getApplicationContext<Context>()
    configureAppCheck(context, null)
    val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
    assertNotNull(controller.get())
    controller.pause().stop().destroy()
  }
}
