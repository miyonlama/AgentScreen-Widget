package dev.miyonlama.agentwidget

import android.app.Activity
import android.os.Bundle

/** Empty host so ADB can bring the app out of the stopped state before widget setup. */
class AgentHostActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
