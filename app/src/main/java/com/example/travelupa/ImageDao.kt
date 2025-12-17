package com.example.travelupa

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ImageDao {
    // Fungsi untuk menyimpan data gambar
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(image: ImageEntity): Long

    // Mengambil gambar berdasarkan ID-nya
    @Query("SELECT * FROM images WHERE id = :imageId")
    suspend fun getImageById(imageId: Long): ImageEntity?

    // Mengambil gambar berdasarkan ID tempat wisata (opsional, sesuai gambar Anda)
    @Query("SELECT * FROM images WHERE tempatWisataId = :firestoreId")
    suspend fun getImageByTempatWisataId(firestoreId: String): ImageEntity?

    // Mengambil SEMUA gambar (menggunakan Flow agar update real-time)
    @Query("SELECT * FROM images")
    fun getAllImages(): Flow<List<ImageEntity>>

    @Query("DELETE FROM images WHERE tempatWisataId = :wisataId")
    suspend fun deleteByTempatId(wisataId: String)

    // Menghapus data gambar
    @Delete
    suspend fun delete(image: ImageEntity)
}

