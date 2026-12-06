package com.tarlahesap.app

import android.app.Application
import com.tarlahesap.app.data.AppDatabase
import com.tarlahesap.app.data.RoomTarimRepository
import com.tarlahesap.app.data.TarimRepository

class TarlaHesapApp : Application() {
    /** Basit elle bağımlılık yönetimi; uygulama büyürse Hilt'e geçilebilir. */
    val repository: TarimRepository by lazy { RoomTarimRepository(AppDatabase.build(this)) }
}
