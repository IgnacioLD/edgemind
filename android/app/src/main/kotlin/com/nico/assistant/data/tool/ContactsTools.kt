package com.nico.assistant.data.tool

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactsTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
) {
    fun lookupContact(name: String): String {
        if (!granted(Manifest.permission.READ_CONTACTS)) return lang.text(R.string.perm_contacts)
        val (displayName, phones) = find(name) ?: return lang.text(R.string.tool_contact_none, name)
        return if (phones.isEmpty()) lang.text(R.string.tool_contact_no_number, displayName)
        else lang.text(R.string.tool_contact, displayName, phones.joinToString(", "))
    }

    fun callContact(name: String): String {
        if (!granted(Manifest.permission.READ_CONTACTS)) return lang.text(R.string.perm_contacts)
        if (!granted(Manifest.permission.CALL_PHONE)) return lang.text(R.string.perm_phone)
        val (displayName, phones) = find(name) ?: return lang.text(R.string.tool_contact_none, name)
        val number = phones.firstOrNull() ?: return lang.text(R.string.tool_contact_no_number, displayName)
        val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            lang.text(R.string.tool_calling, displayName)
        } catch (e: ActivityNotFoundException) {
            lang.text(R.string.tool_failed)
        }
    }

    // Opens the messaging app with the text written in; the user sends it. A misheard word or the
    // wrong namesake never goes out unseen.
    fun sendMessage(name: String, text: String): String {
        if (!granted(Manifest.permission.READ_CONTACTS)) return lang.text(R.string.perm_contacts)
        val (displayName, phones) = find(name) ?: return lang.text(R.string.tool_contact_none, name)
        val number = phones.firstOrNull() ?: return lang.text(R.string.tool_contact_no_number, displayName)
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
            .putExtra("sms_body", text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            lang.text(R.string.tool_message_ready, displayName)
        } catch (e: ActivityNotFoundException) {
            lang.text(R.string.tool_failed)
        }
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // The best-matching contact's name and phone numbers.
    private fun find(name: String): Pair<String, List<String>>? {
        // Matched in Kotlin, not SQL LIKE: SQLite ignores case only for ASCII and never ignores
        // accents, so a transcribed "jose" would miss "José".
        val contacts = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                contacts += (c.getString(0) ?: continue) to (c.getString(1) ?: continue)
            }
        }
        val (id, displayName) = bestMatch(contacts, name) { it.second } ?: return null
        return displayName to phonesFor(id)
    }

    private fun phonesFor(contactId: String): List<String> {
        val phones = mutableListOf<String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId),
            null,
        )?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { phones += it }
        }
        return phones.distinct()
    }
}
