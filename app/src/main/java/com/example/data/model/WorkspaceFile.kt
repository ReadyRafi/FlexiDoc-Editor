package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workspace_files")
data class WorkspaceFile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fileName: String,
    val fileType: String, // "DOCUMENT", "PRESENTATION", "PDF"
    val contentJson: String, // Stores text layout or slide hierarchy
    val sizeBytes: Long,
    val lastModified: Long = System.currentTimeMillis()
)
