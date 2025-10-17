package com.yourname.gameoptimizer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.android.billingclient.api.*
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.material.card.MaterialCardView
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.analytics.ktx.logEvent
import com.google.firebase.ktx.Firebase
import com.yourname.gameoptimizer.services.FPSOverlayService
import com.yourname.gameoptimizer.services.GamingModeService
import com.yourname.gameoptimizer.services.RamCleanerService
import com.yourname.gameoptimizer.services.ThermalMonitorService
import com.yourname.gameoptimizer.utils.Permissions

class MainActivity : AppCompatActivity(), PurchasesUpdatedListener {

    private var isFpsOverlayRunning = false
    private var isGamingModeEnabled = false
    private var isPro = false

    private lateinit var ramInfo: TextView
    private lateinit var thermalInfo: TextView
    private lateinit var goProButton: Button
    private lateinit var adView: AdView

    private var interstitialAd: InterstitialAd? = null

    private lateinit var billingClient: BillingClient
    private lateinit var firebaseAnalytics: FirebaseAnalytics

    private val thermalUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra("status", -1)
            val temperature = intent.getFloatExtra("temperature", -1f)

            if (status != -1) {
                thermalInfo.text = "Thermal Status: $status"
            } else if (temperature != -1f) {
                thermalInfo.text = "Battery Temperature: $temperature°C"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        firebaseAnalytics = Firebase.analytics

        MobileAds.initialize(this) {}

        Permissions.checkAndRequestPermissions(this)

        ramInfo = findViewById(R.id.ram_info)
        thermalInfo = findViewById(R.id.thermal_info)
        goProButton = findViewById(R.id.btn_go_pro)
        adView = findViewById(R.id.adView)

        setupBillingClient()
        checkProStatus()

        if (!isPro) {
            val adRequest = AdRequest.Builder().build()
            adView.loadAd(adRequest)
            adView.onPaidEventListener = OnPaidEventListener {
                firebaseAnalytics.logEvent(FirebaseAnalytics.Event.AD_IMPRESSION) { 
                    param(FirebaseAnalytics.Param.AD_PLATFORM, "admob")
                    param(FirebaseAnalytics.Param.AD_SOURCE, it.adSourceName)
                    param(FirebaseAnalytics.Param.AD_FORMAT, "banner")
                    param(FirebaseAnalytics.Param.AD_UNIT_NAME, adView.adUnitId)
                    param(Firebase.Param.CURRENCY, it.currencyCode)
                    param(Firebase.Param.VALUE, it.valueMicros)
                }
            }
            loadInterstitialAd()
        } else {
            adView.visibility = AdView.GONE
            goProButton.visibility = Button.GONE
        }

        findViewById<Button>(R.id.btn_ram_clean).setOnClickListener {
            showInterstitialAd()
            startService(Intent(this, RamCleanerService::class.java))
            ramInfo.text = "RAM Cleaned"
        }

        findViewById<Button>(R.id.btn_gaming_mode).setOnClickListener {
            if (isGamingModeEnabled) {
                val intent = Intent(this, GamingModeService::class.java)
                intent.action = "DISABLE_GAMING_MODE"
                startService(intent)
                (it as Button).text = "Gaming Mode"
            } else {
                val intent = Intent(this, GamingModeService::class.java)
                intent.action = "ENABLE_GAMING_MODE"
                startService(intent)
                (it as Button).text = "Disable Gaming Mode"
            }
            isGamingModeEnabled = !isGamingModeEnabled
        }

        findViewById<Button>(R.id.btn_fps_counter).setOnClickListener {
            if (isPro) {
                if (isFpsOverlayRunning) {
                    stopService(Intent(this, FPSOverlayService::class.java))
                    (it as Button).text = "FPS Overlay"
                } else {
                    if (Permissions.canDrawOverlays(this)) {
                        startService(Intent(this, FPSOverlayService::class.java))
                        (it as Button).text = "Disable FPS Overlay"
                    } else {
                        Permissions.requestOverlayPermission(this)
                    }
                }
                isFpsOverlayRunning = !isFpsOverlayRunning
            } else {
                // Show "Go Pro" message
            }
        }

        findViewById<Button>(R.id.btn_monitor_thermal).setOnClickListener {
            if (isPro) {
                startService(Intent(this, ThermalMonitorService::class.java))
            } else {
                // Show "Go Pro" message
            }
        }

        goProButton.setOnClickListener {
            launchPurchaseFlow()
        }

        registerReceiver(thermalUpdateReceiver, IntentFilter("com.yourname.gameoptimizer.THERMAL_STATUS_UPDATE"))
    }

