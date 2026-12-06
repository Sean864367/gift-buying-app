package ca.seansarrasin.giftbuying

import android.content.Context

/**
 * On-device persistence: the last downloaded dataset (so the app works
 * offline and refreshes never blank it), the local action op log, and the
 * selected person. Plain SharedPreferences — the dataset is ~60 KB.
 */
object GiftPrefs {

    private const val PREFS = "giftbuying"
    private const val KEY_DATA = "data_json"
    private const val KEY_OPS = "ops_json"
    private const val KEY_PERSON = "person_key"

    fun loadDataJson(context: Context): String? =
        prefs(context).getString(KEY_DATA, null)

    fun saveDataJson(context: Context, json: String) {
        prefs(context).edit().putString(KEY_DATA, json).apply()
    }

    fun loadOps(context: Context): List<GiftOp> {
        val raw = prefs(context).getString(KEY_OPS, null) ?: return emptyList()
        return GiftStore.opsFromJson(raw)
    }

    fun saveOps(context: Context, ops: List<GiftOp>) {
        prefs(context).edit().putString(KEY_OPS, GiftStore.opsToJson(ops)).apply()
    }

    fun loadPersonKey(context: Context): String? =
        prefs(context).getString(KEY_PERSON, null)

    fun savePersonKey(context: Context, key: String) {
        prefs(context).edit().putString(KEY_PERSON, key).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
