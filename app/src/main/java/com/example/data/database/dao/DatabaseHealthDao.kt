package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Query

@Dao
interface DatabaseHealthDao {
  @Query(
    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%' AND name != 'android_metadata'"
  )
  suspend fun getUserTableCount(): Int

  @Query("SELECT COUNT(*) FROM businesses")
  suspend fun getBusinessProfileCount(): Int

  @Query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%' AND name != 'android_metadata' ORDER BY name ASC")
  suspend fun getAllTableNames(): List<String>
}
