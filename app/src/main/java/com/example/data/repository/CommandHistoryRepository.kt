package com.example.data.repository

import com.example.data.local.CommandHistoryDao
import com.example.data.local.CommandHistoryEntity
import kotlinx.coroutines.flow.Flow

class CommandHistoryRepository(
    private val dao: CommandHistoryDao
) {
    val commandHistory: Flow<List<CommandHistoryEntity>> = dao.getAllCommands()

    suspend fun logCommand(
        rawCommand: String,
        actionType: String,
        assistantResponse: String,
        status: String,
        targetName: String? = null,
        targetPhone: String? = null,
        messageBody: String? = null
    ) {
        dao.insert(
            CommandHistoryEntity(
                rawCommand = rawCommand,
                actionType = actionType,
                targetName = targetName,
                targetPhone = targetPhone,
                messageBody = messageBody,
                assistantResponse = assistantResponse,
                status = status
            )
        )
    }

    suspend fun deleteEntry(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearHistory() {
        dao.clearAll()
    }
}
