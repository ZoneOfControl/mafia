package ua.mafia.game

import kotlinx.coroutines.flow.StateFlow

/** Стан покупок у застосунку. */
data class StoreState(
    /** Куплені товари ([THEMES_PRODUCT], [ROLES_PRODUCT]). */
    val owned: Set<String> = emptySet(),
    /** Ціни з Google Play у валюті покупця, коли вже відомі: товар → ціна. */
    val prices: Map<String, String> = emptyMap(),
    /** Магазин підключився і можна натискати «Купити». */
    val ready: Boolean = false,
) {
    fun owns(product: String) = product in owned
}

/** Покупки в застосунку. Є лише в Android-версії; на Mac і у вебі [Platform.store] — null. */
interface Store {
    val state: StateFlow<StoreState>
    /** Відкрити вікно оплати Google Play для товару. Повертає повідомлення для гравця або null. */
    fun buy(product: String): String?
    /** Перечитати покупки: після повернення в застосунок, зокрема після промокоду в Play Маркеті. */
    fun refresh()
}

/** Ідентифікатор товару в Play Console: разова покупка всіх платних тем. */
const val THEMES_PRODUCT = "noir_themes"

/** Ідентифікатор товару в Play Console: разова покупка набору «Розширені ролі». */
const val ROLES_PRODUCT = "extra_roles"

/** Усі товари гри. */
val PRODUCTS = listOf(THEMES_PRODUCT, ROLES_PRODUCT)
