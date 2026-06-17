package com.toibek.services

import com.toibek.database.DatabaseFactory
import com.toibek.models.*
import kotlinx.serialization.json.*
import org.jetbrains.exposed.sql.*
import org.mindrot.jbcrypt.BCrypt
import java.math.BigDecimal
import java.util.UUID

class SeedDataService {
    suspend fun seedDatabase() {
        DatabaseFactory.dbQuery {
            val adminId = seedUser("admin@toibek.kg", "Админ", "ToiBek", UserRole.ADMIN, "+996700000000")
            val vendor1Id = seedUser("toihana@toibek.kg", "Айбек", "Тойхана-Холдинг", UserRole.VENDOR, "+996555111222")
            val vendor2Id = seedUser("artists@toibek.kg", "Гульнара", "Арт-Студия", UserRole.VENDOR, "+996555333444")
            val customer1Id = seedUser("aigul@toibek.kg", "Айгуль", "Жолдошева", UserRole.CUSTOMER, "+996700111222")
            val customer2Id = seedUser("nurbek@toibek.kg", "Нурбек", "Калыков", UserRole.CUSTOMER, "+996700333444")

            seedServices(adminId, vendor1Id, vendor2Id)

            println("✅ ToiBek database seeded.")
            println("👤 Тестовые пользователи (пароль для всех — password123):")
            println("   admin@toibek.kg     [ADMIN]")
            println("   toihana@toibek.kg   [VENDOR]")
            println("   artists@toibek.kg   [VENDOR]")
            println("   aigul@toibek.kg     [CUSTOMER]")
            println("   nurbek@toibek.kg    [CUSTOMER]")
        }
    }

    private fun seedUser(email: String, firstName: String, lastName: String, role: UserRole, phoneNum: String): UUID {
        val existing = Users.select { Users.email eq email }.singleOrNull()
        if (existing != null) return existing[Users.id].value

        return Users.insert {
            it[Users.email] = email
            it[passwordHash] = BCrypt.hashpw("password123", BCrypt.gensalt())
            it[Users.firstName] = firstName
            it[Users.lastName] = lastName
            it[phone] = phoneNum
            it[Users.role] = role.name
            it[isActive] = true
        }[Users.id].value
    }

