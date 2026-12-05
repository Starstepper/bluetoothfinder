package com.example.bluetoothfinder

import android.content.Context
import org.json.JSONArray

/**
 * Slår upp tillverkarens namn från Bluetooth SIG:s "company identifiers".
 * Hela listan läses från assets/company_ids.json (hämtad från Nordic Semiconductors
 * öppna bluetooth-numbers-database). Kortnamnen nedan har företräde.
 */
object ManufacturerNames {
    private val names = HashMap<Int, String>()
    private var loaded = false

    private val short = mapOf(
        0x004C to "Apple", 0x0006 to "Microsoft", 0x0075 to "Samsung",
        0x00E0 to "Google", 0x018E to "Google", 0x009E to "Bose",
        0x012D to "Sony", 0x0056 to "Sony Ericsson", 0x0494 to "Sennheiser",
        0x0087 to "Garmin", 0x027D to "Huawei", 0x038F to "Xiaomi",
        0x01DA to "Logitech", 0x05A7 to "Sonos", 0x006B to "Polar", 0x00D1 to "Polar",
        0x0171 to "Amazon", 0x01AB to "Meta", 0x058E to "Meta", 0x067C to "Tile",
        0x0CC2 to "Anker", 0x0057 to "Harman", 0x075A to "Harman", 0x0055 to "Plantronics",
        0x0103 to "Bang & Olufsen", 0x00CC to "Beats", 0x065A to "Marshall",
        0x07C9 to "Skullcandy", 0x0CCB to "Nothing", 0x072F to "OnePlus", 0x079A to "Oppo",
        0x02B2 to "Oura", 0x0304 to "Oura", 0x03FF to "Withings", 0x01DD to "Philips",
        0x00C4 to "LG", 0x0008 to "Motorola", 0x0001 to "Nokia"
    )

    private val suffix = Regex(
        """[,\s]+(inc\.?|corp\.?|corporation|co\.?(,?\s*ltd\.?)?|ltd\.?|limited|llc|gmbh|ag|ab|a/s|asa|b\.v\.|s\.a\.|oy|oyj)$""",
        RegexOption.IGNORE_CASE
    )

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        try {
            val json = context.assets.open("company_ids.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                names[o.getInt("code")] = clean(o.getString("name"))
            }
        } catch (_: Exception) {
            // Utan filen används bara kortnamnen ovan
        }
        loaded = true
    }

    fun nameOf(id: Int): String? = short[id] ?: names[id]

    private fun clean(raw: String): String {
        var s = raw.trim()
        repeat(3) { s = suffix.replace(s, "").trim().trimEnd(',') }
        return s.ifBlank { raw }
    }
}