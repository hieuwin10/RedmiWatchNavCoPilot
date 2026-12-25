package com.redmiwatch.navcopilot

import android.app.Application
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBus
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBusImpl

class NavCoPilotApplication : Application() {
    val orchestrationBus: CrossAppOrchestrationBus by lazy {
        CrossAppOrchestrationBusImpl()
    }
}
