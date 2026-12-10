package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.model.BuiltInCommandRefresh
import com.example.model.ChatMessage
import com.example.model.CustomDefaultChat
import com.example.model.MemoryFact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val content: String,
    val timestamp: Long,
    val emotionTag: String
)

@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val factKey: String,
    val factValue: String,
    val updatedAt: Long
)

@Entity(tableName = "custom_default_chats")
data class CustomDefaultChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerPhrase: String,
    val variations: String,
    val replyText: String,
    val replyPoolJson: String = "[]",
    val lastRefreshedDate: String = "",
    val isPinned: Boolean = false,
    val usageCount: Int = 0,
    val updatedAt: Long
)

@Entity(tableName = "built_in_command_refreshes")
data class BuiltInCommandRefreshEntity(
    @PrimaryKey val intentKey: String,
    val primaryReply: String,
    val replyPoolJson: String = "[]",
    val lastRefreshedDate: String = "",
    val updatedAt: Long
)

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessages(limit: Int = 20): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface MemoryFactDao {
    @Query("SELECT * FROM memory_facts ORDER BY updatedAt DESC")
    fun observeFacts(): Flow<List<MemoryFactEntity>>

    @Query("SELECT * FROM memory_facts ORDER BY updatedAt DESC")
    suspend fun getAllFacts(): List<MemoryFactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MemoryFactEntity): Long

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory_facts")
    suspend fun clearAll()
}

