package com.create.core.common.time

/** Reloj inyectable para timestamps (ledger de uso, cooldowns, jobs). */
fun interface CreateClock {

    fun nowMillis(): Long
}

class SystemCreateClock : CreateClock {

    override fun nowMillis(): Long = System.currentTimeMillis()
}