    private fun loadInterstitialAd() {
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(this,"ca-app-pub-3940256099942544/1033173712", adRequest, object : InterstitialAdLoadCallback() {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                interstitialAd = null
            }

            override fun onAdLoaded(ad: InterstitialAd) {
                interstitialAd = ad
                interstitialAd?.onPaidEventListener = OnPaidEventListener {
                    firebaseAnalytics.logEvent(FirebaseAnalytics.Event.AD_IMPRESSION) { 
                        param(FirebaseAnalytics.Param.AD_PLATFORM, "admob")
                        param(FirebaseAnalytics.Param.AD_SOURCE, it.adSourceName)
                        param(FirebaseAnalytics.Param.AD_FORMAT, "interstitial")
                        param(FirebaseAnalytics.Param.AD_UNIT_NAME, interstitialAd!!.adUnitId)
                        param(Firebase.Param.CURRENCY, it.currencyCode)
                        param(Firebase.Param.VALUE, it.valueMicros)
                    }
                }
            }
        })
    }

    private fun showInterstitialAd() {
        if (interstitialAd != null) {
            interstitialAd?.show(this)
        }
    }

    private fun setupBillingClient() {
        billingClient = BillingClient.newBuilder(this)
            .setListener(this)
            .enablePendingPurchases()
            .build()
    }

    private fun checkProStatus() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    billingClient.queryPurchasesAsync(
                        QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
                    ) { billingResult, purchases ->
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            for (purchase in purchases) {
                                if (purchase.products.contains("pro_version") && purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                                    isPro = true
                                    adView.visibility = AdView.GONE
                                    goProButton.visibility = Button.GONE
                                }
                            }
                        }
                    }
                }
            }
            override fun onBillingServiceDisconnected() {
                // Try to restart the connection on the next request to
                // Google Play by calling the startConnection() method.
            }
        })
    }


    private fun launchPurchaseFlow() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode ==  BillingClient.BillingResponseCode.OK) {
                    val productList =
                        listOf(
                            QueryProductDetailsParams.Product.newBuilder()
                                .setProductId("pro_version")
                                .setProductType(BillingClient.ProductType.INAPP)
                                .build()
                        )
                    val params = QueryProductDetailsParams.newBuilder().setProductList(productList)

                    billingClient.queryProductDetailsAsync(params.build()) {
                            billingResult,
                            productDetailsList ->
                        // check billingResult
                        // process returned productDetailsList
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && productDetailsList.isNotEmpty()) {
                            val productDetailsParamsList =
                                listOf(
                                    BillingFlowParams.ProductDetailsParams.newBuilder()
                                        // retrieve a value for "productDetails" by calling queryProductDetailsAsync()
                                        .setProductDetails(productDetailsList[0])
                                        .build()
                                )

                            val billingFlowParams = BillingFlowParams.newBuilder()
                                .setProductDetailsParamsList(productDetailsParamsList)
                                .build()

                            // Launch the billing flow
                            val billingResult = billingClient.launchBillingFlow(this@MainActivity, billingFlowParams)

                        }
                    }
                }
            }
            override fun onBillingServiceDisconnected() {
                // Try to restart the connection on the next request to
                // Google Play by calling the startConnection() method.
            }
        })
    }


    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                if (purchase.products.contains("pro_version") && purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    isPro = true
                    adView.visibility = AdView.GONE
                    goProButton.visibility = Button.GONE

                    if (!purchase.isAcknowledged) {
                        val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(purchase.purchaseToken)
                            .build()
                        billingClient.acknowledgePurchase(acknowledgePurchaseParams) { billingResult ->
                            // Handle acknowledgment
                        }
                    }
                }
            }
        } else if (billingResult.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            // Handle an error caused by a user cancelling the purchase flow.
        } else {
            // Handle any other error codes.
        }
    }


    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(thermalUpdateReceiver)
        billingClient.endConnection()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == Permissions.OVERLAY_PERMISSION_REQUEST_CODE) {
            if (Permissions.canDrawOverlays(this)) {
                if (isPro) {
                    startService(Intent(this, FPSOverlayService::class.java))
                    findViewById<Button>(R.id.btn_fps_counter).text = "Disable FPS Overlay"
                    isFpsOverlayRunning = true
                }
            }
        }
    }
}
