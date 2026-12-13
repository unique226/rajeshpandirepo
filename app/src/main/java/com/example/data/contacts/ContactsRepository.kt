package com.example.data.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.domain.model.ContactMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContactsRepository(private val context: Context) {

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun findMatchingContacts(query: String, limit: Int = 5): List<ContactMatch> =
        withContext(Dispatchers.IO) {
            if (!hasContactsPermission() || query.isBlank()) return@withContext emptyList()

            val normalizedQuery = normalizeText(query)
            if (normalizedQuery.isBlank()) return@withContext emptyList()

            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.LABEL
            )

            val matches = mutableListOf<ContactMatch>()
            val seenKeys = mutableSetOf<String>()

            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (cursor.moveToNext()) {
                    val contactId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (displayName.isBlank() || rawNumber.isBlank()) continue

                    val cleanDigits = rawNumber.replace(Regex("[^0-9+]"), "")
                    val dedupeKey = "$contactId:$cleanDigits"
                    if (!seenKeys.add(dedupeKey)) continue

                    val score = scoreMatch(normalizedQuery, normalizeText(displayName), cleanDigits)
                    if (score > 0) {
                        val typeInt = if (typeIdx >= 0) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                        val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null
                        val typeLabel = ContactsContract.CommonDataKinds.Phone
                            .getTypeLabel(context.resources, typeInt, customLabel)
                            .toString()

                        matches.add(
                            ContactMatch(
                                id = contactId,
                                displayName = displayName,
                                phoneNumber = rawNumber,
                                phoneTypeLabel = typeLabel,
                                matchScore = score
                            )
                        )
                    }
                }
            }

            matches
                .sortedWith(compareByDescending<ContactMatch> { it.matchScore }.thenBy { it.displayName })
                .take(limit)
        }

    /**
     * Resolves commands like "Dad I am running late" by testing the longest matching contact
     * prefix against the user's address book.
     */
    suspend fun resolveSmsTargetAndBody(
        fullPayload: String
    ): Pair<List<ContactMatch>, String?> {
        val tokens = fullPayload.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList<ContactMatch>() to null

        // First try the entire payload as a contact name
        val fullMatches = findMatchingContacts(fullPayload)
        if (fullMatches.isNotEmpty() && fullMatches.first().matchScore >= 75) {
            return fullMatches to null
        }

        // Try prefixes from longest (up to 4 words) down to 1 word
        val maxPrefix = minOf(tokens.size, 4)
        for (len in maxPrefix downTo 1) {
            val candidateName = tokens.take(len).joinToString(" ")
            val matches = findMatchingContacts(candidateName)
            if (matches.isNotEmpty() && matches.first().matchScore >= 70) {
                val remainder = tokens.drop(len).joinToString(" ").trim()
                return matches to remainder.takeIf { it.isNotBlank() }
            }
        }

        return fullMatches to null
    }

    private fun scoreMatch(query: String, name: String, digits: String): Int {
        if (name == query) return 100
        if (name.startsWith(query)) return 88

        val nameWords = name.split(" ").filter { it.isNotBlank() }
        val queryWords = query.split(" ").filter { it.isNotBlank() }

        if (nameWords.any { it == query }) return 80
        if (nameWords.any { it.startsWith(query) }) return 72
        if (name.contains(query)) return 65
        if (queryWords.size > 1 && queryWords.all { qw -> nameWords.any { nw -> nw.startsWith(qw) } }) {
            return 70
        }
        val queryDigits = query.replace(Regex("[^0-9+]"), "")
        if (queryDigits.length >= 3 && digits.contains(queryDigits)) return 60
        return 0
    }

    private fun normalizeText(input: String): String {
        return input.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
