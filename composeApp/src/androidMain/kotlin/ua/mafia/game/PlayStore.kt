package ua.mafia.game

import android.app.Activity
import android.app.Application
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.lang.ref.WeakReference

/**
 * Покупки через Google Play Billing: нуарні теми й розширені ролі.
 * Промокоди Google теж приходять сюди як звичайні покупки: при поверненні в застосунок [refresh] їх підхоплює.
 * Куплене запам'ятовується локально, щоб усе було відкрите й без зв'язку з Play.
 */
class PlayStore(private val app: Application, private val prefs: android.content.SharedPreferences) : Store {
    private val _state = MutableStateFlow(StoreState(owned = PRODUCTS.filter { prefs.getBoolean(key(it), false) }.toSet()))
    override val state: StateFlow<StoreState> = _state

    /** Поточна активність — потрібна, щоб показати вікно оплати. */
    var activity: WeakReference<Activity>? = null
    private var details: Map<String, ProductDetails> = emptyMap()

    private val client: BillingClient = BillingClient.newBuilder(app)
        .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    init { connect() }

    private fun connect() {
        runCatching {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode != BillingClient.BillingResponseCode.OK) return
                    loadProduct()
                    refresh()
                }
                override fun onBillingServiceDisconnected() {}
            })
        }
    }

    private fun loadProduct() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(PRODUCTS.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
        }).build()
        client.queryProductDetailsAsync(params) { result, found ->
            val list = found.productDetailsList
            if (result.responseCode == BillingClient.BillingResponseCode.OK && list.isNotEmpty()) {
                details = list.associateBy { it.productId }
                _state.value = _state.value.copy(ready = true, prices = list.mapNotNull { d ->
                    d.oneTimePurchaseOfferDetails?.formattedPrice?.let { d.productId to it }
                }.toMap())
            }
        }
    }

    override fun refresh() {
        if (!client.isReady) {
            if (client.connectionState == BillingClient.ConnectionState.DISCONNECTED) connect()
            return
        }
        // Товари не завантажилися одразу (не було інтернету) — пробуємо ще
        if (details.isEmpty()) loadProduct()
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(list, full = true)
        }
    }

    /** [full] — це повний список покупок: якщо товару в ньому немає (повернення коштів), він знову закривається. */
    private fun handle(purchases: List<Purchase>, full: Boolean = false) {
        val paid = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        paid.filter { !it.isAcknowledged }.forEach { p ->
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
        }
        val bought = paid.flatMap { it.products }.filter { it in PRODUCTS }.toSet()
        val owned = if (full) bought else _state.value.owned + bought
        if (owned == _state.value.owned) return
        prefs.edit().apply { PRODUCTS.forEach { putBoolean(key(it), it in owned) } }.apply()
        _state.value = _state.value.copy(owned = owned)
    }

    override fun buy(product: String): String? {
        val d = details[product] ?: return "Google Play ще не відповів. Спробуй за кілька секунд."
        val act = activity?.get() ?: return "Не вдалося відкрити оплату."
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()
        )).build()
        val r = client.launchBillingFlow(act, params)
        return when (r.responseCode) {
            BillingClient.BillingResponseCode.OK, BillingClient.BillingResponseCode.USER_CANCELED -> null
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> { refresh(); "Уже куплено — відкриваю." }
            else -> "Google Play не зміг відкрити оплату. Перевір, що гру встановлено з Play Маркету."
        }
    }

    private companion object {
        /** Ключ у налаштуваннях; для тем лишається старий, щоб не загубити вже куплене. */
        fun key(product: String) = if (product == THEMES_PRODUCT) "themes_owned" else "owned_$product"
    }
}
