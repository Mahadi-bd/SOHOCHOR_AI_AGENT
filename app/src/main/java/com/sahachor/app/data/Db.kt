package com.sahachor.app.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

@Entity(tableName = "conversations") data class Conversation(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val createdAt: Long, val projectId: Long? = null)

/** A project groups chats and carries standing instructions that the agent follows in every chat of the project. */
@Entity(tableName = "projects") data class Project(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val instructions: String, val createdAt: Long)

@Entity(tableName = "messages", indices = [Index("conversationId")])
data class Message(@PrimaryKey(autoGenerate = true) val id: Long = 0, val conversationId: Long, val role: String, val content: String, val createdAt: Long)

/** type: profile | preference | fact | habit — Phase 2 fills this; schema is fixed now so no migration pain later. */
@Entity(tableName = "memories", indices = [Index(value = ["type", "key"], unique = true)])
data class Memory(@PrimaryKey(autoGenerate = true) val id: Long = 0, val type: String, val key: String, val value: String, val importance: Int = 1, val updatedAt: Long)

@Entity(tableName = "tasks") data class TaskItem(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val note: String = "", val dueAt: Long? = null, val done: Boolean = false, val createdAt: Long)

@Entity(tableName = "audit_log") data class AuditLog(@PrimaryKey(autoGenerate = true) val id: Long = 0, val ts: Long, val action: String, val detail: String)

@Dao interface ChatDao {
    @Insert suspend fun insertConversation(c: Conversation): Long
    @Query("SELECT id FROM conversations ORDER BY id LIMIT 1") suspend fun firstConversationId(): Long?
    @Query("SELECT c.* FROM conversations c ORDER BY COALESCE((SELECT MAX(m.createdAt) FROM messages m WHERE m.conversationId = c.id), c.createdAt) DESC") fun conversations(): Flow<List<Conversation>>
    @Query("SELECT * FROM conversations WHERE id = :id") suspend fun conversation(id: Long): Conversation?
    @Query("SELECT c.id FROM conversations c ORDER BY COALESCE((SELECT MAX(m.createdAt) FROM messages m WHERE m.conversationId = c.id), c.createdAt) DESC LIMIT 1") suspend fun latestConversationId(): Long?
    @Query("UPDATE conversations SET title = :title WHERE id = :id") suspend fun rename(id: Long, title: String)
    @Query("UPDATE conversations SET projectId = :pid WHERE id = :id") suspend fun setProject(id: Long, pid: Long?)
    @Query("UPDATE conversations SET projectId = NULL WHERE projectId = :pid") suspend fun clearProject(pid: Long)
    @Query("DELETE FROM messages WHERE conversationId = :id") suspend fun deleteMessagesOf(id: Long)
    @Query("DELETE FROM conversations WHERE id = :id") suspend fun deleteConversation(id: Long)
    @Query("DELETE FROM conversations") suspend fun clearConversations()
    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :id") suspend fun messageCount(id: Long): Int
    @Query("SELECT * FROM messages WHERE content LIKE :q ORDER BY id DESC LIMIT 40") suspend fun searchMessages(q: String): List<Message>
    @Insert suspend fun insertMessage(m: Message): Long
    @Query("DELETE FROM messages") suspend fun clearMessages()
    @Query("SELECT * FROM messages WHERE conversationId = :cid ORDER BY id") fun messages(cid: Long): Flow<List<Message>>
    @Query("SELECT * FROM messages WHERE conversationId = :cid ORDER BY id DESC LIMIT :n") suspend fun lastMessages(cid: Long, n: Int): List<Message>
}

/** One money entry. kind is expense or income; amountMinor is in poisha. */
/** A book of accounts: the personal one, or a shop or any other business. openingMinor is the cash in hand when the book starts. */
@Entity(tableName = "books") data class Book(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val kind: String, val openingMinor: Long, val createdAt: Long)

/** One money entry in a book. kind is one of income, expense, lend, borrow, collect, repay, credit_sale, credit_purchase; party is the person or shop for dues; amountMinor is in poisha. */
@Entity(tableName = "txns") data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val ts: Long, val kind: String, val amountMinor: Long, val category: String, val note: String,
    val bookId: Long = 1, val party: String = "",
)

