package app.posato.provisioning.cli

import app.posato.provisioning.core.ErrorCode
import app.posato.provisioning.core.ProvisioningException
import app.posato.provisioning.model.AppIdentifier
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.types.choice
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class CapabilitiesCommand : CliktCommand(name = "capabilities") {
    override fun help(context: Context): String = "Enable or disable the App ID capabilities the Posato targets need."

    override fun run() = Unit
}

/**
 * Enables one capability on one Posato App ID when it is not enabled yet.
 *
 * Only Push Notifications is offered: it is the one capability a Posato task has needed since the App IDs were
 * registered (`SYNC-028`). An iCloud container cannot be associated through the App Store Connect API, so that
 * stays a portal step for the maintainer. Changing a capability invalidates every profile of the App ID (`observed`
 * 2026-12-10), the Developer ID profile included: issue them again with `profiles ensure` and `profiles developer-id`
 * (Xcode's automatic signing reissues the iOS ones).
 */
class CapabilitiesEnsureCommand :
    ProvisioningCommand(
        "ensure",
        "Ensures one capability is enabled on one Posato App ID.",
    ) {
    private val appId by argument("app-id", help = "One of the Posato App IDs.")
    private val capability by argument("capability", help = "The capability to enable: push.").choice(CAPABILITIES)

    override fun execute(session: Session): JsonElement {
        val identifier = AppIdentifier.of(appId)
        val bundleId = bundleIdOf(session, identifier)
        val capabilities = session.ascCapabilities()
        val enabled = capabilities.capabilities(bundleId).any { resource -> resource.attributes.capabilityType == capability }
        if (!enabled) capabilities.enable(bundleId, capability)
        return result(identifier, capability, changed = !enabled)
    }
}

/**
 * Disables one capability on one Posato App ID when it is enabled, such as Push Notifications on the Mac sync App ID
 * once nothing on the Mac registers for push (`SYNC-028`). Its profiles must be issued again afterwards, as after
 * [CapabilitiesEnsureCommand].
 */
class CapabilitiesDisableCommand :
    ProvisioningCommand(
        "disable",
        "Ensures one capability is disabled on one Posato App ID.",
    ) {
    private val appId by argument("app-id", help = "One of the Posato App IDs.")
    private val capability by argument("capability", help = "The capability to disable: push.").choice(CAPABILITIES)

    override fun execute(session: Session): JsonElement {
        val identifier = AppIdentifier.of(appId)
        val bundleId = bundleIdOf(session, identifier)
        val capabilities = session.ascCapabilities()
        val enabled = capabilities.capabilities(bundleId).filter { resource -> resource.attributes.capabilityType == capability }
        enabled.forEach { resource -> capabilities.disable(resource.id) }
        return result(identifier, capability, changed = enabled.isNotEmpty())
    }
}

private val CAPABILITIES = mapOf("push" to "PUSH_NOTIFICATIONS")

private fun bundleIdOf(
    session: Session,
    identifier: AppIdentifier,
): String = session.ascClient().bundleId(identifier)?.id ?: throw ProvisioningException(
    ErrorCode.BUNDLE_ID_MISSING,
    "The account has no App ID for ${identifier.bundleId}.",
    "Register it in the developer portal, as APPLE-001 did for the other Posato App IDs.",
)

private fun result(
    identifier: AppIdentifier,
    capability: String,
    changed: Boolean,
): JsonElement = buildJsonObject {
    put("appId", identifier.bundleId)
    put("capability", capability)
    put("changed", changed)
}
