package com.example.travelupa

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

// Mendefinisikan entity apa saja yang ada di database ini
@Database(entities = [ImageEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    // Menghubungkan database dengan DAO
    abstract fun imageDao(): ImageDao

    // --- Kode Tambahan (Singleton Pattern) ---
    // Kode di bawah ini PENTING agar database bisa dibuat dan diakses
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            // Jika instance sudah ada, langsung kembalikan
            return INSTANCE ?: synchronized(this) {
                // Jika belum ada, buat database baru
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "travel_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}