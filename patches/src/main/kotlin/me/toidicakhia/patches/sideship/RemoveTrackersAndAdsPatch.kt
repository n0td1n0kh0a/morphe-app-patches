package me.toidicakhia.patches.sideship

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.*

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.matchSingle
import app.morphe.patcher.util.returnEarly
import me.toidicakhia.patches.shared.Constants.SIDESHIP_COMPATIBILITY
import me.toidicakhia.patches.util.addMetaData
import me.toidicakhia.patches.util.removePermissions
import org.w3c.dom.Element

private const val ANDROID_MANIFEST = "AndroidManifest.xml"

private val AD_SDK_COMPONENTS = setOf(
    "com.google.android.gms.ads.AdActivity",
    "com.google.android.gms.ads.MobileAdsInitProvider",
    "com.google.android.gms.ads.AdService",
    "com.google.android.gms.ads.OutOfContextTestingActivity",
    "com.google.android.gms.ads.NotificationHandlerActivity",
)

private val TELEMETRY_COMPONENTS = setOf(
    "com.google.android.gms.measurement.AppMeasurementReceiver",
    "com.google.android.gms.measurement.AppMeasurementService",
    "com.google.android.gms.measurement.AppMeasurementJobService",
    "com.google.firebase.sessions.SessionLifecycleService",
    "com.google.firebase.provider.FirebaseInitProvider",
    "com.google.android.datatransport.runtime.backends.TransportBackendDiscovery",
    "com.google.android.datatransport.runtime.scheduling.jobscheduling.JobInfoSchedulerService",
    "com.google.android.datatransport.runtime.scheduling.jobscheduling.AlarmManagerSchedulerBroadcastReceiver",
)

private val TELEMETRY_REGISTRARS = setOf(
    "com.google.firebase.components:com.google.firebase.analytics.connector.internal.AnalyticsConnectorRegistrar",
    "com.google.firebase.components:com.google.firebase.crashlytics.CrashlyticsRegistrar",
    "com.google.firebase.components:com.google.firebase.sessions.FirebaseSessionsRegistrar",
    "com.google.firebase.components:com.google.firebase.installations.FirebaseInstallationsRegistrar",
    "com.google.firebase.components:com.google.firebase.FirebaseCommonKtxRegistrar",
    "com.google.firebase.components:com.google.firebase.datatransport.TransportRegistrar",
)

private val TRACKING_PERMISSIONS = setOf(
    "com.google.android.gms.permission.AD_ID",
    "android.permission.ACCESS_ADSERVICES_AD_ID",
    "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
    "android.permission.ACCESS_ADSERVICES_TOPICS",
    "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
)

private val APPLICATION_COMPONENT_TAGS = setOf("activity", "service", "receiver", "provider")