@Dao interface BookDao {
    @Insert suspend fun insert(b: Book): Long
    @Update suspend fun update(b: Book)
    @Query("SELECT * FROM books ORDER BY id") fun all(): Flow<List<Book>>
    @Query("SELECT * FROM books ORDER BY id") suspend fun allOnce(): List<Book>
    @Query("SELECT * FROM books WHERE id = :id") suspend fun byId(id: Long): Book?
    @Query("SELECT COUNT(*) FROM books") suspend fun count(): Int
}

@Dao interface TxnDao {
    @Insert suspend fun insert(t: Txn): Long
    @Query("DELETE FROM txns WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM txns WHERE id = :id") suspend fun byId(id: Long): Txn?
    @Query("SELECT * FROM txns WHERE bookId = :book ORDER BY ts, id") fun allFlow(book: Long): Flow<List<Txn>>
    @Query("SELECT * FROM txns WHERE bookId = :book ORDER BY ts, id") suspend fun allOf(book: Long): List<Txn>
    @Query("SELECT * FROM txns WHERE bookId = :book ORDER BY ts DESC, id DESC LIMIT :n") suspend fun latest(book: Long, n: Int): List<Txn>
}

@Dao interface ProjectDao {
    @Insert suspend fun insert(p: Project): Long
    @Update suspend fun update(p: Project)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM projects ORDER BY id DESC") fun all(): Flow<List<Project>>
}

@Dao interface MemoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(m: Memory): Long
    @Query("SELECT * FROM memories ORDER BY importance DESC, updatedAt DESC") fun all(): Flow<List<Memory>>
    @Query("SELECT * FROM memories ORDER BY importance DESC, updatedAt DESC LIMIT :n") suspend fun top(n: Int): List<Memory>
    @Query("SELECT * FROM memories WHERE `key` LIKE :q OR value LIKE :q ORDER BY importance DESC, updatedAt DESC LIMIT 10") suspend fun search(q: String): List<Memory>
    @Query("DELETE FROM memories WHERE id = :id") suspend fun delete(id: Long)
}

@Dao interface TaskDao {
    @Insert suspend fun insert(t: TaskItem): Long
    @Update suspend fun update(t: TaskItem)
    @Query("SELECT * FROM tasks WHERE id = :id") suspend fun byId(id: Long): TaskItem?
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM tasks WHERE done = 0 ORDER BY COALESCE(dueAt, 9223372036854775807) LIMIT 50") suspend fun open(): List<TaskItem>
    @Query("SELECT * FROM tasks WHERE done = 0 AND dueAt IS NOT NULL AND dueAt > :now") suspend fun upcoming(now: Long): List<TaskItem>
    @Query("SELECT * FROM tasks ORDER BY done, COALESCE(dueAt, 9223372036854775807)") fun all(): Flow<List<TaskItem>>
}

@Dao interface AuditDao {
    @Insert suspend fun insert(a: AuditLog)
    @Query("SELECT * FROM audit_log ORDER BY id DESC LIMIT :n") suspend fun recent(n: Int): List<AuditLog>
}

/** A website the user asked the agent to watch. goal is plain words; keywords (comma separated) are optional extra filters. */
@Entity(tableName = "watch_sites")
data class WatchSite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val url: String, val name: String, val goal: String, val keywords: String,
    val intervalMin: Int, val lastChecked: Long?, val active: Boolean, val baselined: Boolean, val createdAt: Long,
    /** notify: send a phone notification for new finds. mode: auto | documents | headlines. */
    val notify: Boolean = true, val mode: String = "auto",
)

/** A document or link found on a watched site. baseline = it was already there when watching began (never announced). */
@Entity(tableName = "watch_items", indices = [Index(value = ["siteId", "url"], unique = true)])
data class WatchItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val siteId: Long, val url: String, val title: String,
    val subject: String?, val itemDate: String?, val summary: String?, val discoveredAt: Long, val notified: Boolean, val baseline: Boolean,
)

/** One line per check: what was really read and found (or why it failed). This is the proof the watcher does real work. */
@Entity(tableName = "watch_log")
data class WatchLog(@PrimaryKey(autoGenerate = true) val id: Long = 0, val siteId: Long, val ts: Long, val ok: Boolean, val message: String)

