package ca.seansarrasin.giftbuying

/**
 * Gift dataset model (no Android APIs; JVM-unit-tested).
 *
 * Mirrors gift-data.json, exported from the Gift Buying Space (the Space is
 * canonical) by scripts/export_data.py and published on this repo's `data`
 * branch. A card "has a photo" when it carries a product image — either a
 * direct image_url or the Space's image_key for its stored/bundled photo;
 * that matches the Space's promotion rule (only photo-bearing reserves
 * promote). The phone can only fetch image_url directly; image_key-only
 * cards render the initial-letter tile on device (see SPEC.md).
 */
data class Person(
    val key: String,
    val name: String,
    val tasteNote: String?,
)

data class GiftCard(
    val id: Long,
    val personKey: String,
    val name: String,
    val kind: String,
    val brand: String?,
    val priceCents: Long,
    val regularPriceCents: Long?,
    val retailer: String?,
    val buyUrl: String?,
    val imageUrl: String?,
    val imageKey: String?,
    val status: String,
    val why: String?,
    val saleNote: String?,
    val isPlanned: Boolean,
    val isCustom: Boolean,
) {
    val hasPhoto: Boolean
        get() = !imageUrl.isNullOrBlank() || !imageKey.isNullOrBlank()

    /** First letter for the fallback tile, e.g. "L" for the LEGO set. */
    val initial: String
        get() = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
}

data class SnoozedCard(
    val card: GiftCard,
    val untilEpochMillis: Long,
)

data class AlreadyHas(
    val personKey: String,
    val name: String,
    val kind: String,
)

data class GiftDataset(
    val people: List<Person>,
    val gifts: List<GiftCard>,
    val reserves: Map<String, List<GiftCard>>,
    val snoozed: List<SnoozedCard>,
    val alreadyHas: List<AlreadyHas>,
) {
    fun person(key: String): Person? = people.firstOrNull { it.key == key }

    companion object {
        const val STATUS_IDEA = "idea"
        const val STATUS_SHORTLISTED = "shortlisted"
        const val STATUS_BOUGHT = "bought"

        /** Parse gift-data.json text; throws MiniJson.JsonException on bad shape. */
        fun parse(jsonText: String): GiftDataset {
            val root = MiniJson.parse(jsonText) as? Map<*, *>
                ?: throw MiniJson.JsonException("gift data root is not an object")
            val people = (root["people"] as? List<*>).orEmpty().mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                val key = m.str("key") ?: return@mapNotNull null
                Person(
                    key = key,
                    name = m.str("name") ?: key,
                    tasteNote = m.str("taste_note"),
                )
            }
            val gifts = (root["gifts"] as? List<*>).orEmpty().mapNotNull { card(it) }
            val reserves = LinkedHashMap<String, List<GiftCard>>()
            (root["reserves"] as? Map<*, *>)?.forEach { (k, v) ->
                val key = k as? String ?: return@forEach
                reserves[key] = (v as? List<*>).orEmpty().mapNotNull { card(it) }
            }
            val snoozed = (root["snoozed"] as? List<*>).orEmpty().mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                val c = card(m["card"]) ?: return@mapNotNull null
                val until = m.long("until_epoch_millis") ?: return@mapNotNull null
                SnoozedCard(c, until)
            }
            val alreadyHas = (root["already_has"] as? List<*>).orEmpty().mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                val pk = m.str("person_key") ?: return@mapNotNull null
                val nm = m.str("name") ?: return@mapNotNull null
                AlreadyHas(pk, nm, m.str("kind") ?: "gift")
            }
            return GiftDataset(people, gifts, reserves, snoozed, alreadyHas)
        }

        private fun card(raw: Any?): GiftCard? {
            val m = raw as? Map<*, *> ?: return null
            val id = m.long("id") ?: return null
            val personKey = m.str("person_key") ?: return null
            val name = m.str("name") ?: return null
            return GiftCard(
                id = id,
                personKey = personKey,
                name = name,
                kind = m.str("kind") ?: "gift",
                brand = m.str("brand"),
                priceCents = m.long("price_cents") ?: 0L,
                regularPriceCents = m.long("regular_price_cents"),
                retailer = m.str("retailer"),
                buyUrl = m.str("buy_url"),
                imageUrl = m.str("image_url"),
                imageKey = m.str("image_key"),
                status = m.str("status") ?: STATUS_IDEA,
                why = m.str("why"),
                saleNote = m.str("sale_note"),
                isPlanned = m.bool("is_planned"),
                isCustom = m.bool("is_custom"),
            )
        }

        private fun Map<*, *>.str(key: String): String? =
            (this[key] as? String)?.takeIf { it.isNotEmpty() }

        private fun Map<*, *>.long(key: String): Long? = when (val v = this[key]) {
            is Long -> v
            is Int -> v.toLong()
            is Double -> v.toLong()
            else -> null
        }

        private fun Map<*, *>.bool(key: String): Boolean = this[key] as? Boolean ?: false
    }
}
