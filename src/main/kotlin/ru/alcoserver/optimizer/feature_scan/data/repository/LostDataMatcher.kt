package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.models.DataDayData
import ru.alcoserver.optimizer.feature_scan.domain.models.ExpectedDrinkType
import ru.alcoserver.optimizer.feature_scan.domain.models.FoundCollection
import ru.alcoserver.optimizer.feature_scan.domain.models.LowActivityPeriod
import ru.alcoserver.optimizer.feature_scan.domain.models.LostDataSearchCriteria
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/**
 * Чистый матчер критериев потерянных данных. Не знает ни о Firestore, ни о кэше:
 * получает дни одного календаря и решает, подходит ли он.
 */
internal class LostDataMatcher {
    fun match(
        collectionId: String,
        dates: Map<String, DataDayData>,
        criteria: LostDataSearchCriteria,
    ): FoundCollection? {
        val markedDays = dates.mapNotNull { (key, value) ->
            val drinkType = value.drinkType
                ?.takeIf { it.equals("Full", ignoreCase = true) || it.equals("Half", ignoreCase = true) }
                ?: return@mapNotNull null
            val date = epochDayToDate(value.date)
                ?: runCatching { LocalDate.parse(key) }.getOrNull()
                ?: return@mapNotNull null
            date to drinkType
        }
        if (markedDays.isEmpty()) return null

        val sortedDays = markedDays.distinctBy { it.first }.sortedBy { it.first }
        val firstDate = sortedDays.first().first
        val lastDate = sortedDays.last().first

        if (!matchesBoundary(firstDate, criteria.startDate, criteria.startExact, criteria.startMonthTolerance)) {
            return null
        }
        if (!matchesBoundary(lastDate, criteria.endDate, criteria.endExact, criteria.endMonthTolerance)) {
            return null
        }

        for (expected in criteria.expectedDays) {
            val matched = sortedDays.any { (date, drinkType) ->
                matchesDrinkType(drinkType, expected.drinkType) &&
                    matchesDay(date, expected.date, expected.exact, expected.dayTolerance)
            }
            if (!matched) return null
        }

        var peakStreak = 0
        val peakDays = criteria.peakMonth?.let { peak ->
            val peakKey = monthIndex(peak.month)
            val monthDays = sortedDays.filter { monthIndex(it.first) == peakKey }
            if (monthDays.size < peak.minDrinkDays) return null
            if (peak.maxDrinkDays > 0 && monthDays.size > peak.maxDrinkDays) return null
            peakStreak = longestStreak(monthDays.map { it.first })
            if (peakStreak < peak.minConsecutiveDays) return null
            monthDays.size
        } ?: 0

        val lowActivity = criteria.lowActivityPeriod
        if (lowActivity != null && !matchesLowActivity(sortedDays, lowActivity)) return null

        return FoundCollection(
            id = collectionId,
            totalDays = dates.size,
            drinkDays = sortedDays.size,
            firstDate = firstDate,
            lastDate = lastDate,
            matchedExpectedDays = criteria.expectedDays.size,
            peakDrinkDays = peakDays,
            maxConsecutiveDays = peakStreak,
        )
    }

    private fun matchesDrinkType(actual: String, expected: ExpectedDrinkType): Boolean =
        expected == ExpectedDrinkType.Any || actual.equals(expected.name, ignoreCase = true)

    private fun matchesLowActivity(
        markedDays: List<Pair<LocalDate, String>>,
        period: LowActivityPeriod,
    ): Boolean {
        val from = monthIndex(period.fromMonth)
        val to = monthIndex(period.toMonth)
        if (from > to) return false
        val perMonth = markedDays.groupingBy { monthIndex(it.first) }.eachCount()
        return (from..to).all { (perMonth[it] ?: 0) <= period.maxDrinkDaysPerMonth }
    }

    private fun monthIndex(date: LocalDate): Int = date.year * 12 + date.month.ordinal

    private fun longestStreak(dates: List<LocalDate>): Int {
        if (dates.isEmpty()) return 0
        val sorted = dates.map { it.toEpochDays() }.distinct().sorted()
        var best = 1
        var current = 1
        for (index in 1 until sorted.size) {
            if (sorted[index] - sorted[index - 1] == 1L) {
                current++
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }

    private fun matchesBoundary(
        actual: LocalDate,
        expected: LocalDate?,
        exact: Boolean,
        monthTolerance: Int,
    ): Boolean {
        if (expected == null) return true
        if (exact || monthTolerance <= 0) return actual == expected
        val actualIndex = actual.year * 12 + actual.month.ordinal
        val expectedIndex = expected.year * 12 + expected.month.ordinal
        return actualIndex - expectedIndex in -monthTolerance..monthTolerance
    }

    private fun matchesDay(
        actual: LocalDate,
        expected: LocalDate,
        exact: Boolean,
        dayTolerance: Int,
    ): Boolean {
        if (exact || dayTolerance <= 0) return actual == expected
        return abs(actual.toEpochDays() - expected.toEpochDays()) <= dayTolerance
    }

    private fun epochDayToDate(epochDays: Long): LocalDate? = try {
        if (epochDays <= 0L || epochDays > Int.MAX_VALUE) return null
        LocalDate.fromEpochDays(epochDays.toInt())
    } catch (_: Exception) {
        null
    }
}
