package app.aaps.plugins.sync.external

import android.content.Intent

data class ExternalBroadcastTarget(
    val packageName: String,
    val componentClassName: String? = null
) {

    fun applyTo(intent: Intent): Intent =
        Intent(intent).also { copy ->
            componentClassName?.let { copy.setClassName(packageName, it) } ?: copy.setPackage(packageName)
        }

    companion object {

        fun parse(receivers: String): List<ExternalBroadcastTarget> =
            receivers
                .split(',', ';', '\n', '\r', '\t', ' ')
                .map(String::trim)
                .filter(String::isNotEmpty)
                .distinct()
                .mapNotNull(::parseTarget)

        private fun parseTarget(value: String): ExternalBroadcastTarget? {
            if ("/" !in value) return value.takeIf { it.contains('.') }?.let(::ExternalBroadcastTarget)
            val parts = value.split('/', limit = 2)
            val packageName = parts.getOrNull(0)?.takeIf { it.contains('.') } ?: return null
            val className = parts.getOrNull(1)?.takeIf(String::isNotBlank) ?: return null
            val expandedClassName = if (className.startsWith(".")) packageName + className else className
            if (!expandedClassName.contains('.')) return null
            return ExternalBroadcastTarget(packageName, expandedClassName)
        }
    }
}
