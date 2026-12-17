package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val studioMode: String,
    val languageCode: String,
    val categoryId: String,
    val updatedAt: Long,
    val createdAt: Long,
    val lastExportPath: String?,
    val payloadJson: String
)

@Entity(tableName = "characters")
data class CharacterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val styleTag: String,
    val createdAt: Long,
    val payloadJson: String
)

@Entity(tableName = "reusable_assets")
data class ReusableAssetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val assetType: String, // "IMAGE_2D", "BACKDROP", "MODEL_3D", "AUDIO"
    val localPath: String,
    val createdAt: Long
)
