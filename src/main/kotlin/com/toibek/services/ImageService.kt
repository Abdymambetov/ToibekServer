package com.toibek.services

import com.toibek.database.DatabaseFactory
import com.toibek.models.ServiceListings
import io.ktor.server.config.*
import kotlinx.serialization.json.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.io.File
import java.util.UUID

class ImageService {
    private var uploadDirectory: String = "./uploads"
    private var baseUrl: String = "http://localhost:8080"
    private var maxFileSizeBytes: Long = 10 * 1024 * 1024
    private val allowedMimeTypes = setOf("image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif")

    fun init(config: ApplicationConfig) {
        uploadDirectory = config.property("uploads.directory").getString()
        baseUrl = config.property("uploads.baseUrl").getString()
        val maxFileSizeMB = config.property("uploads.maxFileSize").getString().toIntOrNull() ?: 10
        maxFileSizeBytes = maxFileSizeMB * 1024L * 1024L

        val uploadDir = File(uploadDirectory)
        if (!uploadDir.exists()) uploadDir.mkdirs()
        File(uploadDir, "services").mkdirs()
        File(uploadDir, "users").mkdirs()
    }

    suspend fun uploadImage(
        fileBytes: ByteArray,
        fileName: String,
        contentType: String,
        serviceId: String? = null,
        userId: String? = null
    ): ImageUploadResult {
        if (!allowedMimeTypes.contains(contentType.lowercase())) {
            throw ImageUploadException("Invalid file type. Allowed types: ${allowedMimeTypes.joinToString()}")
        }
        if (fileBytes.size > maxFileSizeBytes) {
            throw ImageUploadException("File size exceeds maximum allowed size of ${maxFileSizeBytes / (1024 * 1024)}MB")
        }

        val fileExtension = fileName.substringAfterLast('.', "")
        val uniqueFileName = "${UUID.randomUUID()}.$fileExtension"

        val subdirectory = when {
            serviceId != null -> "services"
            userId != null -> "users"
            else -> "general"
        }

        val targetDir = File(uploadDirectory, subdirectory)
        targetDir.mkdirs()

        val targetFile = File(targetDir, uniqueFileName)
        targetFile.writeBytes(fileBytes)

        val imageUrl = "/uploads/$subdirectory/$uniqueFileName"

        if (serviceId != null) {
            addImageToService(serviceId, imageUrl)
        }

        return ImageUploadResult(
            url = imageUrl,
            fileName = uniqueFileName,
            originalFileName = fileName,
            size = fileBytes.size,
            contentType = contentType
        )
    }

    suspend fun deleteImage(imageUrl: String, serviceId: String? = null): Boolean = DatabaseFactory.dbQuery {
        try {
            val fileName = imageUrl.substringAfterLast("/")
            val subdirectory = when {
                imageUrl.contains("/services/") -> "services"
                imageUrl.contains("/users/") -> "users"
                else -> "general"
            }

            val file = File(uploadDirectory, "$subdirectory/$fileName")

            if (serviceId != null) {
                removeImageFromService(serviceId, imageUrl)
            }

            if (file.exists()) {
                file.delete()
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun getServiceImages(serviceId: String): List<String> = DatabaseFactory.dbQuery {
        val service = ServiceListings.select { ServiceListings.id eq UUID.fromString(serviceId) }.singleOrNull()
            ?: return@dbQuery emptyList()

        val imagesJson = service[ServiceListings.images] ?: return@dbQuery emptyList()

        try {
            Json.parseToJsonElement(imagesJson).jsonArray.map { it.jsonPrimitive.content }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun addImageToService(serviceId: String, imageUrl: String) = DatabaseFactory.dbQuery {
        val service = ServiceListings.select { ServiceListings.id eq UUID.fromString(serviceId) }.singleOrNull()
            ?: return@dbQuery

        val current = parseImages(service[ServiceListings.images]).toMutableList()
        if (!current.contains(imageUrl)) {
            current.add(imageUrl)
            ServiceListings.update({ ServiceListings.id eq UUID.fromString(serviceId) }) {
                it[ServiceListings.images] = buildJsonArray { current.forEach { img -> add(img) } }.toString()
            }
        }
    }

    private suspend fun removeImageFromService(serviceId: String, imageUrl: String) = DatabaseFactory.dbQuery {
        val service = ServiceListings.select { ServiceListings.id eq UUID.fromString(serviceId) }.singleOrNull()
            ?: return@dbQuery

        val current = parseImages(service[ServiceListings.images]).toMutableList()
        if (current.remove(imageUrl)) {
            ServiceListings.update({ ServiceListings.id eq UUID.fromString(serviceId) }) {
                it[ServiceListings.images] = if (current.isEmpty()) null
                    else buildJsonArray { current.forEach { img -> add(img) } }.toString()
            }
        }
    }

    private fun parseImages(raw: String?): List<String> {
        if (raw == null) return emptyList()
        return try {
            Json.parseToJsonElement(raw).jsonArray.map { it.jsonPrimitive.content }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun validateImageFile(fileName: String, contentType: String, size: Long): ValidationResult {
        val errors = mutableListOf<String>()

        if (!allowedMimeTypes.contains(contentType.lowercase())) {
            errors.add("Invalid file type. Allowed: ${allowedMimeTypes.joinToString()}")
        }
        if (size > maxFileSizeBytes) {
            errors.add("File size ${size / (1024 * 1024)}MB exceeds maximum ${maxFileSizeBytes / (1024 * 1024)}MB")
        }
        val extension = fileName.substringAfterLast('.', "").lowercase()
        val allowedExtensions = setOf("jpg", "jpeg", "png", "webp", "gif")
        if (extension !in allowedExtensions) {
            errors.add("Invalid file extension. Allowed: ${allowedExtensions.joinToString()}")
        }

        return ValidationResult(isValid = errors.isEmpty(), errors = errors)
    }
}

data class ImageUploadResult(
    val url: String,
    val fileName: String,
    val originalFileName: String,
    val size: Int,
    val contentType: String
)

data class ValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)

class ImageUploadException(message: String) : Exception(message)
