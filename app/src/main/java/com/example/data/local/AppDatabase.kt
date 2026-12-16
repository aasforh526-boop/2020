package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import com.example.data.model.ArabicMode
import com.example.data.model.ConnectionType
import com.example.data.model.PrintJobLog
import com.example.data.model.PrintSource
import com.example.data.model.PrintStatus
import com.example.data.model.PrinterProfile
import kotlinx.coroutines.flow.Flow

class AppTypeConverters {
    @TypeConverter fun fromConnectionType(v: ConnectionType): String = v.name
    @TypeConverter fun toConnectionType(v: String): ConnectionType = ConnectionType.valueOf(v)

    @TypeConverter fun fromArabicMode(v: ArabicMode): String = v.name
    @TypeConverter fun toArabicMode(v: String): ArabicMode = ArabicMode.valueOf(v)

    @TypeConverter fun fromPrintSource(v: PrintSource): String = v.name
    @TypeConverter fun toPrintSource(v: String): PrintSource = PrintSource.valueOf(v)

    @TypeConverter fun fromPrintStatus(v: PrintStatus): String = v.name
    @TypeConverter fun toPrintStatus(v: String): PrintStatus = PrintStatus.valueOf(v)
}

@Dao
interface PrinterDao {
    @Query("SELECT * FROM printers ORDER BY isDefault DESC, createdAt DESC")
    fun observeAll(): Flow<List<PrinterProfile>>

    @Query("SELECT * FROM printers ORDER BY isDefault DESC, createdAt DESC")
    suspend fun getAllOnce(): List<PrinterProfile>

    @Query("SELECT * FROM printers WHERE isDefault = 1 LIMIT 1")
    fun observeDefault(): Flow<PrinterProfile?>

    @Query("SELECT * FROM printers WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultOnce(): PrinterProfile?

    @Query("SELECT * FROM printers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PrinterProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(printer: PrinterProfile): Long

    @Update
    suspend fun update(printer: PrinterProfile)

    @Delete
    suspend fun delete(printer: PrinterProfile)

    @Query("UPDATE printers SET isDefault = 0")
    suspend fun clearDefaultFlag()

    @Query("UPDATE printers SET isDefault = 1 WHERE id = :id")
    suspend fun markAsDefault(id: Long)
}

@Dao
interface PrintLogDao {
    @Query("SELECT * FROM print_logs ORDER BY timestamp DESC LIMIT 150")
    fun observeRecent(): Flow<List<PrintJobLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: PrintJobLog): Long

    @Query("DELETE FROM print_logs")
    suspend fun clearAll()
}

@Database(
    entities = [PrinterProfile::class, PrintJobLog::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(AppTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun printerDao(): PrinterDao
    abstract fun printLogDao(): PrintLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rawprint_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
