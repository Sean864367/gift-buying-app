package ca.seansarrasin.giftbuying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GiftStoreTest {

    private fun card(
        id: Long,
        person: String,
        name: String = "Gift $id",
        kind: String = "gift",
        photo: Boolean = true,
        status: String = "idea",
    ) = GiftCard(
        id = id, personKey = person, name = name, kind = kind, brand = null,
        priceCents = 1000, regularPriceCents = null, retailer = "Test Shop",
        buyUrl = "https://example.com/$id",
        imageUrl = if (photo) "https://example.com/img/$id.jpg" else null,
        imageKey = null, status = status, why = null, saleNote = null,
        isPlanned = false, isCustom = false,
    )

    private fun dataset(
        people: List<Person>,
        gifts: List<GiftCard>,
        reserves: Map<String, List<GiftCard>> = emptyMap(),
    ) = GiftDataset(people, gifts, reserves, emptyList(), emptyList())

    private val ann = Person("ann", "Ann", null)
    private val bob = Person("bob", "Bob", "Leans toward: books")

    /** Ann: 20 visible (1..20). Reserves: 201 no photo, 202 photo, 203 photo. */
    private fun fullAnnDataset(): GiftDataset {
        val gifts = (1L..20L).map { card(it, "ann") }
        val reserves = mapOf(
            "ann" to listOf(
                card(201, "ann", photo = false),
                card(202, "ann"),
                card(203, "ann"),
            ),
        )
        return dataset(listOf(ann, bob), gifts, reserves)
    }

    @Test
    fun promotionPicksFirstPhotoBearingReserve() {
        val state = GiftStore.apply(
            fullAnnDataset(),
            listOf(GiftOp.Remove(1, alreadyHas = false)),
            nowMillis = 0,
        )
        val row = state.row("ann")!!
        assertEquals(20, row.visible.size)
        assertFalse(row.visible.any { it.id == 1L })
        // 202 (first WITH a photo) promoted; 201 (no photo) stays in reserve.
        assertTrue(row.visible.any { it.id == 202L })
        assertEquals(listOf(201L, 203L), row.reserve.map { it.id })
    }

    @Test
    fun promotionSkippedWhenNoPhotoBearingReserve() {
        val ds = dataset(
            listOf(ann),
            (1L..20L).map { card(it, "ann") },
            mapOf("ann" to listOf(card(201, "ann", photo = false))),
        )
        val state = GiftStore.apply(ds, listOf(GiftOp.Remove(1, false)), 0)
        assertEquals(19, state.row("ann")!!.visible.size)
        assertEquals(listOf(201L), state.row("ann")!!.reserve.map { it.id })
    }

    @Test
    fun moveIntoFullRowParksAtReserveTopAndIsNextPromoted() {
        val gifts = (1L..20L).map { card(it, "ann") } + (101L..120L).map { card(it, "bob") }
        val ds = dataset(
            listOf(ann, bob), gifts,
            mapOf("bob" to listOf(card(301, "bob"))),
        )
        val moved = GiftStore.apply(ds, listOf(GiftOp.Move(5, "bob")), 0)
        val bobRow = moved.row("bob")!!
        assertEquals(20, bobRow.visible.size)
        assertFalse(bobRow.visible.any { it.id == 5L })
        // Parked at the TOP of Bob's reserve, ahead of 301.
        assertEquals(listOf(5L, 301L), bobRow.reserve.map { it.id })
        assertEquals("bob", bobRow.reserve[0].personKey)
        assertEquals("idea", bobRow.reserve[0].status)

        // The next removal from Bob's row promotes the parked card first.
        val after = GiftStore.apply(
            ds,
            listOf(GiftOp.Move(5, "bob"), GiftOp.Remove(101, false)),
            0,
        )
        val bobAfter = after.row("bob")!!
        assertEquals(20, bobAfter.visible.size)
        assertTrue(bobAfter.visible.any { it.id == 5L })
        assertEquals(listOf(301L), bobAfter.reserve.map { it.id })
    }

    @Test
    fun moveIntoRowWithRoomLandsAsIdea() {
        val gifts = (1L..20L).map { card(it, "ann") } + (101L..105L).map { card(it, "bob") }
        val ds = dataset(listOf(ann, bob), gifts)
        val state = GiftStore.apply(
            ds,
            listOf(GiftOp.SetStatus(7, "shortlisted"), GiftOp.Move(7, "bob")),
            0,
        )
        val bobRow = state.row("bob")!!
        assertEquals(6, bobRow.visible.size)
        val movedCard = bobRow.visible.first { it.id == 7L }
        assertEquals("idea", movedCard.status) // status resets on move
        assertEquals("bob", movedCard.personKey)
        assertFalse(state.row("ann")!!.visible.any { it.id == 7L })
    }

    @Test
    fun snoozeHidesThenReturnsAfter3Days() {
        val t0 = 1_000_000L
        val until = t0 + GiftStore.SNOOZE_MILLIS
        val ds = fullAnnDataset()
        val ops = listOf(GiftOp.Snooze(2, until))

        val during = GiftStore.apply(ds, ops, nowMillis = t0 + 60_000)
        assertFalse(during.row("ann")!!.visible.any { it.id == 2L })
        assertEquals(1, during.snoozed.size)
        assertEquals(2L, during.snoozed[0].card.id)
        // The freed slot was refilled by promotion.
        assertEquals(20, during.row("ann")!!.visible.size)

        val after = GiftStore.apply(ds, ops, nowMillis = until)
        assertTrue(after.snoozed.isEmpty())
        // Row is full again (promotion filled it), so the returned card
        // parks at the top of the reserve pool.
        assertEquals(2L, after.row("ann")!!.reserve.first().id)
    }

    @Test
    fun snoozeReturnsIntoRowWhenThereIsRoom() {
        val t0 = 5_000L
        val until = t0 + GiftStore.SNOOZE_MILLIS
        val ds = dataset(listOf(ann), (1L..19L).map { card(it, "ann") })
        val ops = listOf(GiftOp.Snooze(3, until))
        val during = GiftStore.apply(ds, ops, nowMillis = t0)
        assertEquals(18, during.row("ann")!!.visible.size)
        val after = GiftStore.apply(ds, ops, nowMillis = until + 1)
        assertEquals(19, after.row("ann")!!.visible.size)
        assertTrue(after.row("ann")!!.visible.any { it.id == 3L })
    }

    @Test
    fun overlayReapplicationPreservesBoughtStatusAndMove() {
        val giftsV1 = (1L..20L).map { card(it, "ann") } + (101L..105L).map { card(it, "bob") }
        val v1 = dataset(listOf(ann, bob), giftsV1)
        val ops = listOf(
            GiftOp.SetStatus(3, "bought"),
            GiftOp.Move(4, "bob"),
        )
        // A refresh lands: same ids, changed prices and a renamed card.
        val giftsV2 = giftsV1.map { it.copy(priceCents = it.priceCents + 500) }
        val v2 = dataset(listOf(ann, bob), giftsV2)

        val before = GiftStore.apply(v1, ops, 0)
        val after = GiftStore.apply(v2, ops, 0)
        for (state in listOf(before, after)) {
            val annRow = state.row("ann")!!
            assertEquals("bought", annRow.visible.first { it.id == 3L }.status)
            assertFalse(annRow.visible.any { it.id == 4L })
            assertTrue(state.row("bob")!!.visible.any { it.id == 4L })
        }
        // And the refreshed data really is the new data underneath.
        assertEquals(1500L, after.row("ann")!!.visible.first { it.id == 3L }.priceCents)
    }

    @Test
    fun swapWithReserveTakesTheSlot() {
        val gifts = listOf(card(1, "ann"), card(2, "ann"), card(3, "ann"))
        val ds = dataset(
            listOf(ann), gifts,
            mapOf("ann" to listOf(card(201, "ann", kind = "book"), card(202, "ann"))),
        )
        val state = GiftStore.apply(ds, listOf(GiftOp.SwapWithReserve(2, 201)), 0)
        val row = state.row("ann")!!
        assertEquals(listOf(1L, 201L, 3L), row.visible.map { it.id })
        assertEquals("idea", row.visible[1].status)
        assertEquals(listOf(202L), row.reserve.map { it.id })
    }

    @Test
    fun removeWithAlreadyHasRecordsIt() {
        val ds = dataset(listOf(ann), listOf(card(1, "ann", name = "Wool Toque", kind = "toque")))
        val state = GiftStore.apply(ds, listOf(GiftOp.Remove(1, alreadyHas = true)), 0)
        assertTrue(state.row("ann")!!.visible.isEmpty())
        assertEquals(1, state.alreadyHas.size)
        assertEquals(AlreadyHas("ann", "Wool Toque", "toque"), state.alreadyHas[0])
    }

    @Test
    fun similarCandidatesAreSameKindReserves() {
        val gifts = listOf(card(1, "ann", kind = "book"))
        val ds = dataset(
            listOf(ann), gifts,
            mapOf(
                "ann" to listOf(
                    card(201, "ann", kind = "book"),
                    card(202, "ann", kind = "lego"),
                    card(203, "ann", kind = "book"),
                ),
            ),
        )
        val state = GiftStore.apply(ds, emptyList(), 0)
        val source = state.row("ann")!!.visible[0]
        assertEquals(
            listOf(201L, 203L),
            GiftStore.similarCandidates(state, source).map { it.id },
        )
    }

    @Test
    fun opsJsonRoundTrip() {
        val ops = listOf(
            GiftOp.SetStatus(1, "bought"),
            GiftOp.Remove(2, alreadyHas = true),
            GiftOp.Snooze(3, 123456789L),
            GiftOp.Move(4, "bob"),
            GiftOp.SwapWithReserve(5, 201),
        )
        assertEquals(ops, GiftStore.opsFromJson(GiftStore.opsToJson(ops)))
        assertEquals(emptyList<GiftOp>(), GiftStore.opsFromJson("not json"))
        assertEquals(emptyList<GiftOp>(), GiftStore.opsFromJson("{}"))
    }
}
