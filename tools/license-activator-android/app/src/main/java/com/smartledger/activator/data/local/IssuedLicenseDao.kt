package com.smartledger.activator.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface IssuedLicenseDao {
    @Query("SELECT * FROM issued_licenses ORDER BY issuedAt DESC")
    fun observeAll(): Flow<List<IssuedLicenseEntity>>

    @Query(
        """
        SELECT * FROM issued_licenses
        WHERE licenseId LIKE '%' || :query || '%'
           OR deviceCode LIKE '%' || :query || '%'
           OR customerName LIKE '%' || :query || '%'
           OR phone LIKE '%' || :query || '%'
           OR receiptRef LIKE '%' || :query || '%'
        ORDER BY issuedAt DESC
        """
    )
    fun search(query: String): Flow<List<IssuedLicenseEntity>>

    @Query("SELECT * FROM issued_licenses ORDER BY issuedAt DESC")
    suspend fun getAllDirect(): List<IssuedLicenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: IssuedLicenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<IssuedLicenseEntity>)

    @Query("DELETE FROM issued_licenses WHERE licenseId = :licenseId")
    suspend fun deleteById(licenseId: String)
}
