package app.aaps.plugins.sync.external

import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.skyscreamer.jsonassert.JSONAssert

class ExternalBroadcastGlucoseCompatibilityTest {

    @Test
    fun glucoseKeepsTheLegacyXdripFieldsAndInvalidationFlag() {
        val serializer = AndroidExternalBroadcastSerializer(mock(), mock(), mock(), mock())
        val glucose = GV(
            timestamp = 1000L,
            utcOffset = 0,
            raw = null,
            value = 123.0,
            trendArrow = TrendArrow.FORTY_FIVE_UP,
            noise = null,
            sourceSensor = SourceSensor.DEXCOM_G6,
            isValid = false
        )

        JSONAssert.assertEquals(
            """{"device":"Dexcom G6","mills":1000,"isValid":false,"mgdl":123.0,"direction":"FortyFiveUp"}""",
            serializer.serialize(glucose),
            true
        )
    }
}
