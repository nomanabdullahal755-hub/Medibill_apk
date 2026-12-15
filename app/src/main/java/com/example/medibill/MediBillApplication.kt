package com.example.medibill

import android.app.Application
import com.example.medibill.data.local.MediBillDatabase
import com.example.medibill.data.repository.MediBillRepository

class MediBillApplication : Application() {
    val database: MediBillDatabase by lazy { MediBillDatabase.getInstance(this) }
    val repository: MediBillRepository by lazy { MediBillRepository(database) }
}
