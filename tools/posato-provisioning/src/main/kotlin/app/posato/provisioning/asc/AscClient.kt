package app.posato.provisioning.asc

import app.posato.provisioning.core.ProvisioningJson
import app.posato.provisioning.model.AppIdentifier
import app.posato.provisioning.model.ApplePlatform
import app.posato.provisioning.model.BundleIdResource
import app.posato.provisioning.model.CertificateResource
import app.posato.provisioning.model.CreateCertificateAttributes
import app.posato.provisioning.model.CreateCertificateData
import app.posato.provisioning.model.CreateCertificateRequest
import app.posato.provisioning.model.CreateDeviceAttributes
import app.posato.provisioning.model.CreateDeviceData
import app.posato.provisioning.model.CreateDeviceRequest
import app.posato.provisioning.model.CreateProfileAttributes
import app.posato.provisioning.model.CreateProfileData
import app.posato.provisioning.model.CreateProfileRelationships
import app.posato.provisioning.model.CreateProfileRequest
import app.posato.provisioning.model.DeviceResource
import app.posato.provisioning.model.ProfileResource
import app.posato.provisioning.model.RelationshipRef
import app.posato.provisioning.model.ToMany
import app.posato.provisioning.model.ToOne
import kotlinx.serialization.KSerializer

private const val PORTAL_HINT = "Remove resources this Mac no longer needs in the developer portal, then rerun the command."

/**
 * The development-provisioning operations this tool performs, named rather than generalized.
 *
 * There is no paging. The account holds five App IDs and a handful of devices, certificates, and profiles, so a
 * second page means something unexpected: [AscDocuments.list] stops instead of following a URL the service supplied.
 */
class AscClient(
    executor: AscRequestExecutor
) {
    private val documents = AscDocuments(executor)

    fun bundleIds(): List<BundleIdResource> = list("bundleIds", emptyList(), BundleIdResource.serializer())

    /**
     * The App ID for one Posato bundle identifier.
     *
     * The match is exact and made here rather than by `filter[identifier]`, which App Store Connect treats as a
     * contains match: `app.posato.ios` would also select `app.posato.ios.activitymonitor`, and the tool would
     * cheerfully build a profile for the wrong target.
     */
    fun bundleId(
        identifier: AppIdentifier,
        known: List<BundleIdResource> = bundleIds()
    ): BundleIdResource? = known.firstOrNull { resource -> resource.attributes.identifier == identifier.bundleId }

    fun devices(): List<DeviceResource> = list("devices", emptyList(), DeviceResource.serializer())

    fun createDevice(
        name: String,
        platform: ApplePlatform,
        udid: String
    ): DeviceResource = create(
        path = "devices",
        body = ProvisioningJson.compact.encodeToString(
            CreateDeviceRequest.serializer(),
            CreateDeviceRequest(CreateDeviceData(CreateDeviceAttributes(name, platform.ascName, udid))),
        ),
        serializer = DeviceResource.serializer(),
    )

    /**
     * The account's certificates of one type: `DEVELOPMENT` by default, or `DEVELOPER_ID_APPLICATION_G2`, the Developer
     * ID Application certificates under the G2 Sub-CA that release signing uses.
     */
    fun certificates(type: String = "DEVELOPMENT"): List<CertificateResource> = list(
        "certificates",
        listOf("filter[certificateType]" to type),
        CertificateResource.serializer(),
    )

    fun createCertificate(csrContent: String): CertificateResource = create(
        path = "certificates",
        body = ProvisioningJson.compact.encodeToString(
            CreateCertificateRequest.serializer(),
            CreateCertificateRequest(CreateCertificateData(CreateCertificateAttributes(csrContent))),
        ),
        serializer = CertificateResource.serializer(),
    )

    /** `include` is what makes App Store Connect fill in the device and certificate relationships a profile carries. */
    fun profiles(): List<ProfileResource> = list(
        "profiles",
        listOf("include" to "bundleId,certificates,devices"),
        ProfileResource.serializer(),
    )

    fun createProfile(
        name: String,
        profileType: String,
        bundleIdId: String,
        certificateIds: List<String>,
        deviceIds: List<String>,
    ): ProfileResource = create(
        path = "profiles",
        body = ProvisioningJson.compact.encodeToString(
            CreateProfileRequest.serializer(),
            CreateProfileRequest(
                CreateProfileData(
                    CreateProfileAttributes(name, profileType),
                    CreateProfileRelationships(
                        bundleId = ToOne(RelationshipRef(bundleIdId, "bundleIds")),
                        certificates = ToMany(certificateIds.map { id -> RelationshipRef(id, "certificates") }),
                        devices = ToMany(deviceIds.map { id -> RelationshipRef(id, "devices") }),
                    ),
                ),
            ),
        ),
        serializer = ProfileResource.serializer(),
    )

    fun deleteProfile(id: String) {
        documents.send(HttpMethod.DELETE, "profiles/$id")
    }

    private fun <T> list(
        path: String,
        query: List<Pair<String, String>>,
        serializer: KSerializer<T>,
    ): List<T> = documents.list(path, query, serializer, PORTAL_HINT)

    private fun <T> create(
        path: String,
        body: String,
        serializer: KSerializer<T>,
    ): T = documents.write(HttpMethod.POST, path, body, serializer)
}