    private fun seedServices(adminId: UUID, vendor1Id: UUID, vendor2Id: UUID) {
        // RESTAURANT — тойхана
        createService(
            vendorId = vendor1Id,
            title = "Той-хана \"Манас Ордо\"",
            description = "Большой банкетный зал в центре Бишкека на 250 гостей. Национальная и европейская кухня, живая музыка, парковка.",
            category = ServiceCategory.RESTAURANT,
            city = "Бишкек",
            address = "ул. Айни, 23",
            phone = "+996312900100",
            price = BigDecimal("180000"),
            capacity = 250,
            isPopular = true,
            images = listOf(
                "https://images.unsplash.com/photo-1519167758481-83f550bb49b3?w=900",
                "https://images.unsplash.com/photo-1414235077428-338989a2e8c0?w=900"
            ),
            amenities = listOf("Парковка", "Сцена", "Кухня халал", "Кондиционер", "Wi-Fi", "Детская комната")
        )

        createService(
            vendorId = vendor1Id,
            title = "Той-хана \"Алай\"",
            description = "Уютный ресторан в Оше с летней террасой, на 120 гостей. Идеально для нике-той и кыз узатуу.",
            category = ServiceCategory.RESTAURANT,
            city = "Ош",
            address = "ул. Курманжан Датка, 78",
            phone = "+996322455500",
            price = BigDecimal("95000"),
            capacity = 120,
            images = listOf("https://images.unsplash.com/photo-1555396273-367ea4eb4db5?w=900"),
            amenities = listOf("Терраса", "Парковка", "Кухня халал", "Wi-Fi")
        )

        createService(
            vendorId = vendor1Id,
            title = "Банкетный зал \"Ала-Тоо\"",
            description = "Современный зал с панорамными окнами, на 180 гостей. Подойдёт для бешик-той и юбилеев.",
            category = ServiceCategory.RESTAURANT,
            city = "Бишкек",
            address = "пр. Чуй, 142",
            phone = "+996312600400",
            price = BigDecimal("140000"),
            capacity = 180,
            isPopular = true,
            images = listOf("https://images.unsplash.com/photo-1530023367847-a683933f4172?w=900"),
            amenities = listOf("Панорамные окна", "Парковка", "Звуковая система", "Wi-Fi")
        )

        // ARTIST — артисты
        createService(
            vendorId = vendor2Id,
            title = "Комузист Мирлан",
            description = "Профессиональный комузист с 15-летним стажем. Народные кюу, авторские произведения, аккомпанемент.",
            category = ServiceCategory.ARTIST,
            city = "Бишкек",
            address = null,
            phone = "+996700123456",
            price = BigDecimal("15000"),
            capacity = null,
            images = listOf("https://images.unsplash.com/photo-1511192336575-5a79af67a629?w=900"),
            amenities = listOf("Свой инструмент", "Костюм национальный", "До 2 часов")
        )

        createService(
            vendorId = vendor2Id,
            title = "Группа \"Нур\"",
            description = "Современная эстрадная группа: 2 вокалиста + клавиши + гитара. Эстрада, шансон, национальные хиты.",
            category = ServiceCategory.ARTIST,
            city = "Бишкек",
            address = null,
            phone = "+996700456789",
            price = BigDecimal("45000"),
            capacity = null,
            isPopular = true,
            images = listOf("https://images.unsplash.com/photo-1501386761578-eac5c94b800a?w=900"),
            amenities = listOf("Своё оборудование", "Свет", "До 4 часов", "Караоке для гостей")
        )

        createService(
            vendorId = vendor2Id,
            title = "Манасчи Талантбек",
            description = "Сказитель эпоса Манас. Краткая глава для торжественной части — 15-30 минут.",
            category = ServiceCategory.ARTIST,
            city = "Бишкек",
            address = null,
            phone = "+996700987654",
            price = BigDecimal("20000"),
            capacity = null,
            images = listOf("https://images.unsplash.com/photo-1485579149621-3123dd979885?w=900"),
            amenities = listOf("Национальный костюм")
        )

        // HOST — ведущие
        createService(
            vendorId = vendor2Id,
            title = "Тамада Бакыт Асанов",
            description = "Ведущий свадеб и юбилеев. Двуязычный (кыргызский + русский). 8 лет опыта, более 400 мероприятий.",
            category = ServiceCategory.HOST,
            city = "Бишкек",
            address = null,
            phone = "+996700234567",
            price = BigDecimal("25000"),
            capacity = null,
            isPopular = true,
            images = listOf("https://images.unsplash.com/photo-1556761175-b413da4baf72?w=900"),
            amenities = listOf("Двуязычный", "Сценарии под ключ", "Конкурсы", "Микрофон свой")
        )

        createService(
            vendorId = vendor2Id,
            title = "Ведущая Динара",
            description = "Ведущая для женских торжеств — кыз узатуу, бешик той. Мягкая подача, авторские сценарии.",
            category = ServiceCategory.HOST,
            city = "Бишкек",
            address = null,
            phone = "+996700345678",
            price = BigDecimal("18000"),
            capacity = null,
            images = listOf("https://images.unsplash.com/photo-1573497019418-b400bb3ab074?w=900"),
            amenities = listOf("Двуязычная", "До 3 часов", "Реквизит")
        )

        // DECORATION — оформление
        createService(
            vendorId = adminId,
            title = "Оформление зала \"Ак-Шумкар\"",
            description = "Декор тойхан: цветочные арки, ткани, президиум, чий и тушуки. Кыргызская тематика.",
            category = ServiceCategory.DECORATION,
            city = "Бишкек",
            address = "ул. Боконбаева, 56",
            phone = "+996700111000",
            price = BigDecimal("60000"),
            capacity = null,
            images = listOf("https://images.unsplash.com/photo-1519741497674-611481863552?w=900"),
            amenities = listOf("Выезд бесплатно", "Цветы свежие", "Президиум", "Чий, тушук")
        )

        createService(
            vendorId = adminId,
            title = "Декор-студия \"Күмүш\"",
            description = "Современное минималистичное оформление: воздушные шары, неоновые надписи, фотозоны.",
            category = ServiceCategory.DECORATION,
            city = "Бишкек",
            address = "пр. Манаса, 87",
            phone = "+996700222000",
            price = BigDecimal("35000"),
            capacity = null,
            images = listOf("https://images.unsplash.com/photo-1530103862676-de8c9debad1d?w=900"),
            amenities = listOf("Шары", "Неон", "Фотозона", "Свет")
        )

        // EQUIPMENT — оборудование
        createService(
            vendorId = adminId,
            title = "Аренда звука и света \"Pro Sound\"",
            description = "Профессиональное звуковое и световое оборудование с инженером. Колонки до 5 кВт.",
            category = ServiceCategory.EQUIPMENT,
            city = "Бишкек",
            address = "ул. Юнусалиева, 12",
            phone = "+996700333000",
            price = BigDecimal("30000"),
            capacity = null,
            isPopular = true,
            images = listOf("https://images.unsplash.com/photo-1493225457124-a3eb161ffa5f?w=900"),
            amenities = listOf("Инженер", "Колонки 5 кВт", "Свет", "Радиомикрофоны")
        )

        createService(
            vendorId = adminId,
            title = "Аренда юрты",
            description = "Кыргызская юрта 6 канатов с тушуками и чием. Установка на участке заказчика.",
            category = ServiceCategory.EQUIPMENT,
            city = "Бишкек",
            address = null,
            phone = "+996700444000",
            price = BigDecimal("22000"),
            capacity = 30,
            images = listOf("https://images.unsplash.com/photo-1604908176997-125f25cc6f3d?w=900"),
            amenities = listOf("Установка", "Демонтаж", "Тушук", "Чий", "Шырдак")
        )
    }

    private fun createService(
        vendorId: UUID,
        title: String,
        description: String,
        category: ServiceCategory,
        city: String,
        address: String?,
        phone: String?,
        price: BigDecimal,
        capacity: Int?,
        images: List<String>?,
        amenities: List<String>?,
        isPopular: Boolean = false
    ): UUID? {
        val existing = ServiceListings.select {
            (ServiceListings.vendorId eq vendorId) and (ServiceListings.title eq title)
        }.singleOrNull()
        if (existing != null) return existing[ServiceListings.id].value

        val imagesJson = images?.let {
            buildJsonArray { it.forEach { img -> add(img) } }.toString()
        }
        val amenitiesJson = amenities?.let {
            buildJsonArray { it.forEach { am -> add(am) } }.toString()
        }

        return ServiceListings.insert {
            it[ServiceListings.vendorId] = vendorId
            it[ServiceListings.title] = title
            it[ServiceListings.description] = description
            it[ServiceListings.category] = category.name
            it[ServiceListings.city] = city
            it[ServiceListings.address] = address
            it[ServiceListings.phone] = phone
            it[ServiceListings.price] = price
            it[ServiceListings.currency] = "KGS"
            it[ServiceListings.capacity] = capacity
            it[ServiceListings.images] = imagesJson
            it[ServiceListings.amenities] = amenitiesJson
            it[ServiceListings.isActive] = true
            it[ServiceListings.isPopular] = isPopular
        }[ServiceListings.id].value
    }
}
