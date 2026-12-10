package app.posato.provisioning.asc

import app.posato.provisioning.core.ProvisioningJson
import app.posato.provisioning.model.BundleIdCapabilityResource
import app.posato.provisioning.model.CreateCapabilityAttributes
import app.posato.provisioning.model.CreateCapabilityData
import app.posato.provisioning.model.CreateCapabilityRelationships
import app.posato.provisioning.model.CreateCapabilityRequest
import app.posato.provisioning.model.RelationshipRef
import app.posato.provisioning.model.ToOne

/**
 * The App ID capabilities this tool reads, enables, and disables (`SYNC-028`). App Store Connect rejects `limit` on the related
 * capability list, so it is read without one.
 */
class AscCapabilities(
    executor: AscRequestExecutor
) {
    private val documents = AscDocuments(executor)

    /** The capabilities enabled on one App ID, by its App Store Connect resource identifier. */
    fun capabilities(bundleIdId: String): List<BundleIdCapabilityResource> =
        documents.related("bundleIds/$bundleIdId/bundleIdCapabilities", BundleIdCapabilityResource.serializer())

    fun enable(
        bundleIdId: String,
        capabilityType: String
    ): BundleIdCapabilityResource = documents.write(
        HttpMethod.POST,
        "bundleIdCapabilities",
        ProvisioningJson.compact.encodeToString(
            CreateCapabilityRequest.serializer(),
            CreateCapabilityRequest(
                CreateCapabilityData(
                    CreateCapabilityAttributes(capabilityType),
                    CreateCapabilityRelationships(ToOne(RelationshipRef(bundleIdId, "bundleIds"))),
                ),
            ),
        ),
        BundleIdCapabilityResource.serializer(),
    )

    /** Disables one capability by its App Store Connect resource identifier. */
    fun disable(capabilityId: String) = documents.send(HttpMethod.DELETE, "bundleIdCapabilities/$capabilityId")
}
