package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.model.ResolvedContact

object ContactsLookupHelper {

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun normalizePhoneDigits(raw: String): String {
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isBlank()) return ""
        return when {
            hasPlus -> digits
            digits.length == 10 -> "91$digits" // Default Indian country code for wa.me deep-links
            else -> digits
        }
    }

    fun searchContacts(context: Context, query: String): List<ResolvedContact> {
        val cleaned = query.trim()
        if (cleaned.isBlank()) return emptyList()

        // Direct email or phone passed in text works even without Contacts permission
        if (cleaned.contains("@") && cleaned.contains(".")) {
            return listOf(ResolvedContact(displayName = cleaned.substringBefore("@"), email = cleaned))
        }
        val numericOnly = cleaned.filter { it.isDigit() }
        if (numericOnly.length >= 10 && numericOnly.length == cleaned.replace("+", "").replace(" ", "").length) {
            return listOf(ResolvedContact(displayName = cleaned, phoneNumber = cleaned))
        }

        if (!hasContactsPermission(context)) return emptyList()

        val resolver = context.contentResolver
        val byName = linkedMapOf<String, Pair<String?, String?>>() // displayName -> (phone, email)

        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$cleaned%"),
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val num = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isNotBlank() && num.isNotBlank()) {
                        val existing = byName[name]
                        if (existing == null || existing.first.isNullOrBlank()) {
                            byName[name] = num to existing?.second
                        }
                    }
                }
            }

            resolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Email.ADDRESS
                ),
                "${ContactsContract.CommonDataKinds.Email.DISPLAY_NAME} LIKE ? OR ${ContactsContract.CommonDataKinds.Email.ADDRESS} LIKE ?",
                arrayOf("%$cleaned%", "%$cleaned%"),
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
                val emailIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val email = cursor.getString(emailIdx)?.trim().orEmpty()
                    if (email.isNotBlank()) {
                        val key = name.ifBlank { email }
                        val existing = byName[key]
                        byName[key] = (existing?.first) to (existing?.second ?: email)
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }

        val lowerQuery = cleaned.lowercase()
        return byName.entries
            .map { (name, pair) -> ResolvedContact(name, pair.first, pair.second) }
            .sortedByDescending { contact ->
                val lower = contact.displayName.lowercase()
                when {
                    lower == lowerQuery -> 100
                    lower.startsWith(lowerQuery) -> 70
                    lower.split(" ").any { it == lowerQuery } -> 55
                    else -> 25
                }
            }
            .take(6)
    }

    /**
     * Resolves a zero-permission system Contact Picker URI when READ_CONTACTS wasn't granted.
     */
    fun resolveContactFromUri(context: Context, contactUri: Uri): ResolvedContact? {
        val resolver = context.contentResolver
        return try {
            var contactId: String? = null
            var displayName: String? = null
            resolver.query(
                contactUri,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    contactId = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID))
                    displayName = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME))
                }
            }
            if (contactId.isNullOrBlank()) return null

            var phone: String? = null
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    phone = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER))
                }
            }

            var email: String? = null
            resolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                "${ContactsContract.CommonDataKinds.Email.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    email = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.ADDRESS))
                }
            }

            ResolvedContact(
                displayName = displayName.orEmpty().ifBlank { phone ?: email ?: "Contact" },
                phoneNumber = phone,
                email = email
            )
        } catch (_: Exception) {
            null
        }
    }
}
