package ca.seansarrasin.giftbuying

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import java.util.concurrent.Executors

/**
 * Gift Buying — native companion to the Gift Buying Space.
 *
 * The Space's dataset is canonical: the app downloads gift-data.json from
 * this repo's `data` branch at launch (falling back to the last download,
 * then the bundled copy). Actions are LOCAL to the phone (v1): each one
 * appends an op to a persisted log that is re-applied over the dataset,
 * so a data refresh never wipes on-phone actions. See SPEC.md.
 *
 * Back navigation (Sean's standing rule, Dec 6, 2026): back returns to
 * the previously viewed person (see NavStack); only at the root — the
 * person showing when the app opened, with nobody left to go back to —
 * does back ask "Leave Gift Buying?" before exiting.
 */
class MainActivity : ComponentActivity() {

    private val executor = Executors.newCachedThreadPool()

    private lateinit var chipsRow: LinearLayout
    private lateinit var tasteNote: TextView
    private lateinit var grid: GridView
    private lateinit var emptyText: TextView

    private var dataset: GiftDataset? = null
    private var ops: MutableList<GiftOp> = mutableListOf()
    private var selectedKey: String? = null
    private var state: EffectiveState? = null
    private val personNav = NavStack()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        chipsRow = findViewById(R.id.chips_row)
        tasteNote = findViewById(R.id.taste_note)
        grid = findViewById(R.id.gift_grid)
        emptyText = findViewById(R.id.empty_text)
        findViewById<TextView>(R.id.refresh_button).setOnClickListener { refreshData(manual = true) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val previous = personNav.pop()
                if (previous != null) {
                    selectedKey = previous
                    GiftPrefs.savePersonKey(this@MainActivity, previous)
                    render()
                } else {
                    confirmExit()
                }
            }
        })

        ops = GiftPrefs.loadOps(this).toMutableList()
        selectedKey = GiftPrefs.loadPersonKey(this)

        // Show something immediately: last download, else the bundled copy.
        val initial = GiftPrefs.loadDataJson(this) ?: readBundledData()
        if (initial != null) {
            try {
                dataset = GiftDataset.parse(initial)
            } catch (e: Exception) {
                dataset = null
            }
        }
        render()
        refreshData(manual = false)

        grid.setOnItemClickListener { _, _, position, _ ->
            currentCard(position)?.let { openProduct(it) }
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            currentCard(position)?.let { showMenu(it) }
            true
        }
    }

    // ------------------------------------------------------------ data flow

    private fun readBundledData(): String? = try {
        assets.open("gift-data.json").bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        null
    }

    private fun refreshData(manual: Boolean) {
        executor.execute {
            val text = DataFetcher.fetchData(System.currentTimeMillis())
            val parsed = text?.let {
                try {
                    GiftDataset.parse(it)
                } catch (e: Exception) {
                    null
                }
            }
            runOnUiThread {
                if (parsed != null && text != null) {
                    dataset = parsed
                    GiftPrefs.saveDataJson(this, text)
                    render()
                    if (manual) toast("Gift list updated")
                } else if (manual) {
                    toast("Couldn't refresh — showing the saved list")
                }
            }
        }
    }

    // --------------------------------------------------------------- render

    private fun render() {
        val ds = dataset
        if (ds == null) {
            emptyText.text = "No gift data yet — check your connection and tap ↻."
            emptyText.visibility = View.VISIBLE
            grid.visibility = View.GONE
            return
        }
        if (selectedKey == null || ds.person(selectedKey!!) == null) {
            selectedKey = ds.people.firstOrNull()?.key
        }
        val eff = GiftStore.apply(ds, ops, System.currentTimeMillis())
        state = eff

        chipsRow.removeAllViews()
        for (row in eff.rows) {
            val chip = Button(this)
            chip.text = row.person.name
            chip.textSize = 14f
            val selected = row.person.key == selectedKey
            chip.setTextColor(if (selected) Color.parseColor("#10222B") else Color.WHITE)
            chip.setBackgroundColor(
                if (selected) Color.parseColor("#FFC94D") else Color.parseColor("#1B3644")
            )
            chip.setOnClickListener {
                val current = selectedKey
                if (current != null && current != row.person.key) {
                    personNav.push(current, row.person.key)
                    selectedKey = row.person.key
                    GiftPrefs.savePersonKey(this, row.person.key)
                    render()
                }
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            lp.setMargins(0, 0, 8, 0)
            chipsRow.addView(chip, lp)
        }

        val row = eff.row(selectedKey!!)
        val note = row?.person?.tasteNote
        if (note.isNullOrBlank()) {
            tasteNote.visibility = View.GONE
        } else {
            tasteNote.visibility = View.VISIBLE
            tasteNote.text = note
        }
        val cards = row?.visible.orEmpty()
        emptyText.visibility = if (cards.isEmpty()) View.VISIBLE else View.GONE
        emptyText.text = "No gift ideas here right now."
        grid.visibility = if (cards.isEmpty()) View.GONE else View.VISIBLE
        grid.adapter = GiftAdapter(cards)
    }

    /** Root back press: confirm before leaving the app (standing rule). */
    private fun confirmExit() {
        AlertDialog.Builder(this)
            .setTitle("Leave Gift Buying?")
            .setNegativeButton("Stay", null)
            .setPositiveButton("Leave") { _, _ -> finish() }
            .show()
    }

    private fun currentCard(position: Int): GiftCard? {
        val key = selectedKey ?: return null
        return state?.row(key)?.visible?.getOrNull(position)
    }

    // -------------------------------------------------------------- actions

    private fun applyOp(op: GiftOp, confirmation: String) {
        ops.add(op)
        GiftPrefs.saveOps(this, ops)
        render()
        toast(confirmation)
    }

    private fun openProduct(card: GiftCard) {
        val url = card.buyUrl
        if (url.isNullOrBlank()) {
            toast("No product link for this card")
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            toast("Could not open the product page")
        }
    }

    private fun showMenu(card: GiftCard) {
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        fun add(label: String, action: () -> Unit) {
            labels.add(label)
            actions.add(action)
        }
        if (card.status != GiftDataset.STATUS_SHORTLISTED) {
            add("Save / Shortlist") {
                applyOp(GiftOp.SetStatus(card.id, GiftDataset.STATUS_SHORTLISTED), "Shortlisted: ${card.name}")
            }
        }
        if (card.status != GiftDataset.STATUS_BOUGHT) {
            add("Mark bought") {
                applyOp(GiftOp.SetStatus(card.id, GiftDataset.STATUS_BOUGHT), "Bought: ${card.name}")
            }
        }
        if (card.status != GiftDataset.STATUS_IDEA) {
            add("Back to idea") {
                applyOp(GiftOp.SetStatus(card.id, GiftDataset.STATUS_IDEA), "Back to idea: ${card.name}")
            }
        }
        add("Snooze for 3 days") {
            applyOp(
                GiftOp.Snooze(card.id, System.currentTimeMillis() + GiftStore.SNOOZE_MILLIS),
                "Snoozed for 3 days: ${card.name}",
            )
        }
        add("Already has it") {
            applyOp(GiftOp.Remove(card.id, alreadyHas = true), "Noted as already owned: ${card.name}")
        }
        add("Move to…") { showMovePicker(card) }
        add("Similar") { showSimilar(card) }
        add("Delete") {
            applyOp(GiftOp.Remove(card.id, alreadyHas = false), "Deleted: ${card.name}")
        }
        AlertDialog.Builder(this)
            .setTitle(card.name)
            .setItems(labels.toTypedArray()) { _, which -> actions[which]() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMovePicker(card: GiftCard) {
        val ds = dataset ?: return
        val others = ds.people.filter { it.key != card.personKey }
        AlertDialog.Builder(this)
            .setTitle("Move to…")
            .setItems(others.map { it.name }.toTypedArray()) { _, which ->
                val target = others[which]
                applyOp(GiftOp.Move(card.id, target.key), "Moved to ${target.name}: ${card.name}")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSimilar(card: GiftCard) {
        val eff = state ?: return
        val candidates = GiftStore.similarCandidates(eff, card)
        if (candidates.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Similar")
                .setMessage(
                    "No similar ${card.kind} ideas are waiting in the reserve pool " +
                        "for this person yet. New reserves arrive with the list refresh.",
                )
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val labels = candidates.map { "${it.name} — ${Prices.format(it.priceCents)}" }
        AlertDialog.Builder(this)
            .setTitle("Similar ${card.kind} ideas")
            .setItems(labels.toTypedArray()) { _, which ->
                val pick = candidates[which]
                applyOp(
                    GiftOp.SwapWithReserve(card.id, pick.id),
                    "Swapped in: ${pick.name}",
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    // -------------------------------------------------------------- adapter

    private inner class GiftAdapter(private val cards: List<GiftCard>) : BaseAdapter() {
        override fun getCount(): Int = cards.size
        override fun getItem(position: Int): GiftCard = cards[position]
        override fun getItemId(position: Int): Long = cards[position].id

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.item_gift, parent, false)
            val card = getItem(position)
            val image = view.findViewById<ImageView>(R.id.card_image)
            val tile = view.findViewById<TextView>(R.id.card_tile)
            val menu = view.findViewById<TextView>(R.id.card_menu)
            val name = view.findViewById<TextView>(R.id.card_name)
            val price = view.findViewById<TextView>(R.id.card_price)
            val retailer = view.findViewById<TextView>(R.id.card_retailer)
            val chip = view.findViewById<TextView>(R.id.card_status)

            tile.text = card.initial
            ImageLoader.bind(card, image, tile)
            name.text = card.name
            price.text = buildString {
                append(Prices.format(card.priceCents))
                card.regularPriceCents?.takeIf { it > card.priceCents }?.let {
                    append("  (was ").append(Prices.format(it)).append(")")
                }
            }
            retailer.text = card.retailer ?: ""
            chip.text = when (card.status) {
                GiftDataset.STATUS_BOUGHT -> "Bought"
                GiftDataset.STATUS_SHORTLISTED -> "Shortlisted"
                else -> "Idea"
            }
            chip.setBackgroundResource(
                when (card.status) {
                    GiftDataset.STATUS_BOUGHT -> R.drawable.chip_bought
                    GiftDataset.STATUS_SHORTLISTED -> R.drawable.chip_shortlisted
                    else -> R.drawable.chip_idea
                }
            )
            menu.setOnClickListener { showMenu(card) }
            return view
        }
    }
}
