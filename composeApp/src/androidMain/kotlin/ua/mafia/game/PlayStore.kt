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
 * Покупка набору платних тем через Google Play Billing.
 * Промокоди Google теж приходять сюди як звичайні покупки: при поверненні в застосунок [refresh] їх підхоплює.
 * Куплене запам'ятовується локально, щоб теми були відкриті й без зв'язку з Play.
 */
class PlayStore(private val app: Application, private val prefs: android.content.SharedPreferences) : Store {
    private val _state = MutableStateFlow(StoreState(owned = prefs.getBoolean(KEY, false)))
    override val state: StateFlow<StoreState> = _state

    /** Поточна активність — потрібна, щоб показати вікно оплати. */
    var activity: WeakReference<Activity>? = null
    private var details: ProductDetails? = null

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
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(THEMES_PRODUCT).setProductType(BillingClient.ProductType.INAPP).build()
        )).build()
        client.queryProductDetailsAsync(params) { result, found ->
            val d = found.productDetailsList.firstOrNull()
            if (result.responseCode == BillingClient.BillingResponseCode.OK && d != null) {
                details = d
                _state.value = _state.value.copy(ready = true, price = d.oneTimePurchaseOfferDetails?.formattedPrice)
            }
        }
    }

    override fun refresh() {
        if (!client.isReady) return
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(list, full = true)
        }
    }

    /** [full] — це повний список покупок: якщо набору в ньому немає (повернення коштів), теми знову закриваються. */
    private fun handle(purchases: List<Purchase>, full: Boolean = false) {
        val mine = purchases.filter { THEMES_PRODUCT in it.products }
        val bought = mine.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        mine.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }.forEach { p ->
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
        }
        if (bought || full) {
            prefs.edit().putBoolean(KEY, bought).apply()
            _state.value = _state.value.copy(owned = bought)
        }
    }

    override fun buy(): String? {
        val d = details ?: return "Google Play ще не відповів. Спробуй за кілька секунд."
        val act = activity?.get() ?: return "Не вдалося відкрити оплату."
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()
        )).build()
        val r = client.launchBillingFlow(act, params)
        return when (r.responseCode) {
            BillingClient.BillingResponseCode.OK, BillingClient.BillingResponseCode.USER_CANCELED -> null
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> { refresh(); "Теми вже куплено — відкриваю." }
            else -> "Google Play не зміг відкрити оплату. Перевір, що гру встановлено з Play Маркету."
        }
    }

    private companion object { const val KEY = "themes_owned" }
}
