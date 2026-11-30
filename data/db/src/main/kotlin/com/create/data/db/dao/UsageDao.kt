package com.create.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.create.data.db.entity.UsageLedgerEntity

data class UsageTotalsRow(
    val inputTokens: Long,
    val outputTokens: Long,
    val costUsd: Double,
)

@Dao
interface UsageDao {

    @Insert
    suspend fun insert(entry: UsageLedgerEntity)

    @Query("SELECT * FROM usage_ledger WHERE ts BETWEEN :from AND :to ORDER BY ts ASC")
    suspend fun between(from: Long, to: Long): List<UsageLedgerEntity>

    @Query(
        "SELECT COALESCE(SUM(inputTokens), 0) AS inputTokens, " +
            "COALESCE(SUM(outputTokens), 0) AS outputTokens, " +
            "COALESCE(SUM(costUsd), 0.0) AS costUsd " +
            "FROM usage_ledger WHERE ts BETWEEN :from AND :to",
    )
    suspend fun totalsBetween(from: Long, to: Long): UsageTotalsRow

    @Query("DELETE FROM usage_ledger WHERE ts < :before")
    suspend fun purge(before: Long)
}
