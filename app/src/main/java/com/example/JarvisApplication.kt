package com.example

import android.app.Application
import com.example.data.contacts.ContactsRepository
import com.example.data.local.JarvisDatabase
import com.example.data.preferences.JarvisPreferencesRepository
import com.example.data.repository.CommandHistoryRepository
import com.example.system.PhoneActionExecutor

class JarvisApplication : Application() {

    val database: JarvisDatabase by lazy { JarvisDatabase.getInstance(this) }
    val historyRepository: CommandHistoryRepository by lazy {
        CommandHistoryRepository(database.commandHistoryDao())
    }
    val preferencesRepository: JarvisPreferencesRepository by lazy {
        JarvisPreferencesRepository(this)
    }
    val contactsRepository: ContactsRepository by lazy {
        ContactsRepository(this)
    }
    val phoneActionExecutor: PhoneActionExecutor by lazy {
        PhoneActionExecutor(this)
    }
}
