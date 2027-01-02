package me.toidicakhia.patches.sideship

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.*

import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction

/**
 * SideShip merges most application and dependency classes into obfuscated,
 * single-letter class names. Descriptors below are deliberately pinned to the
 * APKS 1.1.0 build 60 declared in SIDESHIP_COMPATIBILITY.
 */

/** Native ad loader in the app's AdRepository (JADX C7809.m14234). */
internal val SideShipNativeAdLoadFingerprint = Fingerprint(
    returnType = "V",
    strings = listOf("SharedFlow never completes, this call should never return."),
)

/** Compose wrapper that adds a native ad slot to a screen (C5878.m10924). */
internal val SideShipNativeAdSlotFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06e7\u06df\u06db\u06e4;",
    name = "\u0876",
    isStatic = true,
    returnType = "V",
)

/** The rewarded-video fallback for temporary Pro (C5450.m10292). */
internal val SideShipRewardedAdShowFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06e4\u06e2\u06dc;",
    name = "\u0876",
    returnType = "Ljava/lang/Object;",
    strings = listOf("ca-app-pub-7290612362512569/5340008775"),
)

/** UMP consent update, used as a prerequisite before requesting an ad. */
internal val SideShipConsentUpdateFingerprint = Fingerprint(
    definingClass = "L\u06e6\u06e0\u06d7\u06eb;",
    name = "\u087a",
    isStatic = true,
    returnType = "L\u06e5\u06d8\u06da\u06d8\u06e4;",
)

/** The Application installs this reporter at startup (C1797 constructor). */
internal val SideShipFirebaseReporterConstructorFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06d9\u06df\u06d6;",
    name = "<init>",
    parameters = listOf("Lcom/evozi/sideship/App;"),
    returnType = "V",
    accessFlags = listOf(
        com.android.tools.smali.dexlib2.AccessFlags.PUBLIC,
        com.android.tools.smali.dexlib2.AccessFlags.CONSTRUCTOR,
    ),
    strings = listOf("FirebaseCrashlytics component is not present."),
)

/** InterfaceC11364.mo1782: report an exception to Crashlytics. */
internal val SideShipCrashReportFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06d9\u06df\u06d6;",
    name = "\u0866",
    parameters = listOf("Ljava/lang/Throwable;"),
    returnType = "V",
)

/** InterfaceC11364.mo1789: analytics user property plus Crashlytics key. */
internal val SideShipAnalyticsUserPropertyFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06d9\u06df\u06d6;",
    name = "\u0875",
    parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;"),
    returnType = "V",
)

/** InterfaceC11364.mo1791: Firebase Analytics event. */
internal val SideShipAnalyticsEventFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06d9\u06df\u06d6;",
    name = "\u087a",
    parameters = listOf("Ljava/lang/String;", "Ljava/util/Map;"),
    returnType = "V",
)

/** InterfaceC11364.mo1792: Crashlytics user id. */
internal val SideShipCrashUserIdFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06d9\u06df\u06d6;",
    name = "\u087b",
    parameters = listOf("Ljava/lang/String;"),
    returnType = "V",
)

/** Settings Pro card composable, identified by the pro_card_title @string id. */
internal val SideShipProCardFingerprint = Fingerprint(
    returnType = "V",
    custom = { method, _ ->
        method.implementation?.instructions?.any { instruction ->
            (instruction as? WideLiteralInstruction)?.wideLiteral == 0x7f100635L
        } == true
    },
)

/** BillingRepository checks whether Google Play is present (C3304.m7211). */
internal val SideShipBillingAvailabilityFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06dc\u06e6\u06e4;",
    name = "\u0866",
    parameters = emptyList(),
    returnType = "Z",
)

/** BillingRepository starts the BillingClient connection (C3304.m7215). */
internal val SideShipBillingConnectFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06dc\u06e6\u06e4;",
    name = "\u0881",
    parameters = emptyList(),
    returnType = "V",
)

/** BillingRepository lazily constructs BillingClient (C3304.m7219). */
internal val SideShipBillingClientFingerprint = Fingerprint(
    definingClass = "L\u06e5\u06dc\u06e6\u06e4;",
    name = "\u08c3",
    parameters = emptyList(),
    returnType = "L\u06e5\u06eb\u06e7\u06e4;",
)
