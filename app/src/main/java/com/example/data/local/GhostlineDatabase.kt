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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_messages")
data class LocalMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderId: String,
    val recipientId: String,
    val ciphertextBase64: String,
    val ivBase64: String,
    val messageType: String,
    val status: String,
    val edited: Boolean,
    val deletedForAll: Boolean,
    val reactionEmoji: String?,
    val replyToId: String?,
    val expiresAtEpochMs: Long,
    val createdAtEpochMs: Long
)

@Entity(tableName = "outbound_queue")
data class OutboundQueueEntity(
    @PrimaryKey val localId: String,
    val conversationId: String,
    val recipientId: String,
    val peerPublicKeyBase64: String,
    val ciphertextBase64: String,
    val ivBase64: String,
    val disappearingSeconds: Int,
    val replyToId: String?,
    val createdAtEpochMs: Long
)

@Entity(tableName = "chat_locks")
data class ChatLockEntity(
    @PrimaryKey val conversationId: String,
    val saltBase64: String,
    val verifierBase64: String,
    val hideFromList: Boolean = false,
    val lockedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "conversation_prefs")
data class ConversationPrefEntity(
    @PrimaryKey val conversationId: String,
    val wallpaperId: String = "DEFAULT",
    val muted: Boolean = false,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val draftText: String = "",
    val clearedBeforeEpochMs: Long = 0L
)

@Entity(tableName = "security_events")
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String,
    val summary: String,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

@Dao
interface GhostlineLocalDao {
    @Query("SELECT * FROM local_messages WHERE conversationId = :conversationId ORDER BY createdAtEpochMs ASC")
    fun observeMessages(conversationId: String): Flow<List<LocalMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<LocalMessageEntity>)

    @Query("DELETE FROM local_messages WHERE conversationId = :conversationId")
    suspend fun clearConversationMessages(conversationId: String)

    @Query("DELETE FROM local_messages")
    suspend fun wipeAllMessages()

    @Query("SELECT * FROM outbound_queue ORDER BY createdAtEpochMs ASC")
    fun observeOutboundQueue(): Flow<List<OutboundQueueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueMessage(item: OutboundQueueEntity)

    @Query("DELETE FROM outbound_queue WHERE localId = :localId")
    suspend fun removeQueuedMessage(localId: String)

    @Query("SELECT * FROM chat_locks")
    fun observeChatLocks(): Flow<List<ChatLockEntity>>

    @Query("SELECT * FROM chat_locks WHERE conversationId = :conversationId LIMIT 1")
    suspend fun getChatLock(conversationId: String): ChatLockEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChatLock(lock: ChatLockEntity)

    @Query("DELETE FROM chat_locks WHERE conversationId = :conversationId")
    suspend fun deleteChatLock(conversationId: String)

    @Query("SELECT * FROM conversation_prefs")
    fun observeConversationPrefs(): Flow<List<ConversationPrefEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversationPref(pref: ConversationPrefEntity)

    @Query("SELECT * FROM security_events ORDER BY timestampEpochMs DESC LIMIT 100")
    fun observeSecurityEvents(): Flow<List<SecurityEventEntity>>

    @Insert
    suspend fun insertSecurityEvent(event: SecurityEventEntity)

    @Query("DELETE FROM security_events")
    suspend fun clearSecurityEvents()
}

@Database(
    entities = [
        LocalMessageEntity::class,
        OutboundQueueEntity::class,
        ChatLockEntity::class,
        ConversationPrefEntity::class,
        SecurityEventEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class GhostlineDatabase : RoomDatabase() {
    abstract fun dao(): GhostlineLocalDao

    companion object {
        @Volatile
        private var INSTANCE: GhostlineDatabase? = null

        fun getInstance(context: Context): GhostlineDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GhostlineDatabase::class.java,
                    "ghostline_local.db"
                ).fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
