package app.aaps.plugins.sync.external

import app.aaps.shared.tests.TestBase
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ExternalBroadcastTargetTest : TestBase() {

    @Test
    fun parsePackagesAndComponents() {
        val targets = ExternalBroadcastTarget.parse("com.example.one, com.example.two/.Receiver\ncom.example.three")

        assertThat(targets.map { it.packageName }).containsExactly(
            "com.example.one",
            "com.example.two",
            "com.example.three"
        ).inOrder()
        assertThat(targets[0].componentClassName).isNull()
        assertThat(targets[1].componentClassName).isEqualTo("com.example.two.Receiver")
        assertThat(targets[2].componentClassName).isNull()
    }

    @Test
    fun parseSkipsDuplicatesAndInvalidComponents() {
        val targets = ExternalBroadcastTarget.parse(" com.example.one com.example.one invalid invalid/component ")

        assertThat(targets.map { it.packageName }).containsExactly("com.example.one")
    }
}
