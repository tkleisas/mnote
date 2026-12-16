package dev.mnote.app.settings

data class KernelSettings(val enabled: Boolean = false, val consentGranted: Boolean = false) {
    val active: Boolean
        get() = enabled && consentGranted
}
