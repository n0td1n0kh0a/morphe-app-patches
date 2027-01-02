package me.toidicakhia.patches.sideship

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.*

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.matchSingle
import app.morphe.patcher.util.returnEarly
import me.toidicakhia.patches.shared.Constants.SIDESHIP_COMPATIBILITY
import me.toidicakhia.patches.util.removePermissions
import org.w3c.dom.Element

private const val ANDROID_MANIFEST = "AndroidManifest.xml"

private val BILLING_COMPONENTS = setOf(
    "com.android.billingclient.api.ProxyBillingActivity",
    "com.android.billingclient.api.ProxyBillingActivityV2",
    "com.google.android.play.core.hsdp.service.HsdpShimActivity",
)

private val BILLING_QUERY_ACTIONS = setOf(
    "com.android.vending.billing.InAppBillingService.BIND",
    "com.google.android.apps.play.billingtestcompanion.BillingOverrideService.BIND",
)

@Suppress("unused")
val sideShipRemoveBillingPatch = patch(
    name = "Remove billing",
    description = "Removes Google Play Billing, its proxy activities and the Pro purchase entry in Settings. " +
        "Prevents BillingClient from being constructed or connected and leaves purchases unavailable; this " +
        "does not unlock or grant paid features.",
    default = true,
) {
    compatibleWith(SIDESHIP_COMPATIBILITY)
    dependsOn(sideShipBypassSignatureCheckPatch)

    execute {
        document(ANDROID_MANIFEST).use { document ->
            document.removePermissions(setOf("com.android.vending.BILLING"))

            val application = document.getElementsByTagName("application").item(0) as? Element
                ?: throw PatchException("$ANDROID_MANIFEST has no application element")
            val children = (0 until application.childNodes.length)
                .mapNotNull { application.childNodes.item(it) as? Element }
            var removed = 0
            for (child in children) {
                val name = child.getAttribute("android:name")
                val shouldRemove = when {
                    child.tagName == "activity" && name in BILLING_COMPONENTS -> true
                    child.tagName == "meta-data" && name == "com.google.android.play.billingclient.version" -> true
                    else -> false
                }
                if (shouldRemove) {
                    application.removeChild(child)
                    removed++
                }
            }

            // Remove the two Play Billing service declarations from <queries>.
            // Other package and intent queries are app functionality and stay.
            val intents = document.getElementsByTagName("intent")
            for (index in intents.length - 1 downTo 0) {
                val intent = intents.item(index) as? Element ?: continue
                val actions = intent.getElementsByTagName("action")
                val remove = (0 until actions.length).any { actionIndex ->
                    (actions.item(actionIndex) as? Element)?.getAttribute("android:name") in BILLING_QUERY_ACTIONS
                }
                if (remove) {
                    intent.parentNode.removeChild(intent)
                    removed++
                }
            }
            if (removed == 0) {
                throw PatchException("Could not find the billing integration in $ANDROID_MANIFEST")
            }
        }

        // Remove the subscription entry from Settings. The card's composable
        // owns the entire row, so nothing is rendered where it used to sit.
        SideShipProCardFingerprint.matchSingle().method.returnEarly()

        // Availability is consulted before UI purchase flows. Returning false
        // makes those flows use their existing unavailable/no-service path.
        SideShipBillingAvailabilityFingerprint.matchSingle().method.returnEarly(false)

        // Guard direct callers too: BillingClient itself cannot be created.
        // Keep the stock connection method, whose unavailable branch publishes
        // Unavailable so the Pro screen does not remain stuck in Loading.
        SideShipBillingClientFingerprint.matchSingle().method.addInstructions(
            0,
            """
            const/4 v0, 0x0
            return-object v0
            """.trimIndent(),
        )
    }
}
