package app.assistant.domain.engine.upkeep

import app.assistant.domain.model.Paise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UpkeepRulesTest {
    private val today = LocalDate.of(2026, 12, 3)

    private fun renewal(due: LocalDate, repeat: Int? = 28, lead: Int = 2) = Renewal(1, RenewalKind.MOBILE, "Jio", due, Paise(29_900), repeat, lead, "")

    @Test
    fun renewedMovesWholeCyclesIntoTheFuture() {
        assertEquals(LocalDate.of(2026, 12, 31), RenewalRules.renewed(renewal(today), today)!!.dueOn)
        assertEquals(today.plusDays(1), RenewalRules.renewed(renewal(today.minusDays(55)), today)!!.dueOn)
        assertNull(RenewalRules.renewed(renewal(today, repeat = null), today))
    }

    @Test
    fun alertsBeforeAndOnTheDay() {
        val a = RenewalRules.alerts(listOf(renewal(today.plusDays(2))), today, today.plusDays(2))
        assertEquals(listOf(today, today.plusDays(2)), a.map { it.on })
        assertEquals(Triple(1L, today.plusDays(2), 2), RenewalRules.parseRef(a.first().refKey))
    }

    private val car =
        Vehicle(
            7,
            "Swift",
            bike = false,
            regNo = "",
            serviceEveryKm = 10_000,
            serviceEveryMonths = 12,
            lastServiceOn = LocalDate.of(2026, 6, 1),
            lastServiceKm = 20_000,
        )

    @Test
    fun serviceByDistanceComesFirstWhenDrivingALot() {
        val logs = listOf(VehicleLog(1, 7, LocalDate.of(2026, 11, 3), VehicleLogKind.FUEL, 27_000, Paise(300_000), ""))
        val due = VehicleRules.nextService(car, logs, today)
        assertEquals(LocalDate.of(2027, 6, 1), due.byDate)
        assertEquals(30_000, due.dueKm)
        assertEquals(27_000, due.currentKm)
        // 7,000 km in 155 days ≈ 45 km a day; 3,000 km left ≈ 66 days.
        assertTrue(due.due.toString(), due.due!!.isBefore(LocalDate.of(2027, 2, 15)) && due.due!!.isAfter(LocalDate.of(2027, 1, 31)))
    }

    @Test
    fun aLoggedServiceResetsTheCount() {
        val logs = listOf(VehicleLog(1, 7, LocalDate.of(2026, 11, 20), VehicleLogKind.SERVICE, 28_000, null, ""))
        val due = VehicleRules.nextService(car, logs, today)
        assertEquals(38_000, due.dueKm)
        assertEquals(LocalDate.of(2027, 11, 20), due.byDate)
    }

    @Test
    fun fuelSpendForTheMonth() {
        val logs = listOf(
            VehicleLog(1, 7, LocalDate.of(2026, 12, 1), VehicleLogKind.FUEL, null, Paise(200_000), ""),
            VehicleLog(2, 7, LocalDate.of(2026, 11, 28), VehicleLogKind.FUEL, null, Paise(150_000), ""),
            VehicleLog(3, 7, LocalDate.of(2026, 12, 2), VehicleLogKind.REPAIR, null, Paise(90_000), ""),
        )
        assertEquals(200_000, VehicleRules.spent(logs, 7, today.withDayOfMonth(1), today, VehicleLogKind.FUEL))
        assertEquals(440_000, VehicleRules.spent(logs, 7, today.minusYears(1), today))
    }

    @Test
    fun readsRechargeMessages() {
        val a = RechargeText.find("Dear customer, your Jio plan of Rs.299 expires on 12-Dec-2026. Recharge now to continue.", today)!!
        assertEquals(RenewalKind.MOBILE, a.kind)
        assertEquals(LocalDate.of(2026, 12, 12), a.expiresOn)
        assertEquals("Jio", a.provider)

        val b = RechargeText.find("Your Tata Play account validity till 05/01/2027. Please recharge.", today)!!
        assertEquals(RenewalKind.DTH, b.kind)
        assertEquals(LocalDate.of(2027, 1, 5), b.expiresOn)

        val c = RechargeText.find("Your pack will expire in 3 days. Recharge with Rs 349.", today)!!
        assertEquals(today.plusDays(3), c.expiresOn)

        val d = RechargeText.find("Policy 1234 premium due on 15 January 2027", today)!!
        assertEquals(RenewalKind.INSURANCE, d.kind)
        assertEquals(LocalDate.of(2027, 1, 15), d.expiresOn)
    }

    @Test
    fun ignoresMessagesWithoutAnExpiry() {
        assertNull(RechargeText.find("Recharge of Rs.299 successful. Enjoy unlimited calls.", today))
        assertNull(RechargeText.find("Your OTP is 123456", today))
    }
}
