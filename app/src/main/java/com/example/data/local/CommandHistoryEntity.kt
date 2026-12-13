package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "command_history")
data class CommandHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val rawCommand: String,
    val actionType: String,
    val targetName: String? = null,
    val targetPhone: String? = null,
    val messageBody: String? = null,
    val assistantResponse: String,
    val status: String,
    val timestamp: Long = System.currentTimeMillis()
)
