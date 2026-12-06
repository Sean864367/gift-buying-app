package ca.seansarrasin.giftbuying

/**
 * Local action overlay + effective-state computation (no Android APIs;
 * JVM-unit-tested).
 *
 * The Space's dataset is canonical and refreshes from the `data` branch,
 * but the phone's actions are local (v1 limitation: no sync back). Every
 * action Sean takes on the phone is appended as a [GiftOp] to a persisted
 * op log; the visible state is always `apply(dataset, ops, now)`. A data
 * refresh swaps the dataset and re-applies the same ops, so statuses,
 * removals, snoozes and moves survive refreshes. Ops that reference cards
 * no longer in the dataset are skipped.
 *
 * Promotion matches the Space: when a card leaves a person's row (delete,
 * already-has, snooze, move-out) the first reserve candidate WITH a photo
 * promotes into the row, keeping it at up to [MAX_VISIBLE] cards.
 */
sealed class GiftOp {
    data class SetStatus(val cardId: Long, val status: String) : GiftOp()
    data class Remove(val cardId: Long, val alreadyHas: Boolean) : GiftOp()
    data class Snooze(val cardId: Long, val untilEpochMillis: Long) : GiftOp()
    data class Move(val cardId: Long, val targetPersonKey: String) : GiftOp()
    data class SwapWithReserve(val visibleCardId: Long, val reserveCardId: Long) : GiftOp()
}

data class PersonRow(
    val person: Person,
    val visible: List<GiftCard>,
    val reserve: List<GiftCard>,
)

data class EffectiveState(
    val rows: List<PersonRow>,
    val snoozed: List<SnoozedCard>,
    val alreadyHas: List<AlreadyHas>,
) {
    fun row(personKey: String): PersonRow? = rows.firstOrNull { it.person.key == personKey }
}

object GiftStore {

    const val MAX_VISIBLE = 20
    const val SNOOZE_MILLIS = 3L * 24 * 60 * 60 * 1000

    fun apply(dataset: GiftDataset, ops: List<GiftOp>, nowMillis: Long): EffectiveState {
        val visible = LinkedHashMap<String, MutableList<GiftCard>>()
        val reserve = LinkedHashMap<String, MutableList<GiftCard>>()
        for (person in dataset.people) {
            visible[person.key] = dataset.gifts.filter { it.personKey == person.key }.toMutableList()
            reserve[person.key] = dataset.reserves[person.key].orEmpty().toMutableList()
        }
        val snoozed = dataset.snoozed.toMutableList()
        val alreadyHas = dataset.alreadyHas.toMutableList()

        fun findVisible(cardId: Long): Pair<String, Int>? {
            for ((key, list) in visible) {
                val idx = list.indexOfFirst { it.id == cardId }
                if (idx >= 0) return key to idx
            }
            return null
        }

        /** Promote the first photo-bearing reserve into the row, if it has room. */
        fun promote(personKey: String) {
            val row = visible[personKey] ?: return
            if (row.size >= MAX_VISIBLE) return
            val pool = reserve[personKey] ?: return
            val idx = pool.indexOfFirst { it.hasPhoto }
            if (idx < 0) return
            row.add(pool.removeAt(idx))
        }

        fun takeOut(cardId: Long): GiftCard? {
            val (key, idx) = findVisible(cardId) ?: return null
            val card = visible.getValue(key).removeAt(idx)
            promote(key)
            return card
        }

        for (op in ops) {
            when (op) {
                is GiftOp.SetStatus -> {
                    val (key, idx) = findVisible(op.cardId) ?: continue
                    val list = visible.getValue(key)
                    list[idx] = list[idx].copy(status = op.status)
                }
                is GiftOp.Remove -> {
                    val card = takeOut(op.cardId) ?: continue
                    if (op.alreadyHas) {
                        alreadyHas.add(AlreadyHas(card.personKey, card.name, card.kind))
                    }
                }
                is GiftOp.Snooze -> {
                    val card = takeOut(op.cardId) ?: continue
                    snoozed.add(SnoozedCard(card, op.untilEpochMillis))
                }
                is GiftOp.Move -> {
                    if (!visible.containsKey(op.targetPersonKey)) continue
                    val card = takeOut(op.cardId) ?: continue
                    val moved = card.copy(personKey = op.targetPersonKey, status = GiftDataset.STATUS_IDEA)
                    val targetRow = visible.getValue(op.targetPersonKey)
                    if (targetRow.size < MAX_VISIBLE) {
                        targetRow.add(moved)
                    } else {
                        // Full row: park at the TOP of the reserve pool so it
                        // is the next card promoted for that person.
                        reserve.getOrPut(op.targetPersonKey) { mutableListOf() }.add(0, moved)
                    }
                }
                is GiftOp.SwapWithReserve -> {
                    val (key, idx) = findVisible(op.visibleCardId) ?: continue
                    val pool = reserve[key] ?: continue
                    val rIdx = pool.indexOfFirst { it.id == op.reserveCardId }
                    if (rIdx < 0) continue
                    val candidate = pool.removeAt(rIdx)
                    visible.getValue(key)[idx] =
                        candidate.copy(personKey = key, status = GiftDataset.STATUS_IDEA)
                }
            }
        }

        // Snooze returns: expired snoozes come back — into the row when it
        // has room, otherwise to the top of that person's reserve pool.
        val stillSnoozed = ArrayList<SnoozedCard>()
        for (entry in snoozed.sortedBy { it.untilEpochMillis }) {
            if (entry.untilEpochMillis > nowMillis) {
                stillSnoozed.add(entry)
                continue
            }
            val card = entry.card
            val row = visible[card.personKey]
            if (row != null && row.size < MAX_VISIBLE) {
                row.add(card)
            } else if (row != null) {
                reserve.getOrPut(card.personKey) { mutableListOf() }.add(0, card)
            }
        }

        val rows = dataset.people.map { person ->
            PersonRow(
                person = person,
                visible = visible[person.key].orEmpty().toList(),
                reserve = reserve[person.key].orEmpty().toList(),
            )
        }
        return EffectiveState(rows, stillSnoozed, alreadyHas)
    }

