package com.gifmaker.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gifmaker.app.ui.GifMakerScreen
import com.gifmaker.app.ui.theme.GifMakerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GifMakerTheme {
                GifMakerScreen()
            }
        }
    }
}
