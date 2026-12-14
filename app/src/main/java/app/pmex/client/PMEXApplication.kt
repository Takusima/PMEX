package app.pmex.client

import android.app.Application
import app.pmex.client.session.MaxSessionManager

class PMEXApplication : Application() {
    val session: MaxSessionManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MaxSessionManager(this)
    }
}
