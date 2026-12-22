package com.shortuploader.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

enum class UploadStatus { PENDING, UPLOADING, DONE, FAILED }

@Entity(tableName = "videos")
data class VideoItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val title: String,
    val description: String,
    val status: UploadStatus = UploadStatus.PENDING,
    val scheduledDate: String = "",   // yyyy-MM-dd
    val uploadedAt: Long = 0L,
    val error: String = "",
    val ytVideoId: String = "",
    val fbPostId: String = "",
    val igPostId: String = ""
)

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos ORDER BY id ASC")
    fun observeAll(): Flow<List<VideoItem>>

    @Query("SELECT * FROM videos WHERE status IN ('PENDING','FAILED') ORDER BY id ASC")
    suspend fun pending(): List<VideoItem>

    @Query("SELECT * FROM videos WHERE id = :id")
    suspend fun byId(id: Long): VideoItem?

    @Query("SELECT COUNT(*) FROM videos WHERE status = 'DONE'")
    suspend fun doneCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VideoItem): Long

    @Update
    suspend fun update(item: VideoItem)

    @Delete
    suspend fun delete(item: VideoItem)

    @Query("DELETE FROM videos WHERE status = 'DONE'")
    suspend fun clearDone()
}

@Database(entities = [VideoItem::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao

    companion object {
        fun build(context: android.content.Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "shortuploader.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
