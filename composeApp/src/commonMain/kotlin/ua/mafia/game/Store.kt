package ua.mafia.game

import kotlinx.coroutines.flow.StateFlow

/** Стан покупки набору платних тем. */
data class StoreState(
    /** Набір куплено (або отримано за промокодом). */
    val owned: Boolean = false,
    /** Ціна з Google Play у валюті покупця, коли вже відома. */
    val price: String? = null,
    /** Магазин підключився і можна натискати «Купити». */
    val ready: Boolean = false,
)

/** Покупки в застосунку. Є лише в Android-версії; на Mac і у вебі [Platform.store] — null. */
interface Store {
    val state: StateFlow<StoreState>
    /** Відкрити вікно оплати Google Play. Повертає повідомлення для гравця або null. */
    fun buy(): String?
    /** Перечитати покупки: після повернення в застосунок, зокрема після промокоду в Play Маркеті. */
    fun refresh()
}

/** Ідентифікатор товару в Play Console: разова покупка всіх платних тем. */
const val THEMES_PRODUCT = "noir_themes"
