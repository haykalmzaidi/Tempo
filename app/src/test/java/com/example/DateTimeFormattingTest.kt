package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.util.DateTimeUtils
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DateTimeFormattingTest {

    @Test
    fun dateAndDurationFormattingUseTheContextLocale() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val englishContext = localizedContext(baseContext, Locale.US)
        val frenchContext = localizedContext(baseContext, Locale.FRANCE)
        val timestamp = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2024, Calendar.MARCH, 5, 12, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertNotEquals(
            DateTimeUtils.formatUtcDate(englishContext, timestamp),
            DateTimeUtils.formatUtcDate(frenchContext, timestamp),
        )
        assertNotEquals(
            DateTimeUtils.formatCompactDuration(englishContext, 3_661_000L),
            DateTimeUtils.formatCompactDuration(frenchContext, 3_661_000L),
        )
    }

    private fun localizedContext(context: Context, locale: Locale): Context {
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }
        return context.createConfigurationContext(configuration)
    }
}
