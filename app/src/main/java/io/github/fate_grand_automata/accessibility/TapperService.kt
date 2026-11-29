package io.github.fate_grand_automata.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.enums.GameServers
import timber.log.Timber

class TapperService : AccessibilityService() {
    companion object {
        private val mServiceStarted = mutableStateOf(false)
        val serviceStarted: State<Boolean> = mServiceStarted

        var instance: TapperService? = null
            private set(value) {
                field = value
                mServiceStarted.value = value != null
            }
    }

    override fun onServiceConnected() {
        Timber.i("Accessibility Service bound to system")

        // Observe only window-state events to stop gestures after a window switch.
        // Do not retain or log non-FGO package names or inspect window contents.
        foregroundFgo = false
        serviceInfo = serviceInfo.apply { packageNames = null }

        instance = this

        super.onServiceConnected()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Timber.i("Accessibility Service unbind")
        Toast.makeText(this, "FGA Accessibility stopped", Toast.LENGTH_SHORT).show()
        foregroundFgo = false
        instance = null

        return super.onUnbind(intent)
    }

    /**
     * The server of the last FGO app seen in the foreground, or null if none has been seen yet.
     * Only packages in [GameServers.packageNames] are detected, so unlisted FGO versions and FGO
     * running inside an app cloner leave this null.
     */
    @Volatile var foregroundFgo: Boolean = false
        private set

    var detectedFgoServer: GameServer? = null
        private set

    /**
     * This method is called on any subscribed [AccessibilityEvent] in tapper_service.xml.
     *
     * When the app in the foreground changes, this method will check if the foreground app is one
     * of the FGO APKs.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val foregroundAppName = event.packageName?.toString()
                val server = foregroundAppName?.let { GameServers.fromPackageName(it) }
                foregroundFgo = server != null
                server?.let { server ->
                    Timber.d("Detected FGO: $server")

                    detectedFgoServer = server
                }
            }

            else -> {}
        }
    }

    /** Disable only this app's accessibility service through the Android API. */
    fun stopForUser() {
        foregroundFgo = false
        disableSelf()
    }

    override fun onInterrupt() { foregroundFgo = false }
}