@Dao
interface CustomDefaultChatDao {
    @Query("SELECT * FROM custom_default_chats ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CustomDefaultChatEntity>>

    @Query("SELECT * FROM custom_default_chats ORDER BY updatedAt DESC")
    suspend fun getAll(): List<CustomDefaultChatEntity>

    @Query("SELECT * FROM custom_default_chats WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CustomDefaultChatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CustomDefaultChatEntity): Long

    @Query("UPDATE custom_default_chats SET usageCount = usageCount + 1, updatedAt = :now WHERE id = :id")
    suspend fun incrementUsage(id: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE custom_default_chats SET isPinned = :pinned, updatedAt = :now WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM custom_default_chats WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM custom_default_chats")
    suspend fun clearAll()
}

@Dao
interface BuiltInCommandRefreshDao {
    @Query("SELECT * FROM built_in_command_refreshes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BuiltInCommandRefreshEntity>>

    @Query("SELECT * FROM built_in_command_refreshes")
    suspend fun getAll(): List<BuiltInCommandRefreshEntity>

    @Query("SELECT * FROM built_in_command_refreshes WHERE intentKey = :intentKey LIMIT 1")
    suspend fun getByKey(intentKey: String): BuiltInCommandRefreshEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<BuiltInCommandRefreshEntity>)

    @Query("DELETE FROM built_in_command_refreshes")
    suspend fun clearAll()
}

@Database(
    entities = [
        ChatMessageEntity::class,
        MemoryFactEntity::class,
        CustomDefaultChatEntity::class,
        BuiltInCommandRefreshEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class VisitronDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun memoryFactDao(): MemoryFactDao
    abstract fun customDefaultChatDao(): CustomDefaultChatDao
    abstract fun builtInCommandRefreshDao(): BuiltInCommandRefreshDao

    companion object {
        @Volatile
        private var INSTANCE: VisitronDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_default_chats` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `triggerPhrase` TEXT NOT NULL,
                        `variations` TEXT NOT NULL,
                        `replyText` TEXT NOT NULL,
                        `usageCount` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `custom_default_chats` ADD COLUMN `replyPoolJson` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE `custom_default_chats` ADD COLUMN `lastRefreshedDate` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `custom_default_chats` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `built_in_command_refreshes` (
                        `intentKey` TEXT NOT NULL,
                        `primaryReply` TEXT NOT NULL,
                        `replyPoolJson` TEXT NOT NULL DEFAULT '[]',
                        `lastRefreshedDate` TEXT NOT NULL DEFAULT '',
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`intentKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): VisitronDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VisitronDatabase::class.java,
                    "visitron_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object ReplyPoolCodec {
    private const val MAX_POOL_SIZE = 6

    fun decode(json: String): List<String> {
        val s = json.trim()
        if (s.isBlank() || s == "[]" || !s.startsWith("[")) return emptyList()
        val result = mutableListOf<String>()
        var i = 1
        val n = s.length
        while (i < n) {
            while (i < n && (s[i].isWhitespace() || s[i] == ',')) i++
            if (i >= n || s[i] == ']') break
            if (s[i] == '"') {
                val (parsed, nextIdx) = readJsonString(s, i)
                val trimmed = parsed.trim()
                if (trimmed.isNotEmpty()) result.add(trimmed)
                i = nextIdx
            } else {
                i++
            }
        }
        return result
    }

    fun encode(items: List<String>): String {
        val cleaned = items.map { it.trim() }.filter { it.isNotEmpty() }
        return cleaned.joinToString(prefix = "[", postfix = "]", separator = ",") { item ->
            buildString {
                append('"')
                for (ch in item) {
                    when (ch) {
                        '"' -> append("\\\"")
                        '\\' -> append("\\\\")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> append(ch)
                    }
                }
                append('"')
            }
        }
    }

    private fun readJsonString(src: String, startQuoteIdx: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startQuoteIdx + 1
        while (i < src.length) {
            val ch = src[i]
            if (ch == '\\' && i + 1 < src.length) {
                when (val esc = src[i + 1]) {
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < src.length) {
                            val code = src.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 6
                            } else {
                                sb.append(esc)
                                i += 2
                            }
                        } else {
                            sb.append(esc)
                            i += 2
                        }
                    }
                    else -> { sb.append(esc); i += 2 }
                }
            } else if (ch == '"') {
                return sb.toString() to (i + 1)
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString() to i
    }

    /**
     * Combines freshly generated replies with existing pool while respecting pinned primary replies.
     * Returns Pair(newPrimaryReply, newSecondaryPool).
     */
    fun mergeReplies(
        currentPrimary: String,
        currentPool: List<String>,
        freshReplies: List<String>,
        isPinned: Boolean
    ): Pair<String, List<String>> {
        val cleanedFresh = freshReplies.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanedFresh.isEmpty()) {
            return currentPrimary to currentPool.take(MAX_POOL_SIZE)
        }

        if (isPinned && currentPrimary.isNotBlank()) {
            val mergedSecondary = (cleanedFresh + currentPool)
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals(currentPrimary, ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(MAX_POOL_SIZE)
            return currentPrimary to mergedSecondary
        }

        val nextPrimary = cleanedFresh.firstOrNull { !it.equals(currentPrimary, ignoreCase = true) }
            ?: cleanedFresh.first()

        val nextSecondary = (cleanedFresh.drop(1) + listOfNotNull(currentPrimary.takeIf { it.isNotBlank() }) + currentPool)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals(nextPrimary, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(MAX_POOL_SIZE)

        return nextPrimary to nextSecondary
    }
}

class VisitronLocalRepository(private val database: VisitronDatabase) {
    private val chatDao = database.chatMessageDao()
    private val memoryDao = database.memoryFactDao()
    private val customChatDao = database.customDefaultChatDao()
    private val builtInRefreshDao = database.builtInCommandRefreshDao()

    val messagesFlow: Flow<List<ChatMessage>> = chatDao.observeMessages().map { list ->
        list.map { ChatMessage(it.id, it.role, it.content, it.timestamp, it.emotionTag) }
    }

    val memoryFactsFlow: Flow<List<MemoryFact>> = memoryDao.observeFacts().map { list ->
        list.map { MemoryFact(it.id, it.factKey, it.factValue, it.updatedAt) }
    }

    val customDefaultChatsFlow: Flow<List<CustomDefaultChat>> = customChatDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val builtInRefreshesFlow: Flow<List<BuiltInCommandRefresh>> = builtInRefreshDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveMessage(role: String, content: String, emotionTag: String = "warm") {
        chatDao.insert(
            ChatMessageEntity(
                role = role,
                content = content,
                timestamp = System.currentTimeMillis(),
                emotionTag = emotionTag
            )
        )
    }

    suspend fun getRecentMessages(limit: Int = 16): List<ChatMessage> {
        return chatDao.getRecentMessages(limit).reversed().map {
            ChatMessage(it.id, it.role, it.content, it.timestamp, it.emotionTag)
        }
    }

    suspend fun clearConversationHistory() {
        chatDao.clearAll()
    }

    suspend fun saveMemoryFact(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        memoryDao.insert(
            MemoryFactEntity(
                factKey = key.trim(),
                factValue = value.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getMemoryFacts(): List<MemoryFact> {
        return memoryDao.getAllFacts().map {
            MemoryFact(it.id, it.factKey, it.factValue, it.updatedAt)
        }
    }

    suspend fun deleteMemoryFact(id: Long) {
        memoryDao.deleteById(id)
    }

    suspend fun clearAllMemory() {
        memoryDao.clearAll()
    }

    suspend fun saveCustomDefaultChat(
        id: Long = 0,
        triggerPhrase: String,
        variations: String,
        replyText: String
    ) {
        val cleanTrigger = triggerPhrase.trim()
        val cleanReply = replyText.trim()
        if (cleanTrigger.isBlank() || cleanReply.isBlank()) return
        val existing = if (id > 0L) {
            customChatDao.getById(id)
        } else {
            customChatDao.getAll().firstOrNull {
                it.triggerPhrase.equals(cleanTrigger, ignoreCase = true)
            }
        }
        val oldPool = existing?.let { ReplyPoolCodec.decode(it.replyPoolJson) }.orEmpty()
        val updatedPool = if (existing != null && !existing.replyText.equals(cleanReply, ignoreCase = true)) {
            (listOf(existing.replyText) + oldPool)
                .filter { !it.equals(cleanReply, ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(6)
        } else {
            oldPool
        }
        customChatDao.insert(
            CustomDefaultChatEntity(
                id = existing?.id ?: id,
                triggerPhrase = cleanTrigger,
                variations = variations.trim().ifBlank { existing?.variations.orEmpty() },
                replyText = cleanReply,
                replyPoolJson = ReplyPoolCodec.encode(updatedPool),
                lastRefreshedDate = existing?.lastRefreshedDate.orEmpty(),
                isPinned = existing?.isPinned ?: false,
                usageCount = existing?.usageCount ?: 0,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getCustomDefaultChats(): List<CustomDefaultChat> {
        return customChatDao.getAll().map { it.toDomain() }
    }

    suspend fun incrementCustomChatUsage(id: Long) {
        customChatDao.incrementUsage(id)
    }

    suspend fun togglePinCustomDefaultChat(id: Long) {
        val current = customChatDao.getById(id) ?: return
        customChatDao.setPinned(id, !current.isPinned)
    }

    suspend fun applyDailyRefreshToCustomChat(
        id: Long,
        freshReplies: List<String>,
        todayDate: String
    ): Boolean {
        val existing = customChatDao.getById(id) ?: return false
        val currentPool = ReplyPoolCodec.decode(existing.replyPoolJson)
        val (newPrimary, newSecondary) = ReplyPoolCodec.mergeReplies(
            currentPrimary = existing.replyText,
            currentPool = currentPool,
            freshReplies = freshReplies,
            isPinned = existing.isPinned
        )
        customChatDao.insert(
            existing.copy(
                replyText = newPrimary,
                replyPoolJson = ReplyPoolCodec.encode(newSecondary),
                lastRefreshedDate = todayDate,
                updatedAt = System.currentTimeMillis()
            )
        )
        return true
    }

    suspend fun getBuiltInRefreshes(): List<BuiltInCommandRefresh> {
        return builtInRefreshDao.getAll().map { it.toDomain() }
    }

    suspend fun applyDailyRefreshesToBuiltIn(
        updates: Map<String, List<String>>,
        todayDate: String
    ): Int {
        if (updates.isEmpty()) return 0
        val existingByKey = builtInRefreshDao.getAll().associateBy { it.intentKey }
        val now = System.currentTimeMillis()
        val entities = updates.mapNotNull { (intentKey, freshReplies) ->
            val cleanFresh = freshReplies.map { it.trim() }.filter { it.isNotBlank() }
            if (cleanFresh.isEmpty()) return@mapNotNull null
            val existing = existingByKey[intentKey]
            val currentPrimary = existing?.primaryReply.orEmpty()
            val currentPool = existing?.let { ReplyPoolCodec.decode(it.replyPoolJson) }.orEmpty()
            val (nextPrimary, nextPool) = ReplyPoolCodec.mergeReplies(
                currentPrimary = currentPrimary,
                currentPool = currentPool,
                freshReplies = cleanFresh,
                isPinned = false
            )
            BuiltInCommandRefreshEntity(
                intentKey = intentKey,
                primaryReply = nextPrimary,
                replyPoolJson = ReplyPoolCodec.encode(nextPool),
                lastRefreshedDate = todayDate,
                updatedAt = now
            )
        }
        if (entities.isNotEmpty()) {
            builtInRefreshDao.upsertAll(entities)
        }
        return entities.size
    }

    suspend fun deleteCustomDefaultChat(id: Long) {
        customChatDao.deleteById(id)
    }

    suspend fun clearCustomDefaultChats() {
        customChatDao.clearAll()
    }

    private fun CustomDefaultChatEntity.toDomain() = CustomDefaultChat(
        id = id,
        triggerPhrase = triggerPhrase,
        variations = variations,
        replyText = replyText,
        replyPool = ReplyPoolCodec.decode(replyPoolJson),
        lastRefreshedDate = lastRefreshedDate,
        isPinned = isPinned,
        usageCount = usageCount,
        updatedAt = updatedAt
    )

    private fun BuiltInCommandRefreshEntity.toDomain() = BuiltInCommandRefresh(
        intentKey = intentKey,
        primaryReply = primaryReply,
        replyPool = ReplyPoolCodec.decode(replyPoolJson),
        lastRefreshedDate = lastRefreshedDate,
        updatedAt = updatedAt
    )
}
