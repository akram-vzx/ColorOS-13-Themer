package com.akram.coloros13themer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = AppModel(applicationContext)
        setContent { AppRoot(model) }
    }

    override fun onPause() {
        super.onPause()
        model.params.save(model.prefs)
    }
}
