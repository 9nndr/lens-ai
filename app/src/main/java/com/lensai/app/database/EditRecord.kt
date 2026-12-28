package com.lensai.app.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "edits")
data class EditRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalPath: String,
    val editedPath: String,
    val timestamp: Long,
    val presetName: String,
    val editType: String,
    val params: String,
)
