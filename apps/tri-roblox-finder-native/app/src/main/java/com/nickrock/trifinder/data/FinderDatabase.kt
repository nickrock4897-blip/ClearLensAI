package com.nickrock.trifinder.data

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

@Entity(tableName = "username_checks")
data class UsernameCheck(
    @PrimaryKey val username: String,
    val accountExists: Boolean,
    val checkedAt: Long,
    val userId: String?
)

@Dao
interface UsernameCheckDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(check: UsernameCheck)

    @Query("SELECT EXISTS(SELECT 1 FROM username_checks WHERE username = :username)")
    suspend fun wasChecked(username: String): Boolean

    @Query("SELECT * FROM username_checks WHERE accountExists = 0 ORDER BY checkedAt DESC")
    fun observePossibleMatches(): Flow<List<UsernameCheck>>

    @Query("SELECT * FROM username_checks ORDER BY checkedAt DESC LIMIT 60")
    fun observeHistory(): Flow<List<UsernameCheck>>

    @Query("SELECT COUNT(*) FROM username_checks")
    suspend fun countChecked(): Int

    @Query("SELECT COUNT(*) FROM username_checks WHERE accountExists = 0")
    suspend fun countPossible(): Int
}

@Database(entities = [UsernameCheck::class], version = 1, exportSchema = false)
abstract class FinderDatabase : RoomDatabase() {
    abstract fun checks(): UsernameCheckDao

    companion object {
        @Volatile private var instance: FinderDatabase? = null
        fun get(context: Context): FinderDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinderDatabase::class.java,
                    "tri-username-finder.db"
                ).build().also { instance = it }
            }
    }
}
