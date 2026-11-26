package mobos.kiosk.core

import android.os.Handler
import android.os.Looper

/** "Something changed, redraw." Screens subscribe in onResume and unsubscribe in onPause. */
object UiBus {
    private val main = Handler(Looper.getMainLooper())
    private val listeners = LinkedHashSet<() -> Unit>()

    @Synchronized fun subscribe(l: () -> Unit) { listeners.add(l) }
    @Synchronized fun unsubscribe(l: () -> Unit) { listeners.remove(l) }

    fun post() {
        val copy = synchronized(this) { listeners.toList() }
        main.post { copy.forEach { try { it() } catch (_: Throwable) { } } }
    }
}
