package com.almostblue.data.remote

import com.almostblue.domain.RockType

/** Du meilleur au pire séchage : avec plusieurs roches, la moins bonne l'emporte. */
private val RANKING = listOf(RockType.FAST, RockType.FAST_RESERVED, RockType.SLOW)

/** Pire classe parmi [types] ; null si aucune (à l'appelant de choisir son repli). */
fun worstRockType(types: Iterable<RockType>): RockType? = types.maxByOrNull { RANKING.indexOf(it) }
