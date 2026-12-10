package net.ramadas.caldash.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.ramadas.caldash.BuildConfig

/**
 * Play Billing for the one-time "Caldash PRO" unlock.
 * [onOwnershipChanged] persists the result so PRO keeps working offline.
 */
class BillingManager(
    context: Context,
    private val scope: CoroutineScope,
    private val onOwnershipChanged: suspend (Boolean) -> Unit,
) : PurchasesUpdatedListener {

    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price.asStateFlow()

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    private var productDetails: ProductDetails? = null

    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        if (client.isReady) {
            scope.launch { refresh() }
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                _available.value = result.responseCode == BillingClient.BillingResponseCode.OK
                if (_available.value) scope.launch { refresh() }
            }

            override fun onBillingServiceDisconnected() {
                _available.value = false
            }
        })
    }

    suspend fun refresh() {
        val details = client.queryProductDetails(
            QueryProductDetailsParams.newBuilder().setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(BuildConfig.PRO_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build(),
                ),
            ).build(),
        )
        productDetails = details.productDetailsList?.firstOrNull()
        _price.value = productDetails?.oneTimePurchaseOfferDetails?.formattedPrice

        val purchases = client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        )
        if (purchases.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            handlePurchases(purchases.purchasesList, authoritative = true)
        }
    }

    fun launchPurchase(activity: Activity): Boolean {
        val details = productDetails ?: return false
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build()),
        ).build()
        return client.launchBillingFlow(activity, params).responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            scope.launch { handlePurchases(purchases, authoritative = false) }
        } else if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            scope.launch { refresh() }
        }
    }

    private suspend fun handlePurchases(purchases: List<Purchase>, authoritative: Boolean) {
        val pro = purchases.filter { purchase -> purchase.productsList.any { it.productId == BuildConfig.PRO_PRODUCT_ID } }
        val owned = pro.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        pro.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }.forEach {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(it.purchaseToken).build())
        }
        // A query result is authoritative (handles refunds); a purchase callback only ever grants.
        if (authoritative || owned) onOwnershipChanged(owned)
    }
}
