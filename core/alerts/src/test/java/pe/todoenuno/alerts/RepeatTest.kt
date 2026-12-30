package pe.todoenuno.alerts

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatTest {
    private val lima = ZoneId.of("America/Lima")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(lima).toInstant().toEpochMilli()

    @Test fun futureAlertKeepsItsDate() {
        Repeat.entries.forEach {
            assertEquals(at("2027-01-05T08:00"), it.next(at("2027-01-05T08:00"), at("2027-01-01T00:00"), lima))
        }
    }
    @Test fun singleAlertDoesNotRepeat() =
        assertNull(Repeat.NONE.next(at("2027-01-05T08:00"), at("2027-01-05T08:00"), lima))

    @Test fun repeatsAtTheSameLocalTime() {
        val first = at("2027-01-05T08:00")
        assertEquals(at("2027-01-06T08:00"), Repeat.DAILY.next(first, first, lima))
        assertEquals(at("2027-01-12T08:00"), Repeat.WEEKLY.next(first, first, lima))
        assertEquals(at("2028-01-05T08:00"), Repeat.YEARLY.next(first, first, lima))
    }
    @Test fun monthEndReturnsToOriginalDay() {
        val first = at("2027-01-31T08:00")
        assertEquals(at("2027-02-28T08:00"), Repeat.MONTHLY.next(first, first, lima))
        assertEquals(at("2027-03-31T08:00"), Repeat.MONTHLY.next(first, at("2027-02-28T08:00"), lima))
    }
    @Test fun longAbsenceSkipsMissedOccurrences() {
        assertEquals(at("2030-06-15T08:00"), Repeat.DAILY.next(at("2027-01-05T08:00"), at("2030-06-14T09:00"), lima))
        assertEquals(at("2030-07-05T08:00"), Repeat.MONTHLY.next(at("2027-01-05T08:00"), at("2030-06-14T09:00"), lima))
    }
}
