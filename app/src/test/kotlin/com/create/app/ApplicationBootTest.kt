package com.create.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** La aplicación (y la inyección Hilt) arranca sin crashear. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = CreateApplication::class)
class ApplicationBootTest {

    @Test
    fun applicationBoots() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assertNotNull(application)
    }
}
