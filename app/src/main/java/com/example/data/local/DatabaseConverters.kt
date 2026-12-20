package com.example.data.local

import androidx.room.TypeConverter
import com.example.domain.model.LedgerType
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Room type converters preserving exact decimal representations for exchange rates.
 * Float and Double are strictly prohibited.
 */
class DatabaseConverters {

    @TypeConverter
    fun bigDecimalToString(value: BigDecimal?): String? = value?.toPlainString()

    @TypeConverter
    fun stringToBigDecimal(value: String?): BigDecimal? = value?.takeIf { it.isNotBlank() }?.let {
        try {
            BigDecimal(it)
        } catch (_: NumberFormatException) {
            null
        }
    }

    @TypeConverter
    fun roundingModeToString(mode: RoundingMode?): String? = mode?.name

    @TypeConverter
    fun stringToRoundingMode(raw: String?): RoundingMode? = raw?.let {
        runCatching { RoundingMode.valueOf(it) }.getOrDefault(RoundingMode.HALF_UP)
    }
}

/**
 * Deterministic ID conventions shared between runtime repositories and SQLite MIGRATION_1_2.
 */
object LedgerIds {
    fun defaultLedgerId(userId: String, type: LedgerType): String =
        "ledger_${userId}_${type.name.lowercase()}"

    fun demoLedgerId(userId: String): String =
        "ledger_${userId}_demo"
}
