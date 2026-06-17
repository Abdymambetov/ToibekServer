package com.toibek.scheduling

import com.toibek.database.DatabaseFactory
import com.toibek.models.*
import com.toibek.services.BookingService
import com.toibek.services.NotificationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.sql.*
import kotlin.time.Duration.Companion.hours

class BookingScheduler(
    private val bookingService: BookingService,
    private val notificationService: NotificationService
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            while (isActive) {
                runCatching { autoCompleteBookings() }
                    .onFailure { println("[BookingScheduler] autoComplete error: ${it.message}") }
                runCatching { sendEventReminders() }
                    .onFailure { println("[BookingScheduler] eventReminders error: ${it.message}") }
                delay(1.hours)
            }
        }
    }

    private suspend fun autoCompleteBookings() {
        val today = Clock.System.now().toLocalDateTime(TimeZone.UTC).date
        val ids = DatabaseFactory.dbQuery {
            Bookings.select {
                (Bookings.status eq BookingStatus.CONFIRMED.name) and
                    (Bookings.eventDate less today)
            }.map { it[Bookings.id].value.toString() }
        }

        for (id in ids) {
            val updated = bookingService.updateBookingStatus(id, BookingStatus.COMPLETED.name)
            if (updated != null) {
                notificationService.sendRatingPrompt(updated)
                println("[BookingScheduler] Auto-completed booking $id")
            }
        }
    }

    private suspend fun sendEventReminders() {
        val today = Clock.System.now().toLocalDateTime(TimeZone.UTC).date
        val tomorrow = today.plus(1, DateTimeUnit.DAY)

        val upcoming = DatabaseFactory.dbQuery {
            Bookings.select {
                (Bookings.status eq BookingStatus.CONFIRMED.name) and
                    (Bookings.eventDate eq tomorrow)
            }.map { it[Bookings.id].value.toString() }
        }

        for (bookingId in upcoming) {
            val alreadySent = DatabaseFactory.dbQuery {
                Notifications.select {
                    (Notifications.referenceId eq java.util.UUID.fromString(bookingId)) and
                        (Notifications.type eq NotificationType.TRIP_REMINDER.name)
                }.count() > 0
            }
            if (alreadySent) continue

            val booking = bookingService.getBookingById(bookingId) ?: continue
            notificationService.sendTripReminder(booking)
            println("[BookingScheduler] Sent event reminder for booking $bookingId")
        }
    }
}
