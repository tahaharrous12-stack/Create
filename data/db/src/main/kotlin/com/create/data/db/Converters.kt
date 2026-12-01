package com.create.data.db

import androidx.room.TypeConverter
import com.create.core.model.Capability

class Converters {

    @TypeConverter
    fun capabilitiesToString(value: Set<Capability>?): String =
        value?.joinToString(",") { it.name } ?: ""

    @TypeConverter
    fun stringToCapabilities(value: String): Set<Capability> =
        value.split(',').filter { it.isNotBlank() }.map { Capability.valueOf(it) }.toSet()
}
