package com.toibek.services

import com.toibek.database.DatabaseFactory
import com.toibek.dto.ServiceResponse
import com.toibek.models.ServiceCategory
import com.toibek.models.ServiceListings
import kotlinx.serialization.json.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.math.BigDecimal
import kotlinx.datetime.Clock
import java.util.UUID

class ServiceListingService {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun createService(
        vendorId: String,
        title: String,
        description: String,
        category: String,
        city: String,
        location: String?,
        phone: String?,
        price: Double,
        currency: String,
        capacity: Int?,
        images: List<String>?,
        amenities: List<String>?
    ): ServiceResponse = DatabaseFactory.dbQuery {
        val parsedCategory = try {
            ServiceCategory.valueOf(category.uppercase())
        } catch (e: IllegalArgumentException) {
            ServiceCategory.RESTAURANT
        }

        val id = ServiceListings.insert {
            it[ServiceListings.vendorId] = UUID.fromString(vendorId)
            it[ServiceListings.title] = title
            it[ServiceListings.description] = description
            it[ServiceListings.category] = parsedCategory.name
            it[ServiceListings.city] = city
            it[ServiceListings.address] = location
            it[ServiceListings.phone] = phone
            it[ServiceListings.price] = BigDecimal.valueOf(price)
            it[ServiceListings.currency] = currency
            it[ServiceListings.capacity] = capacity
            it[ServiceListings.images] = images?.let {
                buildJsonArray { images.forEach { img -> add(img) } }.toString()
            }
            it[ServiceListings.amenities] = amenities?.let {
                buildJsonArray { amenities.forEach { am -> add(am) } }.toString()
            }
        }[ServiceListings.id].value

        rowToService(ServiceListings.select { ServiceListings.id eq id }.single())
    }

    suspend fun getServiceById(id: String): ServiceResponse? = DatabaseFactory.dbQuery {
        ServiceListings.select { ServiceListings.id eq UUID.fromString(id) }
            .map { rowToService(it) }
            .singleOrNull()
    }

    suspend fun updateService(
        id: String,
        title: String?,
        description: String?,
        category: String?,
        city: String?,
        location: String?,
        phone: String?,
        price: Double?,
        currency: String?,
        capacity: Int?,
        images: List<String>?,
        amenities: List<String>?,
        isActive: Boolean?,
        isPopular: Boolean?
    ): ServiceResponse? = DatabaseFactory.dbQuery {
        ServiceListings.update({ ServiceListings.id eq UUID.fromString(id) }) {
            if (title != null) it[ServiceListings.title] = title
            if (description != null) it[ServiceListings.description] = description
            if (category != null) {
                try {
                    val cat = ServiceCategory.valueOf(category.uppercase())
                    it[ServiceListings.category] = cat.name
                } catch (e: IllegalArgumentException) { /* ignore */ }
            }
            if (city != null) it[ServiceListings.city] = city
            if (location != null) it[ServiceListings.address] = location
            if (phone != null) it[ServiceListings.phone] = phone
            if (price != null) it[ServiceListings.price] = BigDecimal.valueOf(price)
            if (currency != null) it[ServiceListings.currency] = currency
            if (capacity != null) it[ServiceListings.capacity] = capacity
            if (images != null) {
                it[ServiceListings.images] = buildJsonArray { images.forEach { img -> add(img) } }.toString()
            }
            if (amenities != null) {
                it[ServiceListings.amenities] = buildJsonArray { amenities.forEach { am -> add(am) } }.toString()
            }
            if (isActive != null) it[ServiceListings.isActive] = isActive
            if (isPopular != null) it[ServiceListings.isPopular] = isPopular
            it[ServiceListings.updatedAt] = Clock.System.now()
        }
        ServiceListings.select { ServiceListings.id eq UUID.fromString(id) }
            .map { rowToService(it) }
            .singleOrNull()
    }

    suspend fun searchServices(
        category: String?,
        city: String?,
        query: String?,
        minPrice: Double?,
        maxPrice: Double?,
        minRating: Double?,
        page: Int,
        pageSize: Int
    ): Pair<List<ServiceResponse>, Int> = DatabaseFactory.dbQuery {
        var q = ServiceListings.select { ServiceListings.isActive eq true }

        category?.let {
            try {
                val cat = ServiceCategory.valueOf(it.uppercase())
                q = q.andWhere { ServiceListings.category eq cat.name }
            } catch (e: IllegalArgumentException) { /* ignore invalid */ }
        }

        city?.let { q = q.andWhere { ServiceListings.city eq it } }

        query?.let {
            val pattern = "%${it.lowercase()}%"
            q = q.andWhere {
                (ServiceListings.title.lowerCase() like pattern) or
                    (ServiceListings.description.lowerCase() like pattern) or
                    (ServiceListings.city.lowerCase() like pattern) or
                    (ServiceListings.address.lowerCase() like pattern)
            }
        }

        minPrice?.let { q = q.andWhere { ServiceListings.price greaterEq BigDecimal.valueOf(it) } }
        maxPrice?.let { q = q.andWhere { ServiceListings.price lessEq BigDecimal.valueOf(it) } }
        minRating?.let { q = q.andWhere { ServiceListings.rating greaterEq BigDecimal.valueOf(it) } }

        val total = q.count().toInt()
        val list = q
            .orderBy(ServiceListings.isPopular, SortOrder.DESC)
            .orderBy(ServiceListings.createdAt, SortOrder.DESC)
            .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
            .map { rowToService(it) }

        Pair(list, total)
    }

    suspend fun getServicesByVendor(vendorId: String, page: Int = 1, pageSize: Int = 20): List<ServiceResponse> =
        DatabaseFactory.dbQuery {
            ServiceListings.select { ServiceListings.vendorId eq UUID.fromString(vendorId) }
                .orderBy(ServiceListings.createdAt, SortOrder.DESC)
                .limit(pageSize, offset = ((page - 1) * pageSize).toLong())
                .map { rowToService(it) }
        }

    suspend fun deleteService(id: String): Boolean = DatabaseFactory.dbQuery {
        ServiceListings.deleteWhere { ServiceListings.id eq UUID.fromString(id) } > 0
    }

    private fun rowToService(row: ResultRow): ServiceResponse {
        val imagesJson = row[ServiceListings.images]
        val amenitiesJson = row[ServiceListings.amenities]

        val images = imagesJson?.let { parseJsonStringList(it) }
        val amenities = amenitiesJson?.let { parseJsonStringList(it) }

        return ServiceResponse(
            id = row[ServiceListings.id].toString(),
            vendorId = row[ServiceListings.vendorId].toString(),
            title = row[ServiceListings.title],
            description = row[ServiceListings.description],
            category = row[ServiceListings.category],
            city = row[ServiceListings.city],
            location = row[ServiceListings.address],
            phone = row[ServiceListings.phone],
            price = row[ServiceListings.price].toDouble(),
            currency = row[ServiceListings.currency],
            capacity = row[ServiceListings.capacity],
            images = images,
            imageUrl = images?.firstOrNull(),
            amenities = amenities,
            rating = row[ServiceListings.rating].toDouble(),
            reviewCount = row[ServiceListings.reviewCount],
            isActive = row[ServiceListings.isActive],
            isPopular = row[ServiceListings.isPopular],
            createdAt = row[ServiceListings.createdAt].toString(),
            updatedAt = row[ServiceListings.updatedAt].toString()
        )
    }

    private fun parseJsonStringList(raw: String): List<String> = try {
        json.parseToJsonElement(raw).jsonArray.map { it.jsonPrimitive.content }
    } catch (e: Exception) {
        emptyList()
    }
}