@Suppress("unused")
val sideShipRemoveTrackersAndAdsPatch = patch(
    name = "Remove trackers and ads",
    description = "Removes Firebase Analytics, Crashlytics and sessions, Google Mobile Ads and the ad-ID, " +
        "privacy-sandbox and install-referrer permissions. Also disables all four native ad placements, the " +
        "rewarded-video helper, the app's analytics event facade and automatic SDK startup.",
    default = true,
) {
    compatibleWith(SIDESHIP_COMPATIBILITY)
    dependsOn(sideShipBypassSignatureCheckPatch)

    execute {
        document(ANDROID_MANIFEST).use { document ->
            val application = document.getElementsByTagName("application").item(0) as? Element
                ?: throw PatchException("$ANDROID_MANIFEST has no application element")
            val children = (0 until application.childNodes.length)
                .mapNotNull { application.childNodes.item(it) as? Element }
            var removed = 0
            for (child in children) {
                val name = child.getAttribute("android:name")
                if (child.tagName == "service" &&
                    name == "com.google.firebase.components.ComponentDiscoveryService"
                ) {
                    // Firebase registrar meta-data is nested in this service.
                    // ML Kit has a separate discovery service and is untouched.
                    val metadata = child.getElementsByTagName("meta-data")
                    for (index in metadata.length - 1 downTo 0) {
                        val registrar = metadata.item(index) as? Element ?: continue
                        if (registrar.getAttribute("android:name") in TELEMETRY_REGISTRARS) {
                            child.removeChild(registrar)
                            removed++
                        }
                    }
                    if (child.getElementsByTagName("meta-data").length == 0) {
                        application.removeChild(child)
                        removed++
                    }
                    continue
                }
                val shouldRemove = when {
                    child.tagName in APPLICATION_COMPONENT_TAGS && name in AD_SDK_COMPONENTS + TELEMETRY_COMPONENTS -> true
                    child.tagName == "meta-data" && name.startsWith("com.google.android.gms.ads.") -> true
                    child.tagName == "meta-data" && name in TELEMETRY_REGISTRARS -> true
                    child.tagName == "property" && name == "android.adservices.AD_SERVICES_CONFIG" -> true
                    child.tagName == "uses-library" && name == "android.ext.adservices" -> true
                    else -> false
                }
                if (shouldRemove) {
                    application.removeChild(child)
                    removed++
                }
            }
            if (removed == 0) {
                throw PatchException("Could not find the ad and tracker components in $ANDROID_MANIFEST")
            }
            document.removePermissions(TRACKING_PERMISSIONS)

            // Defence in depth for any SDK entry point not reached by the
            // bytecode patches: these flags are read before Application.onCreate.
            document.addMetaData("firebase_data_collection_default_enabled", "false")
            document.addMetaData("firebase_analytics_collection_enabled", "false")
            document.addMetaData("firebase_crashlytics_collection_enabled", "false")
            document.addMetaData("firebase_performance_collection_enabled", "false")
            document.addMetaData("google_analytics_adid_collection_enabled", "false")
            document.addMetaData("google_analytics_ssaid_collection_enabled", "false")
        }

        // Returning before this wrapper composes anything removes the ad and
        // its container from Home, Apps, Files and the install completion page.
        SideShipNativeAdSlotFingerprint.matchSingle().method.returnEarly()

        // Keep AdRepository's state empty instead of loading native ads.
        SideShipNativeAdLoadFingerprint.matchSingle().method.returnEarly()

        // The rewarded-video helper already returns null for unavailable ads.
        // Take that same path, so the existing "video unavailable" handling
        // completes without a request or a stuck loading dialog.
        SideShipRewardedAdShowFingerprint.matchSingle().method.addInstructions(
            0,
            """
            const/4 v0, 0x0
            return-object v0
            """.trimIndent(),
        )

        // Do not even start the UMP consent request. Complete its deferred
        // immediately with false, which is the stock offline-failure result.
        SideShipConsentUpdateFingerprint.matchSingle().method.addInstructions(
            0,
            """
            invoke-static {}, Lۥۖ۟ۢ;->ࡺ()Lۦۜۧۛۤ;
            move-result-object v0
            sget-object v1, Ljava/lang/Boolean;->FALSE:Ljava/lang/Boolean;
            invoke-virtual {v0, v1}, Lۥ۬ۨ۠;->ᇽ(Ljava/lang/Object;)Z
            return-object v0
            """.trimIndent(),
        )

        // The stock constructor calls FirebaseAnalytics.getInstance and starts
        // Crashlytics before Application.onCreate finishes. Keep the remaining
        // Object constructor solely to fulfil the JVM constructor contract; the
        // four reporter interface methods below are all no-ops as well.
        SideShipFirebaseReporterConstructorFingerprint.matchSingle().method.addInstructions(1, "return-void")
        SideShipCrashReportFingerprint.matchSingle().method.returnEarly()
        SideShipAnalyticsUserPropertyFingerprint.matchSingle().method.returnEarly()
        SideShipAnalyticsEventFingerprint.matchSingle().method.returnEarly()
        SideShipCrashUserIdFingerprint.matchSingle().method.returnEarly()
    }
}
