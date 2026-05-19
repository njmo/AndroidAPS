package app.aaps.plugins.sync.external

import app.aaps.shared.tests.TestBase
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ExternalBroadcastRequestTest : TestBase() {

    @Test
    fun mergeKeepsAllRequestedCollections() {
        val request = ExternalBroadcastRequest(glucose = true)
            .merge(ExternalBroadcastRequest(treatments = true))
            .merge(ExternalBroadcastRequest(deviceStatus = true))

        assertThat(request.glucose).isTrue()
        assertThat(request.treatments).isTrue()
        assertThat(request.deviceStatus).isTrue()
        assertThat(request.isEmpty).isFalse()
    }

    @Test
    fun emptyRequestHasNoCollections() {
        assertThat(ExternalBroadcastRequest.Empty.isEmpty).isTrue()
    }
}
