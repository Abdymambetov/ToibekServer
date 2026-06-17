package com.toibek.services

import com.toibek.database.DatabaseFactory
import com.toibek.dto.DayAvailabilityResponse
import com.toibek.dto.MonthAvailabilityResponse
import com.toibek.models.Availabilities
import com.toibek.models.AvailabilityStatus
import com.toibek.models.BookingStatus
import com.toibek.models.Bookings
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.util.UUID

class AvailabilityService {
    /**
     * FREE/BOOKED/OFF for every day of [year]-[month].
     *  - default FREE
     *  - explicit Availabilities row overrides default (vendor marks OFF / re-opens)
     *  - any PENDING/CONFIRMED booking on that day forces BOOKED
     */
    suspend fun getMonthAvailability(serviceId: String, year: Int, month: Int): MonthAvailabilityResponse =
        DatabaseFactory.dbQuery {
            val first = LocalDate(year, month, 1)
            val last = if (month == 12) LocalDate(year + 1, 1, 1) else LocalDate(year, month + 1, 1)
            val dayCount = first.daysUntil(last)

            val sid = UUID.fromString(serviceId)

            val explicit = Availabilities.select {
                (Availabilities.serviceId eq sid) and
                    (Availabilities.date greaterEq first) and
                    (Availabilities.date less last)
            }.associate { row ->
                row[Availabilities.date] to row[Availabilities.status]
            }

            val booked = Bookings.select {
                (Bookings.serviceId eq sid) and
                    (Bookings.status.inList(listOf(BookingStatus.PENDING.name, BookingStatus.CONFIRMED.name))) and
                    (Bookings.eventDate greaterEq first) and
                    (Bookings.eventDate less last)
            }.map { it[Bookings.eventDate] }.toSet()

            val days = (0 until dayCount).map { offset ->
                val date = first.plus(offset, DateTimeUnit.DAY)
                val status = when {
                    date in booked -> AvailabilityStatus.BOOKED.name
                    explicit[date] != null -> explicit[date]!!
                    else -> AvailabilityStatus.FREE.name
                }
                DayAvailabilityResponse(date = date.toString(), status = status)
            }

            MonthAvailabilityResponse(
                serviceId = serviceId,
                month = "%04d-%02d".format(year, month),
                days = days
            )
        }

    suspend fun setStatus(serviceId: String, date: LocalDate, status: AvailabilityStatus) {
        DatabaseFactory.dbQuery {
            val sid = UUID.fromString(serviceId)
            val existing = Availabilities.select {
                (Availabilities.serviceId eq sid) and (Availabilities.date eq date)
            }.singleOrNull()

            if (existing != null) {
                Availabilities.update({
                    (Availabilities.serviceId eq sid) and (Availabilities.date eq date)
                }) {
                    it[Availabilities.status] = status.name
                    it[Availabilities.updatedAt] = Clock.System.now()
                }
            } else {
                Availabilities.insert {
                    it[Availabilities.serviceId] = sid
                    it[Availabilities.date] = date
                    it[Availabilities.status] = status.name
                }
            }
        }
    }

    suspend fun isDateBookable(serviceId: String, date: LocalDate): Boolean = DatabaseFactory.dbQuery {
        val sid = UUID.fromString(serviceId)

        val explicit = Availabilities.select {
            (Availabilities.serviceId eq sid) and (Availabilities.date eq date)
        }.singleOrNull()?.get(Availabilities.status)

        if (explicit == AvailabilityStatus.OFF.name) return@dbQuery false

        val conflicting = Bookings.select {
            (Bookings.serviceId eq sid) and
                (Bookings.eventDate eq date) and
                (Bookings.status.inList(listOf(BookingStatus.PENDING.name, BookingStatus.CONFIRMED.name)))
        }.count()

        conflicting == 0L
    }
}
