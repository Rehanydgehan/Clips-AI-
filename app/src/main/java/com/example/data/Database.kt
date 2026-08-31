package com.example.data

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
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Caption(
    val id: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String
)

@Serializable
data class Clip(
    val id: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val title: String,
    val description: String,
    val viralScore: Int,
    val reason: String,
    val hook: String,
    val hashtags: List<String>,
    val captions: List<Caption> = emptyList()
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val videoUri: String,
    val filename: String,
    val durationMs: Long,
    val fileSize: Long = 0L,
    val resolution: String = "",
    val createdAt: Long,
    val status: String, // IDLE, ANALYZING_VIDEO, COMPLETED
    val rawAiAnalysisJson: String? = null,
    val clips: List<Clip> = emptyList()
)

class ProjectConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromClipsList(clips: List<Clip>): String {
        return json.encodeToString(clips)
    }

    @TypeConverter
    fun toClipsList(clipsString: String): List<Clip> {
        return try {
            json.decodeFromString(clipsString)
        } catch (e: Exception) {
            emptyList()
        }
    }
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun getAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    fun getProjectById(id: String): Flow<ProjectEntity?>
    
    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getProjectByIdSync(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}

@Database(entities = [ProjectEntity::class], version = 2, exportSchema = false)
@TypeConverters(ProjectConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "viral_clips_db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
