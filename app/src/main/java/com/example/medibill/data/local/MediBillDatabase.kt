package com.example.medibill.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProductEntity::class,
        BillEntity::class,
        BillItemEntity::class,
        ShopSettingsEntity::class,
        DraftHeaderEntity::class,
        DraftLineEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MediBillDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun billDao(): BillDao
    abstract fun draftDao(): DraftDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        @Volatile
        private var instance: MediBillDatabase? = null

        fun getInstance(context: Context): MediBillDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MediBillDatabase::class.java,
                    "medibill.db"
                ).build().also { instance = it }
            }
        }
    }
}