@Dao interface WatchDao {
    @Insert suspend fun insertLog(l: WatchLog)
    @Query("SELECT * FROM watch_log ORDER BY id DESC LIMIT :n") fun recentLogs(n: Int): Flow<List<WatchLog>>
    @Query("SELECT * FROM watch_log WHERE siteId = :id ORDER BY id DESC LIMIT 1") suspend fun lastLog(id: Long): WatchLog?
    @Query("DELETE FROM watch_log WHERE siteId = :id") suspend fun deleteLogsOf(id: Long)
    @Query("DELETE FROM watch_log WHERE siteId = :id AND id NOT IN (SELECT id FROM watch_log WHERE siteId = :id ORDER BY id DESC LIMIT 30)") suspend fun pruneLogs(id: Long)
    @Insert suspend fun insertSite(s: WatchSite): Long
    @Update suspend fun updateSite(s: WatchSite)
    @Query("DELETE FROM watch_sites WHERE id = :id") suspend fun deleteSite(id: Long)
    @Query("DELETE FROM watch_items WHERE siteId = :id") suspend fun deleteItemsOf(id: Long)
    @Query("SELECT * FROM watch_sites ORDER BY id DESC") fun sites(): Flow<List<WatchSite>>
    @Query("SELECT * FROM watch_sites WHERE active = 1") suspend fun activeSites(): List<WatchSite>
    @Query("SELECT * FROM watch_sites ORDER BY id") suspend fun allSites(): List<WatchSite>
    @Query("SELECT * FROM watch_sites WHERE id = :id") suspend fun siteById(id: Long): WatchSite?
    @Query("SELECT * FROM watch_sites WHERE url = :url LIMIT 1") suspend fun siteByUrl(url: String): WatchSite?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertItem(i: WatchItem): Long // -1 when the link is already known
    @Query("SELECT url FROM watch_items WHERE siteId = :id") suspend fun knownUrls(id: Long): List<String>
    @Query("SELECT * FROM watch_items WHERE baseline = 0 ORDER BY discoveredAt DESC LIMIT :n") fun recentItems(n: Int): Flow<List<WatchItem>>
}

/** Adds the watcher tables without touching chats, tasks, memories or the audit log. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `watch_sites` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, `name` TEXT NOT NULL, `goal` TEXT NOT NULL, `keywords` TEXT NOT NULL, `intervalMin` INTEGER NOT NULL, `lastChecked` INTEGER, `active` INTEGER NOT NULL, `baselined` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `watch_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `siteId` INTEGER NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `subject` TEXT, `itemDate` TEXT, `summary` TEXT, `discoveredAt` INTEGER NOT NULL, `notified` INTEGER NOT NULL, `baseline` INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_watch_items_siteId_url` ON `watch_items` (`siteId`, `url`)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `watch_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `siteId` INTEGER NOT NULL, `ts` INTEGER NOT NULL, `ok` INTEGER NOT NULL, `message` TEXT NOT NULL)")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `conversations` ADD COLUMN `projectId` INTEGER")
        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `instructions` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("ALTER TABLE `watch_sites` ADD COLUMN `notify` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `watch_sites` ADD COLUMN `mode` TEXT NOT NULL DEFAULT 'auto'")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `txns` ADD COLUMN `bookId` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `txns` ADD COLUMN `party` TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS `books` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, `openingMinor` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `txns` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ts` INTEGER NOT NULL, `kind` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `category` TEXT NOT NULL, `note` TEXT NOT NULL)")
    }
}

@Database(entities = [Conversation::class, Message::class, Memory::class, TaskItem::class, AuditLog::class, WatchSite::class, WatchItem::class, WatchLog::class, Project::class, Txn::class, Book::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chat(): ChatDao
    abstract fun memory(): MemoryDao
    abstract fun tasks(): TaskDao
    abstract fun audit(): AuditDao
    abstract fun watch(): WatchDao
    abstract fun projects(): ProjectDao
    abstract fun txns(): TxnDao
    abstract fun books(): BookDao

    companion object {
        private const val NAME = "sahachor.db"

        /** Opens the SQLCipher-encrypted DB. Returns null (never crashes) if the passphrase is unavailable or the file is unreadable. */
        fun open(context: Context, passphrase: ByteArray?): AppDatabase? {
            if (passphrase == null) return null
            return try {
                System.loadLibrary("sqlcipher")
                val db = Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                    .openHelperFactory(SupportOpenHelperFactory(passphrase))
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                db.openHelper.writableDatabase // force open now so a wrong key fails here, not later in the UI
                db
            } catch (e: Exception) {
                // Keep the unreadable file (never silently delete user data) so it can be recovered or exported later.
                val f = context.getDatabasePath(NAME)
                if (f.exists()) f.renameTo(File(f.parentFile, "$NAME.unreadable-${System.currentTimeMillis()}"))
                null
            }
        }
    }
}
