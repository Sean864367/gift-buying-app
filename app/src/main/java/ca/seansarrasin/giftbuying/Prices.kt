package ca.seansarrasin.giftbuying

import java.text.NumberFormat
import java.util.Locale

/** CAD price formatting (no Android APIs; JVM-unit-tested). */
object Prices {

    private val wholeDollars: NumberFormat =
        NumberFormat.getNumberInstance(Locale.CANADA).apply { maximumFractionDigits = 0 }

    /** 8999 -> "$89.99"; 7500 -> "$75"; 129900 -> "$1,299.00". */
    fun format(priceCents: Long): String {
        val dollars = priceCents / 100
        val cents = Math.abs(priceCents % 100)
        return if (cents == 0L) {
            "$" + wholeDollars.format(dollars)
        } else {
            "$" + wholeDollars.format(dollars) + "." + cents.toString().padStart(2, '0')
        }
    }
}
