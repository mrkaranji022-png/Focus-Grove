package com.focusgrove.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;

/**
 * Google AdMob (v43). Ads are shown ONLY to free users; Premium
 * users never initialise the SDK and never see an ad.
 *
 * Placement is deliberately gentle: a small banner at the bottom
 * of Home/You only (never during a focus session, full-screen
 * timer or block screen), and an interstitial at most once every
 * 30 minutes after a completed session. Every failure path is
 * silent: offline / no-fill collapses the banner and the app
 * behaves exactly as before.
 */
final class Ads {
    static final String BANNER_UNIT =
            "ca-app-pub-5066980538991472/7921284519";
    static final String INTERSTITIAL_UNIT =
            "ca-app-pub-5066980538991472/3790467816";
    private static final long INTERSTITIAL_GAP_MS = 30L * 60L * 1000L;

    private static boolean initialised = false;
    private static InterstitialAd interstitial = null;
    private static boolean interstitialLoading = false;

    private Ads() { }

    static boolean adsAllowed(SharedPreferences prefs) {
        return !Premium.isUnlocked(prefs);
    }

    /** Initialise once, free users only. Safe to call repeatedly. */
    static void init(Context ctx, SharedPreferences prefs) {
        if (initialised || !adsAllowed(prefs)) return;
        initialised = true;
        try {
            MobileAds.initialize(ctx.getApplicationContext(),
                    status -> preloadInterstitial(ctx, prefs));
        } catch (Throwable ignored) {
            // Ads must never break the app.
        }
    }

    /**
     * Create the banner inside {@code container}. The container
     * stays GONE until an ad actually loads, and collapses again
     * on failure, so there is never an empty gap. Returns the
     * AdView (for pause/resume/destroy) or null for Premium.
     */
    static AdView attachBanner(Activity activity,
                               FrameLayout container,
                               SharedPreferences prefs,
                               Runnable onLoaded) {
        if (!adsAllowed(prefs)) {
            container.setVisibility(View.GONE);
            return null;
        }
        init(activity, prefs);
        try {
            AdView ad = new AdView(activity);
            ad.setAdUnitId(BANNER_UNIT);
            ad.setAdSize(AdSize.BANNER);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER;
            container.addView(ad, lp);
            container.setVisibility(View.GONE);
            ad.setAdListener(new AdListener() {
                @Override public void onAdLoaded() {
                    // Caller decides visibility (Home/You tab only).
                    if (onLoaded != null) onLoaded.run();
                }
                @Override public void onAdFailedToLoad(LoadAdError e) {
                    container.setVisibility(View.GONE);
                }
            });
            ad.loadAd(new AdRequest.Builder().build());
            return ad;
        } catch (Throwable ignored) {
            container.setVisibility(View.GONE);
            return null;
        }
    }

    private static void preloadInterstitial(Context ctx,
                                            SharedPreferences prefs) {
        if (interstitial != null || interstitialLoading
                || !adsAllowed(prefs)) return;
        interstitialLoading = true;
        try {
            InterstitialAd.load(ctx, INTERSTITIAL_UNIT,
                    new AdRequest.Builder().build(),
                    new InterstitialAdLoadCallback() {
                        @Override public void onAdLoaded(
                                InterstitialAd ad) {
                            interstitial = ad;
                            interstitialLoading = false;
                        }
                        @Override public void onAdFailedToLoad(
                                LoadAdError e) {
                            interstitial = null;
                            interstitialLoading = false;
                        }
                    });
        } catch (Throwable ignored) {
            interstitialLoading = false;
        }
    }

    /**
     * Show the interstitial after a completed session, at most
     * once every 30 minutes, free users only. No ad ready (or
     * Premium, or too soon) simply does nothing.
     */
    static void maybeShowInterstitial(Activity activity,
                                      SharedPreferences prefs) {
        if (!adsAllowed(prefs) || activity.isFinishing()) return;
        long now = System.currentTimeMillis();
        long last = prefs.getLong("lastInterstitialMs", 0L);
        if (now - last < INTERSTITIAL_GAP_MS) return;
        InterstitialAd ad = interstitial;
        if (ad == null) {
            preloadInterstitial(activity, prefs);
            return;
        }
        interstitial = null;
        prefs.edit().putLong("lastInterstitialMs", now).apply();
        try {
            ad.setFullScreenContentCallback(
                    new FullScreenContentCallback() {
                        @Override public void onAdDismissedFullScreenContent() {
                            preloadInterstitial(activity, prefs);
                        }
                        @Override public void onAdFailedToShowFullScreenContent(
                                com.google.android.gms.ads.AdError e) {
                            preloadInterstitial(activity, prefs);
                        }
                    });
            ad.show(activity);
        } catch (Throwable ignored) {
            preloadInterstitial(activity, prefs);
        }
    }
}
