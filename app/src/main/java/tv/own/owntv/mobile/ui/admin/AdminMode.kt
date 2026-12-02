package tv.own.owntv.mobile.ui.admin

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether this install has the support/admin tools switched on, and the gate that switches them on.
 *
 * Nothing here is a security boundary. The admin panel is a technician's toolbox on the technician's
 * own phone; the guard against misuse is the customer's own consent dialog on every action, not this
 * flag. So the gate is deliberately the familiar, offline one — the seven taps on the version number
 * that Android itself uses — rather than a server round-trip that this app cannot enforce anyway.
 *
 * [unlocked] is persisted so the tools survive a restart; [revealed] is not, so a fresh launch always
 * starts with the panel hidden and the technician re-enters the code once per session. That is the
 * point: a phone handed around in a support call must not still be in admin mode.
 */
object AdminMode {

    private const val PREFS = "owntv_admin"
    private const val KEY_UNLOCKED = "unlocked"

    /**
     * The safety code. A constant in the APK is readable by anyone who cares; it exists to stop a
     * customer from stumbling into the panel by tapping, not to stop a determined attacker. Anything
     * that has to withstand that belongs on the relay, and does not exist there yet.
     */
    private const val SAFETY_CODE = "4839201"

    /** The technician has entered the code. Session-only. */
    var revealed by mutableStateOf(false)
        private set

    /**
     * Bumped on every unlock/hide/forget. Settings reads this instead of [isActive] so the row
     * appears the moment the code is accepted — a plain function call is invisible to Compose and
     * the list would only pick the change up on the next recomposition for some other reason.
     */
    var revision by mutableStateOf(0)
        private set

    /** The code has been entered on this install at least once, so the "admin" row shows. */
    fun isUnlocked(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_UNLOCKED, false)

    /** True when the panel should be reachable right now. */
    fun isActive(context: Context): Boolean = revealed && isUnlocked(context)

    /** Checks [code] and reveals the panel. False on a wrong code; nothing is revealed. */
    fun unlock(context: Context, code: String): Boolean {
        if (code.trim() != SAFETY_CODE) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_UNLOCKED, true).apply()
        revealed = true
        revision++
        return true
    }

    /** Back to hidden for the rest of this session. The code stays remembered for next time. */
    fun hide() {
        revealed = false
        revision++
    }

    /** Forget the install entirely — the panel disappears until the code is used again. */
    fun forget(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_UNLOCKED).apply()
        revealed = false
        revision++
    }
}

/**
 * The seven taps. Counts consecutive taps and returns true on the seventh; the counter resets on a
 * gap longer than [RESET_MS], so "tap, wait a minute, tap six times" does not trip it either.
 *
 * Deliberately not a StateFlow: it is used inside a click handler and nothing else reads it.
 */
class TapCounter(private val taps: Int = 7, private val resetMs: Long = 3_000L) {
    private var count = 0
    private var lastAt = 0L

    fun tap(): Boolean {
        val now = System.currentTimeMillis()
        count = if (now - lastAt > resetMs) 1 else count + 1
        lastAt = now
        if (count >= taps) {
            count = 0
            return true
        }
        return false
    }
}
