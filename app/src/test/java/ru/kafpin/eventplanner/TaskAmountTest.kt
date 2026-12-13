package ru.kafpin.eventplanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.kafpin.eventplanner.data.remote.dto.TaskAssignmentDto
import ru.kafpin.eventplanner.data.remote.dto.TaskResponseDto
import ru.kafpin.eventplanner.ui.events.detail.TaskProgress
import ru.kafpin.eventplanner.ui.events.detail.progress
import ru.kafpin.eventplanner.ui.events.detail.taskDecimal
import java.math.BigDecimal

class TaskAmountTest {
    @Test
    fun supportsRussianAndDotDecimalSeparatorsWithoutRounding() {
        assertEquals(BigDecimal("4.25"), taskDecimal("4,25"))
        assertEquals(BigDecimal("4.25"), taskDecimal("4.25"))
        assertEquals(BigDecimal.ZERO, taskDecimal("0"))
    }

    @Test
    fun rejectsValuesOutsideTheDatabasePrecision() {
        assertNull(taskDecimal("0,001"))
        assertNull(taskDecimal("100000000"))
        assertNull(taskDecimal("-2"))
        assertNull(taskDecimal("1e2"))
    }

    @Test
    fun taskProgressRequiresTheFullQuantityAtEachStage() {
        fun task(remaining: String, vararg statuses: String) = TaskResponseDto(
            taskId = 1, title = "Фонари", description = null, categoryName = "Инвентарь", unitShortName = "шт.",
            requiredQuantity = BigDecimal("2"), bookedQuantity = BigDecimal("2") - BigDecimal(remaining),
            remainingQuantity = BigDecimal(remaining), estimatedCost = null, deadline = null,
            status = "APPROVED", authorName = "Анна",
            assignments = statuses.mapIndexed { index, status ->
                TaskAssignmentDto(index.toLong(), "Участник", BigDecimal.ONE, null, status, false)
            }
        )

        assertEquals(TaskProgress.AVAILABLE, task("1", "COMPLETED", "CANCELLED").progress())
        assertEquals(TaskProgress.BOOKED, task("0", "CONFIRMED_ON_SITE", "BOOKED").progress())
        assertEquals(TaskProgress.COMPLETED, task("0", "CONFIRMED_ON_SITE", "COMPLETED").progress())
        assertEquals(TaskProgress.VERIFIED, task("0", "CONFIRMED_ON_SITE", "CONFIRMED_ON_SITE").progress())
    }
}
