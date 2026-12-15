package com.glasscast.app.data

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale

/**
 * Which country's podcast store Discover and Search ask (2.6.5).
 *
 * Apple's charts and search are per country, and until now that was the
 * phone's region setting: a phone set to Hong Kong in Korea got Hong Kong's
 * charts. Now, unless a country is picked (Discover's globe), it's where
 * the device is: the mobile network's country, then the SIM's, then the
 * time zone's (a tablet or TV on Wi-Fi), and only then the region setting.
 * None of these needs a permission or the device's location.
 */
object StoreRegion {

    @Volatile private var settings: Settings? = null
    @Volatile private var detected: String = "US"

    /** At app start: work out where the device is, and read the pick from [settings]. */
    fun attach(context: Context, settings: Settings) {
        this.settings = settings
        detected = detect(context)
    }

    /** Where the device seems to be, as a country code ("KR"). */
    val automatic: String get() = detected

    /** The store to ask: the pick, or where the device is. */
    val code: String get() = settings?.storeRegion?.value ?: detected

    private fun detect(context: Context): String {
        val phone = runCatching { context.getSystemService(TelephonyManager::class.java) }.getOrNull()
        val candidates = sequenceOf(
            { phone?.networkCountryIso },
            { phone?.simCountryIso },
            { android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id) },
            { Locale.getDefault().country }
        )
        return candidates
            .mapNotNull { runCatching { it() }.getOrNull() }
            .map { it.trim().uppercase(Locale.ROOT) }
            // "001" is the world: a zone like UTC has no country.
            .firstOrNull { it.length == 2 && it.all { c -> c in 'A'..'Z' } }
            ?: "US"
    }

    /** A country's name in the phone's language ("South Korea", "대한민국"). */
    fun name(code: String): String =
        Locale("", code).getDisplayCountry(Locale.getDefault()).ifBlank { code }

    /** A country's flag, from its code's two letters. */
    fun flag(code: String): String =
        if (code.length != 2) "" else code.uppercase(Locale.ROOT).map { Character.toChars(0x1F1E6 + (it - 'A')) }
            .joinToString("") { String(it) }

    /**
     * The countries to pick from: the larger podcast stores, and where the
     * device is if that isn't among them, by name in the phone's language.
     */
    fun choices(): List<String> =
        (CHOICES + automatic).distinct().sortedBy { name(it).lowercase(Locale.getDefault()) }

    private val CHOICES = listOf(
        "US", "GB", "CA", "AU", "NZ", "IE", "IN", "ZA", "NG",
        "KR", "JP", "HK", "TW", "SG", "MY", "PH", "ID", "TH", "VN",
        "DE", "AT", "CH", "FR", "BE", "NL", "LU", "ES", "PT", "IT",
        "SE", "NO", "DK", "FI", "PL", "CZ", "GR", "TR", "IL", "AE", "SA",
        "BR", "MX", "AR", "CL", "CO", "PE"
    )
}
