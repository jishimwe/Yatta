package com.jpishimwe.yatta.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ReadProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: ReadProgressEntity)

    @Query("SELECT * FROM read_progress WHERE comic_hash = :hash LIMIT 1")
    suspend fun getByHash(hash: String): ReadProgressEntity?

    @Query("DELETE FROM read_progress WHERE comic_hash = :hash")
    suspend fun deleteByHash(hash: String)
}
