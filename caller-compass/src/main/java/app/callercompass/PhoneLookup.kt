package app.callercompass

import android.content.Context
import android.provider.ContactsContract

data class LookupResult(val title: String, val details: String, val isSpam: Boolean)

class PhoneLookup(private val context: Context) {
    fun normalize(raw: String): String {
        val digits = raw.filter(Char::isDigit)
        return when {
            digits.length == 10 -> "+91$digits"
            digits.length == 12 && digits.startsWith("91") -> "+$digits"
            digits.length > 10 && raw.trim().startsWith("+") -> "+$digits"
            else -> digits
        }
    }

    fun lookup(raw: String): LookupResult {
        val number = normalize(raw)
        if (number.length < 10) return LookupResult("Invalid number", "Enter a valid mobile number.", false)
        val localSpam = context.getSharedPreferences("reports", Context.MODE_PRIVATE)
            .getBoolean(number, false)
        val name = findContact(number)
        val origin = if (number.startsWith("+91")) "India mobile number" else "International number"
        return LookupResult(
            name ?: "No contact match",
            buildString {
                append(origin)
                if (name != null) append(" • Found in your contacts")
                if (localSpam) append(" • Marked as spam on this phone")
            },
            localSpam
        )
    }

    private fun findContact(number: String): String? {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon().appendPath(number).build()
        context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return null
    }
}
