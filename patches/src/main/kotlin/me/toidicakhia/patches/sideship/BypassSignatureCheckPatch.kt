package me.toidicakhia.patches.sideship

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.patch.*

import app.morphe.patcher.util.matchSingle
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import me.toidicakhia.patches.shared.Constants.SIDESHIP_COMPATIBILITY

private const val ORIGINAL_SIGNER_CERTIFICATE_BASE64 =
    "MIIFBTCCAu2gAwIBAgIIGlenw2k5ocUwDQYJKoZIhvcNAQELBQAwMDEOMAwGA1UEChMFRXZvemkxDjAMBgNVBAsTBUV2b3ppMQ4wDAYDVQQDEwVFdm96aTAgFw0yNjEyMTMwNjUyNDFaGA8yMDc2MTEzMDA2NTI0MVowMDEOMAwGA1UEChMFRXZvemkxDjAMBgNVBAsTBUV2b3ppMQ4wDAYDVQQDEwVFdm96aTCCAiIwDQYJKoZIhvcNAQEBBQADggIPADCCAgoCggIBAKxlub2TdO1JlJTIqMzw6neMGUbTNLBtcGBiEGdCVVjoibtkR36RXPVkA4ZpQ9Z1kif1cE1ZxIKsm8xeIW/eF3omqH7gJWQPsvAP0DmnzBH93/VzDUmn/KUPSckyqG88f/UmylQRnbC9b1WFeuUyX8tR1jUcxcphp+OAEPVwdxLVjqlqyIA5+UqqgvOaptb27glhT9CZ7n+zENJS+e102u7AKtjY5/02mN7Z0MiWMT/VlWBC0j4HOYyPznOMyXnPRSmpxTbmDSeR/EIhe+MCpvgJLRyyqqNOWEFlXdorPuK4+wXAzuoyVb8bRAk07gCdyrXlLxWTfuC/erCVXmH6IQ9IZRRy2P2ZkbotxijYhJwKADUXV+THQKISflfvULPzGHF8DAb/Nt0ZvCnD9+nyBd3HjZsAKSopzriCK8j99NlYElv6hdKyy5wOnmevR9aKVPc5uZ/cDA+O5nXgRKJWTKiQns0btT6DBaKku79f4t788W1glYiwdMZsH3G+gM4lR9gO/I2Uvhqqsdkn1r39QUg4okQFQhPh4EWNc9ki4KnNg9+d18aOvgD0Yw2gB5kQ8ecBOed2SNdPM2CCEz4ZG/EYt9J8YB1VEAUtlwuu2r7aBGQHdoDGzsu2RqlUdYm4/OSBWC4Fg0/+gAtqgAaxk7STGCmQpyNq9gzh+NkooZvtAgMBAAGjITAfMB0GA1UdDgQWBBTaI+uycTJbQkzg+8fEv8OsArhzlTANBgkqhkiG9w0BAQsFAAOCAgEAJoJi/P8FiDL3CxAAB1byrCG8eAXYbEdl1fHkJDv3u0bv3gdYv24dsMyKoWSuMibjb4K0MNusUAT7ZTXlB47g3n9NZDdNLnUXukVdPS4p2QNcyEwjVCr5BSl/XKbnNDVY4mcO1IXQSTd7NSSW8WfLrux3YWLEpJf41gAaw0M4lRgXQbdzD19Q8+bu409W7kAfVpKRtSAooB0d8qQ8AIl74ka+iN1zTZFXZv3aWSjWrOfZEkNx/+5AbiAhnDWlar1y49U6hBpLWfaZnHFwmGxciiNmqc/yGzDHGLx/X+kZCeA6mvy5l51B3csdmYp4A54/Eu8hErWuJGtH3EYp+P2NaNez67XALgsK4r/BD16G5luU816mwNbSU59XbOwGvLD0J3PQml17g406hFv5b8MbbjkWnSNq3aPTI8UemFBz5fHVBiIom0aWlabkCyeyeCqkqQcQeDHG122dJIYtRXGZNjhHqRx06jV/1hxQ/ghdVHx6DXnkLsLpa4aWjuEWP5PcLph5w3c5tfANRo7NZpmskZnmy6uoeel8vxd7zoiHesriI9xjcpsTAO4niXJJ13uX8v7L7ZUDVbxaa+5nfqHYiIUaf1cRSeS2di5wtZOXXr7Sln6SZoekH5I1PkasL5Ix7NTTHvewzaQS4zJ7zLPm2UzoDy9FSQXQXFhcVSgtAQg="

private val SideShipNativeInitFingerprint = Fingerprint(
    definingClass = "Lcom/evozi/sideship/App;",
    name = "onCreate",
    parameters = emptyList(),
    returnType = "V",
    custom = { method, _ ->
        method.implementation?.instructions?.any { instruction ->
            ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.let { reference ->
                reference.definingClass == "Lcom/evozi/sideship/shared/engine/Engine;" &&
                    reference.name == "nInit"
            } == true
        } == true
    },
)

@Suppress("unused")
val sideShipBypassSignatureCheckPatch = patch(
    name = "Bypass signature check",
    description = "Lets re-signed SideShip packages start by supplying the stock build's public signing " +
        "certificate to the native engine's initialization check. APK scanning and installed-app signature " +
        "details still use the real package certificates.",
    default = true,
) {
    compatibleWith(SIDESHIP_COMPATIBILITY)

    execute {
        val initCall = SideShipNativeInitFingerprint.matchSingle()
        val method = initCall.method
        val initIndex = method.indexOfFirstInstructionOrThrow {
            ((this as? ReferenceInstruction)?.reference as? MethodReference)?.let { reference ->
                reference.definingClass == "Lcom/evozi/sideship/shared/engine/Engine;" &&
                    reference.name == "nInit"
            } == true
        }

        // The original v1 array is built just above this call. Preserve it while
        // replacing its current-signer entry with the original certificate and
        // pass the same null sourceDir and zero flags as the stock invocation.
        method.replaceInstructions(
            initIndex,
            """
            const-string v1, "$ORIGINAL_SIGNER_CERTIFICATE_BASE64"
            const/4 v7, 0x0
            invoke-static {v1, v7}, Landroid/util/Base64;->decode(Ljava/lang/String;I)[B
            move-result-object v1
            filled-new-array {v1}, [[B
            move-result-object v1
            invoke-static {v6, v1, v5}, Lcom/evozi/sideship/shared/engine/Engine;->nInit(Ljava/lang/String;[[BI)I
            """.trimIndent(),
        )
    }
}
