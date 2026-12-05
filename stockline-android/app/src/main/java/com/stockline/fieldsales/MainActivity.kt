package com.stockline.fieldsales

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.stockline.fieldsales.ui.StocklineApp
import com.stockline.fieldsales.ui.StocklineTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StocklineTheme {
                StocklineApp()
            }
        }
    }
}
