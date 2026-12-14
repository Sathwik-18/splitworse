package com.splitworse.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.splitworse.app.data.Notifier
import com.splitworse.app.ui.AppNav
import com.splitworse.app.ui.theme.SplitworseTheme

/** The app's single window. Everything inside is drawn by Compose, starting from AppNav. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent.getBooleanExtra("demo", false)) app.startDemo() // test builds only
        val openGroup = intent.getStringExtra(Notifier.EXTRA_GROUP) // tapped a notification
        setContent {
            SplitworseTheme { AppNav(openGroup, coldStart = savedInstanceState == null) }
        }
    }

    override fun onStart() {
        super.onStart()
        app.inForeground = true
    }

    override fun onStop() {
        super.onStop()
        app.inForeground = false
    }
}
