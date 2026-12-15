package com.rorn.editorpro.ui.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

/** Google Mobile Ads setup for development. Replace the test unit here before production release. */
object GoogleAdsManager {
    private const val TEST_REWARDED_VIDEO_ID = "ca-app-pub-3940256099942544/5224354917"
    private val lock = Any()
    @Volatile private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            MobileAds.initialize(context.applicationContext) {}
            initialized = true
        }
    }

    fun showRewardedVideo(context: Context, onResult: (Boolean, String?) -> Unit) {
        val activity = context.findActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onResult(false, "A foreground activity is required to show the video ad.")
            return
        }

        initialize(context)
        RewardedAd.load(
            context.applicationContext,
            TEST_REWARDED_VIDEO_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    onResult(false, "The test video ad is unavailable: ${error.message}")
                }

                override fun onAdLoaded(ad: RewardedAd) {
                    if (activity.isFinishing || activity.isDestroyed) {
                        onResult(false, "The editor closed before the video ad was ready.")
                        return
                    }
                    var rewarded = false
                    var completed = false
                    fun finish(success: Boolean, message: String?) {
                        if (!completed) {
                            completed = true
                            onResult(success, message)
                        }
                    }

                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() {
                            finish(rewarded, if (rewarded) null else "Watch the full video to unlock this watermark option.")
                        }

                        override fun onAdFailedToShowFullScreenContent(error: AdError) {
                            finish(false, "The video ad could not be shown: ${error.message}")
                        }
                    }
                    ad.show(activity) { rewarded = true }
                }
            },
        )
    }

    private fun Context.findActivity(): Activity? {
        var current: Context = this
        while (true) {
            if (current is Activity) return current
            val wrapper = current as? ContextWrapper ?: return null
            if (wrapper.baseContext === current) return null
            current = wrapper.baseContext
        }
    }
}
