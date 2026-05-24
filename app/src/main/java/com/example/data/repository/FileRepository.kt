package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.database.WorkspaceFileDao
import com.example.data.model.WorkspaceFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class FileRepository(
    private val context: Context,
    private val workspaceFileDao: WorkspaceFileDao
) {
    val allFiles: Flow<List<WorkspaceFile>> = workspaceFileDao.getAllFiles()

    suspend fun getFileById(id: Int): WorkspaceFile? = withContext(Dispatchers.IO) {
        workspaceFileDao.getFileById(id)
    }

    suspend fun insertFile(file: WorkspaceFile): Long = withContext(Dispatchers.IO) {
        workspaceFileDao.insertFile(file)
    }

    suspend fun updateFile(file: WorkspaceFile) = withContext(Dispatchers.IO) {
        workspaceFileDao.updateFile(file)
    }

    suspend fun deleteFile(file: WorkspaceFile) = withContext(Dispatchers.IO) {
        // First delete the actual physical file from storage
        getPhysicalFile(file.fileName).delete()
        workspaceFileDao.deleteFile(file)
    }

    // Get reference to physical file in apps files directory
    fun getPhysicalFile(fileName: String): File {
        return File(context.filesDir, fileName)
    }

    // Write binary bytes (e.g., pdf output) to storage
    suspend fun writeBytesToDisk(fileName: String, bytes: ByteArray): File = withContext(Dispatchers.IO) {
        val file = getPhysicalFile(fileName)
        FileOutputStream(file).use { fos ->
            fos.write(bytes)
        }
        file
    }

    // Import a file from a content Uri (e.g., PDF picker)
    suspend fun importFileFromUri(uri: Uri, displayName: String, fileType: String): WorkspaceFile = withContext(Dispatchers.IO) {
        // Clean display name of spaces/symbols if needed or use unique name
        val timestamp = System.currentTimeMillis()
        val safeName = "${timestamp}_${displayName.replace(" ", "_")}"
        val destFile = getPhysicalFile(safeName)
        
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            FileOutputStream(destFile).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }
        
        val record = WorkspaceFile(
            fileName = safeName,
            fileType = fileType,
            contentJson = "",
            sizeBytes = destFile.length(),
            lastModified = timestamp
        )
        val id = workspaceFileDao.insertFile(record)
        record.copy(id = id.toInt())
    }
}
