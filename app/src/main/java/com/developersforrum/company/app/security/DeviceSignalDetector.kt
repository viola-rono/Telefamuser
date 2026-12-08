package com.developersforrum.company.app.security

import android.content.Context
import android.telephony.TelephonyManager
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import java.util.Locale
import java.util.TimeZone

object DeviceSignalDetector {
    fun detectCountryIsoSilently(context: Context): String {
        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val networkIso = runCatching { telephony?.networkCountryIso.orEmpty() }.getOrDefault("")
        val simIso = runCatching { telephony?.simCountryIso.orEmpty() }.getOrDefault("")
        val localeIso = Locale.getDefault().country.orEmpty()
        val timezoneId = TimeZone.getDefault().id.orEmpty()

        return NativeAuthEngine.inferCountryIso(
            networkIso = networkIso,
            simIso = simIso,
            localeIso = localeIso,
            timezoneId = timezoneId
        )
    }
}
