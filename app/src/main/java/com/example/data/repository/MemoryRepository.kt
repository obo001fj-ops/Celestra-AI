package com.example.data.repository

import com.example.data.dao.MemoryDao
import com.example.data.model.MemoryEntity
import kotlinx.coroutines.flow.Flow

class MemoryRepository(private val memoryDao: MemoryDao) {
    val allMemories: Flow<List<MemoryEntity>> = memoryDao.getAllMemories()

    fun searchMemories(query: String): Flow<List<MemoryEntity>> = memoryDao.searchMemories(query)

    suspend fun saveMemory(content: String, category: String = "General"): Long {
        val entity = MemoryEntity(
            content = content.trim(),
            category = category,
            timestamp = System.currentTimeMillis()
        )
        return memoryDao.insertMemory(entity)
    }

    suspend fun deleteMemory(memory: MemoryEntity) {
        memoryDao.deleteMemory(memory)
    }

    suspend fun clearAll() {
        memoryDao.clearAll()
    }
}