    /** Same-kind reserve candidates for the local Similar action. */
    fun similarCandidates(state: EffectiveState, card: GiftCard): List<GiftCard> {
        val row = state.row(card.personKey) ?: return emptyList()
        return row.reserve.filter { it.kind == card.kind && it.id != card.id }
    }

    // ------------------------------------------------------------ op codec
    // The op log persists as a JSON array in SharedPreferences.

    fun opsToJson(ops: List<GiftOp>): String {
        val list = ops.map { op ->
            when (op) {
                is GiftOp.SetStatus -> mapOf(
                    "type" to "set_status", "card_id" to op.cardId, "status" to op.status,
                )
                is GiftOp.Remove -> mapOf(
                    "type" to "remove", "card_id" to op.cardId, "already_has" to op.alreadyHas,
                )
                is GiftOp.Snooze -> mapOf(
                    "type" to "snooze", "card_id" to op.cardId, "until" to op.untilEpochMillis,
                )
                is GiftOp.Move -> mapOf(
                    "type" to "move", "card_id" to op.cardId, "target" to op.targetPersonKey,
                )
                is GiftOp.SwapWithReserve -> mapOf(
                    "type" to "swap", "card_id" to op.visibleCardId, "reserve_id" to op.reserveCardId,
                )
            }
        }
        return MiniJson.stringify(list)
    }

    fun opsFromJson(jsonText: String): List<GiftOp> {
        val parsed = try {
            MiniJson.parse(jsonText)
        } catch (e: Exception) {
            return emptyList()
        }
        val list = parsed as? List<*> ?: return emptyList()
        return list.mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            val cardId = (m["card_id"] as? Number)?.toLong() ?: return@mapNotNull null
            when (m["type"] as? String) {
                "set_status" -> (m["status"] as? String)?.let { GiftOp.SetStatus(cardId, it) }
                "remove" -> GiftOp.Remove(cardId, m["already_has"] as? Boolean ?: false)
                "snooze" -> (m["until"] as? Number)?.toLong()?.let { GiftOp.Snooze(cardId, it) }
                "move" -> (m["target"] as? String)?.let { GiftOp.Move(cardId, it) }
                "swap" -> (m["reserve_id"] as? Number)?.toLong()
                    ?.let { GiftOp.SwapWithReserve(cardId, it) }
                else -> null
            }
        }
    }
}
