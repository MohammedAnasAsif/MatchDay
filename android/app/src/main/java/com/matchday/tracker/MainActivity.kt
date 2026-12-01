package com.matchday.tracker

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.compose.rememberNavController
import com.matchday.tracker.ui.AppNav
import com.matchday.tracker.ui.openTactics
import com.matchday.tracker.ui.theme.MatchdayTheme

class MainActivity : ComponentActivity() {
    // Bumped whenever a share link arrives, so the UI switches to the tactics tab.
    private var linkOpened by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleLink(intent)
        setContent {
            MatchdayTheme {
                val nav = rememberNavController()
                LaunchedEffect(linkOpened) { if (linkOpened > 0) nav.openTactics() }
                AppNav(nav)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    /** Opens tactics share links: https://<site>/tactics/#l=... */
    private fun handleLink(intent: Intent?) {
        val url = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        val lineup = app.codec.decodeFromUrl(url)
        if (lineup == null) {
            Toast.makeText(this, "That lineup link looks broken", Toast.LENGTH_SHORT).show()
            return
        }
        app.pendingLineup.value = lineup
        linkOpened++
    }
}
