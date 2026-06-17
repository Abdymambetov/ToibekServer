package com.toibek.routing

import com.toibek.dto.SeedResponse
import com.toibek.dto.SeedInfoResponse
import com.toibek.dto.TestUserInfo
import com.toibek.dto.ErrorResponse
import com.toibek.services.SeedDataService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.seedRoutes() {
    val testUsers = mapOf(
        "admin" to TestUserInfo("admin@toibek.kg", "password123", "ADMIN"),
        "vendor1" to TestUserInfo("toihana@toibek.kg", "password123", "VENDOR"),
        "vendor2" to TestUserInfo("artists@toibek.kg", "password123", "VENDOR"),
        "customer1" to TestUserInfo("aigul@toibek.kg", "password123", "CUSTOMER"),
        "customer2" to TestUserInfo("nurbek@toibek.kg", "password123", "CUSTOMER")
    )

    val sampleServices = listOf(
        "Той-хана \"Манас Ордо\" (RESTAURANT)",
        "Той-хана \"Алай\" (RESTAURANT)",
        "Банкетный зал \"Ала-Тоо\" (RESTAURANT)",
        "Комузист Мирлан (ARTIST)",
        "Группа \"Нур\" (ARTIST)",
        "Манасчи Талантбек (ARTIST)",
        "Тамада Бакыт Асанов (HOST)",
        "Ведущая Динара (HOST)",
        "Оформление зала \"Ак-Шумкар\" (DECORATION)",
        "Декор-студия \"Күмүш\" (DECORATION)",
        "Аренда звука и света \"Pro Sound\" (EQUIPMENT)",
        "Аренда юрты (EQUIPMENT)"
    )

    route("/seed") {
        post {
            try {
                SeedDataService().seedDatabase()
                call.respond(
                    HttpStatusCode.OK,
                    SeedResponse(
                        message = "Database seeded successfully",
                        testUsers = testUsers,
                        note = "Все тестовые пользователи имеют пароль: password123"
                    )
                )
            } catch (e: Exception) {
                call.respond(
                    HttpStatusCode.InternalServerError,
                    ErrorResponse(e.message ?: "Failed to seed database")
                )
            }
        }

        get {
            call.respond(
                HttpStatusCode.OK,
                SeedInfoResponse(
                    message = "POST /seed чтобы заполнить БД демо-данными ToiBek",
                    testUsers = testUsers,
                    sampleListings = sampleServices
                )
            )
        }
    }
}
