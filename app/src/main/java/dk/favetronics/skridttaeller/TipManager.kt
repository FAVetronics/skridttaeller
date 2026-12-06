package dk.favetronics.skridttaeller

import android.app.Activity
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * "Giv en kop kaffe" via Google Play.
 *
 * Produkterne oprettes i Play Console som engangsprodukter (in-app) med disse id'er.
 * De forbruges straks efter køb, så man kan give kaffe flere gange. Købet låser intet op i appen.
 * Virker kun, når appen er installeret fra Play Butik; ellers vises ingen Google-knapper.
 */
class TipManager(
    private val activity: Activity,
    private val onProducts: (List<ProductDetails>) -> Unit,
    private val onMessage: (String) -> Unit,
) {

    private val client: BillingClient = BillingClient.newBuilder(activity)
        .setListener { result, purchases -> onPurchasesUpdated(result, purchases) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    fun connect() {
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.i(TAG, "Google Play-betaling ikke tilgængelig: ${result.debugMessage}")
                    return
                }
                consumeLeftovers()
                queryProducts()
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    fun disconnect() {
        client.endConnection()
    }

    fun buy(product: ProductDetails) {
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build())
            )
            .build()
        client.launchBillingFlow(activity, params)
    }

    private fun queryProducts() {
        val products = PRODUCT_IDS.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()
        client.queryProductDetailsAsync(params) { result, details ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            val sorted = details.productDetailsList.sortedBy {
                it.oneTimePurchaseOfferDetails?.priceAmountMicros ?: Long.MAX_VALUE
            }
            activity.runOnUiThread { onProducts(sorted) }
        }
    }

    private fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { handle(it) }
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            else -> message(activity.getString(R.string.purchase_failed))
        }
    }

    private fun handle(purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> consume(purchase, thank = true)
            Purchase.PurchaseState.PENDING -> message(activity.getString(R.string.purchase_pending))
            else -> Unit
        }
    }

    /** Forbruger gamle køb, der ikke blev afsluttet (fx hvis appen lukkede midt i et køb). */
    private fun consumeLeftovers() {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .forEach { consume(it, thank = false) }
        }
    }

    private fun consume(purchase: Purchase, thank: Boolean) {
        val params = ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        client.consumeAsync(params) { result, _ ->
            if (thank && result.responseCode == BillingClient.BillingResponseCode.OK) {
                message(activity.getString(R.string.purchase_thanks))
            }
        }
    }

    private fun message(text: String) = activity.runOnUiThread { onMessage(text) }

    companion object {
        private const val TAG = "TipManager"

        /** Opret disse i Play Console › Monetize › In-app products. */
        val PRODUCT_IDS = listOf("kaffe_lille", "kaffe_mellem", "kaffe_stor")
    }
}
