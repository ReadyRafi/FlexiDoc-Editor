package com.example.data.database

import androidx.room.*
import com.example.data.model.WorkspaceFile
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceFileDao {
    @Query("SELECT * FROM workspace_files ORDER BY lastModified DESC")
    fun getAllFiles(): Flow<List<WorkspaceFile>>

    @Query("SELECT * FROM workspace_files WHERE id = :id")
    suspend fun getFileById(id: Int): WorkspaceFile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFile(file: WorkspaceFile): Long

    @Update
    suspend fun updateFile(file: WorkspaceFile)

    @Delete
    suspend fun deleteFile(file: WorkspaceFile)

    @Query("DELETE FROM workspace_files WHERE id = :id")
    suspend fun deleteFileById(id: Int)
}
