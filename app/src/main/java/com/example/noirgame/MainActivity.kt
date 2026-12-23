package com.example.noirgame

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.noirgame.ui.NoirApp
import com.noirgame.ui.NoirViewModel

class MainActivity : ComponentActivity() {

    private val vm: NoirViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NoirApp(vm)
        }
    }
}