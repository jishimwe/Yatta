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

    @Query("SELECT * FROM libraries WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LibraryEntity?

    @Query("SELECT COUNT(*) FROM libraries")
    suspend fun count(): Int

    /**
     * Re-points a root at a new tree URI **in place**, keeping [LibraryEntity.id] so the FK cascade
     * never fires and every series/comic under it stays attached. Delete-and-re-add would destroy
     * them — see `LibraryRepository.relinkLibrary`.
     */
    @Query("UPDATE libraries SET root_uri = :rootUri, display_name = :displayName WHERE id = :id")
    suspend fun updateRoot(
        id: Long,
        rootUri: String,
        displayName: String,
    )

    @Query("DELETE FROM libraries WHERE id = :id")
    suspend fun deleteById(id: Long)
}
