package ru.kafpin.eventplanner

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import ru.kafpin.eventplanner.data.remote.dto.RescheduleEventRequestDto

class RescheduleRequestTest {
    @Test
    fun locationOnlyRequestKeepsExistingDate() {
        val json = Gson().toJson(RescheduleEventRequestDto(null, "Парк у озера"))
        val body = JsonParser.parseString(json).asJsonObject

        assertEquals("Парк у озера", body.get("newLocation").asString)
        assertFalse(body.has("newDate"))
    }

    @Test
    fun requestCanChangeBothFields() {
        val date = "2030-07-14T16:30"
        val json = Gson().toJson(RescheduleEventRequestDto(date, "Летняя веранда"))
        val body = JsonParser.parseString(json).asJsonObject

        assertEquals(date, body.get("newDate").asString)
        assertEquals("Летняя веранда", body.get("newLocation").asString)
    }
}
