package com.jpishimwe.yatta.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(library: LibraryEntity): Long

    @Query("SELECT * FROM libraries ORDER BY added_at ASC")
    fun getAll(): Flow<List<LibraryEntity>>

    @Query("SELECT * FROM libraries WHERE root_uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): LibraryEntity?

    @Query("DELETE FROM libraries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM libraries")
    suspend fun deleteAll()

    @Query("SELECT * FROM libraries ORDER BY added_at ASC LIMIT 1")
    suspend fun getFirst(): LibraryEntity?
}
