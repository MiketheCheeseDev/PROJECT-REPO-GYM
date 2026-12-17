package com.ironlog.app.ui.coach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.AppContainer
import com.ironlog.app.data.coach.ApiKeyStore
import com.ironlog.app.data.coach.CoachError
import com.ironlog.app.data.coach.HttpResponse
import com.ironlog.app.data.coach.HttpTransport
import com.ironlog.app.data.db.IronlogDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper

/** A Keystore that fails while saving the key is reported, not thrown (it closed the app before). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CoachSettingsViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun keyNotSavedIsReportedNotThrown() {
        val broken = object : ApiKeyStore {
            override fun read(): String? = null
            override fun write(key: String?) = throw java.security.ProviderException("Keystore unavailable")
        }
        val container = AppContainer(
            context,
            database = IronlogDatabase.inMemory(context),
            apiKeys = broken,
            transport = HttpTransport { HttpResponse(500, "") },
        )
        val vm = CoachSettingsViewModel(container)
        vm.saveKey("abc")
        val deadline = System.currentTimeMillis() + 5_000
        while (vm.keyError.value == null && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertEquals(CoachError.KeyNotSaved, vm.keyError.value)
        vm.clearKeyError()
        assertEquals(null, vm.keyError.value)
    }
}
