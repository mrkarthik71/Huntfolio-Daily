package app.assistant.domain.engine.upkeep

import app.assistant.domain.model.Paise
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What is being renewed. [repeatDays] is the usual cycle, used as the default when adding one. */
enum class RenewalKind(val repeatDays: Int?, val leadDays: Int) {
    MOBILE(28, 2),
    DTH(30, 2),
    FASTAG(null, 0),
    BROADBAND(30, 3),
    INSURANCE(365, 15),
    PUC(180, 7),
    LICENCE(null, 30),
    PASSPORT(null, 90),
    OTHER(null, 7),
}

data class Renewal(
    val id: Long,
    val kind: RenewalKind,
    val title: String,
    val dueOn: LocalDate,
    val amount: Paise?,
    /** Days between renewals (28 for a mobile pack); null when it does not repeat. */
    val repeatDays: Int?,
    val leadDays: Int,
    val note: String,
    val vehicleId: Long? = null,
)

data class Vehicle(
    val id: Long,
    val name: String,
    val bike: Boolean,
    val regNo: String,
    val serviceEveryKm: Int,
    val serviceEveryMonths: Int,
    val lastServiceOn: LocalDate?,
    val lastServiceKm: Int?,
)

enum class VehicleLogKind { SERVICE, FUEL, REPAIR, OTHER }

data class VehicleLog(
    val id: Long,
    val vehicleId: Long,
    val on: LocalDate,
    val kind: VehicleLogKind,
    val odometerKm: Int?,
    val amount: Paise?,
    val note: String,
)

/** When the next service falls due: by date, by distance (estimated from recent odometer readings), and the earlier one. */
data class ServiceDue(val byDate: LocalDate?, val dueKm: Int?, val currentKm: Int?, val kmPerDay: Double?, val byKmDate: LocalDate?) {
    val due: LocalDate? get() = listOfNotNull(byDate, byKmDate).minOrNull()
}

/** One reminder to queue: a reference key (ids and dates only) and the day it fires. */
data class UpkeepAlert(val refKey: String, val on: LocalDate)

object RenewalRules {
    fun daysLeft(r: Renewal, today: LocalDate): Int = ChronoUnit.DAYS.between(today, r.dueOn).toInt()

    /** Marking it renewed moves a repeating item on by whole cycles until it is in the future. */
    fun renewed(r: Renewal, today: LocalDate): Renewal? {
        val every = r.repeatDays?.takeIf { it > 0 } ?: return null
        var next = r.dueOn.plusDays(every.toLong())
        while (!next.isAfter(today)) next = next.plusDays(every.toLong())
        return r.copy(dueOn = next)
    }

    /** A reminder [Renewal.leadDays] before (when set) and one on the day, between [from] and [to]. */
    fun alerts(list: List<Renewal>, from: LocalDate, to: LocalDate): List<UpkeepAlert> = list.flatMap { r ->
        listOf(r.leadDays, 0).distinct().map { lead -> UpkeepAlert("renew:${r.id}:${r.dueOn}:$lead", r.dueOn.minusDays(lead.toLong())) }
    }.filter { !it.on.isBefore(from) && !it.on.isAfter(to) }

    fun parseRef(ref: String): Triple<Long, LocalDate, Int>? = runCatching {
        val p = ref.split(':')
        if (p.size != REF_PARTS || p[0] != "renew") return null
        Triple(p[1].toLong(), LocalDate.parse(p[2]), p[3].toInt())
    }.getOrNull()

    private const val REF_PARTS = 4
}

object VehicleRules {
    fun currentKm(v: Vehicle, logs: List<VehicleLog>): Int? =
        (logs.filter { it.vehicleId == v.id }.mapNotNull { it.odometerKm } + listOfNotNull(v.lastServiceKm)).maxOrNull()

    /** Average km a day from the odometer readings of the last [WINDOW_DAYS] days (two readings needed). */
    fun kmPerDay(v: Vehicle, logs: List<VehicleLog>, today: LocalDate): Double? {
        val all = logs.filter { it.vehicleId == v.id && it.odometerKm != null }.map { it.on to it.odometerKm!! } +
            listOfNotNull(v.lastServiceOn?.let { d -> v.lastServiceKm?.let { d to it } })
        val start = today.minusDays(WINDOW_DAYS)
        // Recent readings, anchored on the newest one before the window so a long gap still gives a rate.
        val readings = all.filter { !it.first.isBefore(start) } + listOfNotNull(all.filter { it.first.isBefore(start) }.maxByOrNull { it.first })
        if (readings.size < 2) return null
        val first = readings.minBy { it.first }
        val last = readings.maxBy { it.first }
        val days = ChronoUnit.DAYS.between(first.first, last.first)
        if (days <= 0 || last.second <= first.second) return null
        return (last.second - first.second).toDouble() / days
    }

    fun nextService(v: Vehicle, logs: List<VehicleLog>, today: LocalDate): ServiceDue {
        val lastService = logs.filter { it.vehicleId == v.id && it.kind == VehicleLogKind.SERVICE }.maxByOrNull { it.on }
        val lastOn = listOfNotNull(lastService?.on, v.lastServiceOn).maxOrNull()
        val lastKm = listOfNotNull(lastService?.odometerKm, v.lastServiceKm).maxOrNull()
        val byDate = lastOn?.takeIf { v.serviceEveryMonths > 0 }?.plusMonths(v.serviceEveryMonths.toLong())
        val dueKm = lastKm?.takeIf { v.serviceEveryKm > 0 }?.plus(v.serviceEveryKm)
        val now = currentKm(v, logs)
        val perDay = kmPerDay(v, logs, today)
        val rate = perDay?.takeIf { it > 0 }
        val byKmDate = if (dueKm != null && now != null && rate != null) today.plusDays(((dueKm - now).coerceAtLeast(0) / rate).toLong()) else null
        return ServiceDue(byDate, dueKm, now, perDay, byKmDate)
    }

    /** A service reminder a week before the due day and on it. */
    fun alerts(vehicles: List<Vehicle>, logs: List<VehicleLog>, from: LocalDate, to: LocalDate): List<UpkeepAlert> = vehicles.flatMap { v ->
        val due = nextService(v, logs, from).due ?: return@flatMap emptyList()
        listOf(SERVICE_LEAD, 0).map { lead -> UpkeepAlert("service:${v.id}:$due:$lead", maxOf(due.minusDays(lead), from)) }
    }.filter { !it.on.isAfter(to) }.distinctBy { it.on to it.refKey.substringBeforeLast(':') }

    fun spent(logs: List<VehicleLog>, vehicleId: Long, from: LocalDate, to: LocalDate, kind: VehicleLogKind? = null): Long =
        logs.filter { it.vehicleId == vehicleId && !it.on.isBefore(from) && !it.on.isAfter(to) && (kind == null || it.kind == kind) }
            .sumOf { it.amount?.value ?: 0 }

    private const val WINDOW_DAYS = 120L
    private const val SERVICE_LEAD = 7L
}
