package com.tarlahesap.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.tarlahesap.app.ui.TarlaHesapNav
import com.tarlahesap.app.ui.theme.TarlaHesapTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Tek başına çalışan çiftçi için "Ben" kişisi hazır olsun.
        if (savedInstanceState == null) {
            lifecycleScope.launch { (application as TarlaHesapApp).repository.ensureSelf() }
        }
        setContent {
            TarlaHesapTheme { TarlaHesapNav() }
        }
    }
}
