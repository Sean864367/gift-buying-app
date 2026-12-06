package ca.seansarrasin.giftbuying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GiftDataTest {

    // Shape exactly as scripts/export_data.py publishes it.
    private val sample = """
        {
          "exported_at": "2026-12-06T13:00:00Z",
          "people": [
            {"key": "sean", "name": "Sean", "taste_note": null},
            {"key": "paige", "name": "Paige", "taste_note": "Leans toward: toque"}
          ],
          "gifts": [
            {"id": 15, "person_key": "paige", "name": "Life Comfort Weighted Blanket",
             "kind": "blanket", "brand": null, "price_cents": 8999,
             "regular_price_cents": 12999, "retailer": "Costco.ca",
             "buy_url": "https://www.costco.ca/p/1", "image_url": null,
             "image_key": "paige-blanket", "status": "idea", "why": "Cozy.",
             "sale_note": "Save $40", "is_planned": false, "is_custom": false},
            {"id": 16, "person_key": "paige", "name": "Plain Mug",
             "kind": "gift", "brand": null, "price_cents": 1200,
             "regular_price_cents": null, "retailer": null,
             "buy_url": null, "image_url": null,
             "image_key": null, "status": "shortlisted", "why": null,
             "sale_note": null, "is_planned": false, "is_custom": true}
          ],
          "reserves": {"paige": [
            {"id": 201, "person_key": "paige", "name": "Reserve Book",
             "kind": "book", "brand": null, "price_cents": 2500,
             "regular_price_cents": null, "retailer": "Indigo",
             "buy_url": "https://example.com", "image_url": "https://example.com/b.jpg",
             "image_key": null, "status": "idea", "why": null,
             "sale_note": null, "is_planned": false, "is_custom": false}
          ]},
          "snoozed": [],
          "already_has": [{"person_key": "paige", "name": "Old Scarf", "kind": "scarf"}]
        }
    """.trimIndent()

    @Test
    fun parsesExportShape() {
        val ds = GiftDataset.parse(sample)
        assertEquals(2, ds.people.size)
        assertEquals("Leans toward: toque", ds.person("paige")?.tasteNote)
        assertNull(ds.person("sean")?.tasteNote)
        assertEquals(2, ds.gifts.size)

        val blanket = ds.gifts[0]
        assertEquals(15L, blanket.id)
        assertEquals("blanket", blanket.kind)
        assertEquals(8999L, blanket.priceCents)
        assertEquals(12999L, blanket.regularPriceCents)
        // image_key counts as having a photo (the Space's stored photo),
        // even though the phone cannot fetch it directly.
        assertTrue(blanket.hasPhoto)
        assertEquals("L", blanket.initial)

        val mug = ds.gifts[1]
        assertFalse(mug.hasPhoto)
        assertEquals("shortlisted", mug.status)
        assertTrue(mug.isCustom)

        assertEquals(1, ds.reserves["paige"]?.size)
        assertEquals(201L, ds.reserves["paige"]?.get(0)?.id)
        assertEquals(listOf(AlreadyHas("paige", "Old Scarf", "scarf")), ds.alreadyHas)
        assertTrue(ds.snoozed.isEmpty())
    }

    @Test
    fun priceFormatting() {
        assertEquals("$89.99", Prices.format(8999))
        assertEquals("$1,299.00", Prices.format(129900))
        assertEquals("$0.05", Prices.format(5))
        assertEquals("$75", Prices.format(7500))
    }
}
