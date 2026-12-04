package vn.personal.todolist

import android.app.Application
import android.content.res.Configuration
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val done: Boolean = false,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val position: Long = 0,
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY position, id")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE done = 0 ORDER BY position, id")
    fun observePending(): Flow<List<Task>>

    @Query("""
        INSERT INTO tasks (title, done, createdAt, position)
        VALUES (:title, 0, :createdAt, (SELECT COALESCE(MAX(position), 0) + 1 FROM tasks))
    """)
    suspend fun append(title: String, createdAt: Long): Long

    @Query("SELECT id FROM tasks ORDER BY position, id")
    suspend fun orderedIds(): List<Long>

    @Query("UPDATE tasks SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Transaction
    suspend fun move(id: Long, targetId: Long) {
        val ids = orderedIds()
        val from = ids.indexOf(id)
        val to = ids.indexOf(targetId)
        if (from < 0 || to < 0 || from == to) return
        val reordered = ids.toMutableList()
        reordered.add(to, reordered.removeAt(from))
        reordered.forEachIndexed { index, taskId -> setPosition(taskId, index + 1) }
    }

    @Query("UPDATE tasks SET done = :done WHERE id = :id AND done != :done")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("UPDATE tasks SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [Task::class], version = 2)
abstract class TaskDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
}

internal val taskOrderMigration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
        db.execSQL("""
            UPDATE tasks SET position = (
                SELECT COUNT(*) FROM tasks AS earlier
                WHERE earlier.createdAt < tasks.createdAt
                   OR (earlier.createdAt = tasks.createdAt AND earlier.id <= tasks.id)
            )
        """.trimIndent())
    }
}

class TaskRepository(private val dao: TaskDao, private val refreshWidgets: suspend () -> Unit) {
    val all = dao.observeAll()
    val pending = dao.observePending()

    suspend fun add(title: String): Long {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty())
        val id = dao.append(trimmed, System.currentTimeMillis())
        refreshWidgets()
        return id
    }

    suspend fun setDone(id: Long, done: Boolean) {
        dao.setDone(id, done)
        refreshWidgets()
    }

    suspend fun rename(id: Long, title: String) {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty())
        dao.rename(id, trimmed)
        refreshWidgets()
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        refreshWidgets()
    }

    suspend fun move(id: Long, targetId: Long) {
        dao.move(id, targetId)
        refreshWidgets()
    }
}

class TodoApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val theme = themePreferences().readTheme()
        applyStartupTheme(theme)
        updateLauncherIcon(theme)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateLauncherIcon(themePreferences().readTheme(), newConfig)
    }

    internal fun onThemeChanged(theme: AppTheme) {
        applyStartupTheme(theme)
        updateLauncherIcon(theme)
        scope.launch { refreshWidgets() }
    }

    private val database by lazy {
        Room.databaseBuilder(this, TaskDatabase::class.java, "tasks.db")
            .addMigrations(taskOrderMigration)
            .build()
    }

    val tasks by lazy { TaskRepository(database.tasks(), ::refreshWidgets) }

    suspend fun refreshWidgets() {
        try {
            TaskWidget().updateAll(this)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("TodoWidget", "Could not refresh the widget", error)
        }
    }
}
