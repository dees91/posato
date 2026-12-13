package app.posato.feature.targets.ui

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import app.posato.feature.targets.data.LocalApplicationMapping
import app.posato.feature.targets.data.LocalApplicationMappingId
import app.posato.feature.targets.data.LocalApplicationMappingsAccess
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

internal class TargetsScreenPreviewDataProvider : PreviewParameterProvider<TargetsScreenPreviewDataProvider.TargetsPreviewState> {
    private val domains = persistentListOf("example.com", "news.example")
    private val mappings = persistentListOf(
        checkNotNull(
            LocalApplicationMapping.restore(
                checkNotNull(LocalApplicationMappingId.restore("01".repeat(32))),
                "Browser",
            ),
        ),
    )
    private val opaqueMappings = persistentListOf(
        LocalApplicationMapping.restoreOpaque(
            checkNotNull(LocalApplicationMappingId.restore("02".repeat(32))),
        ),
        LocalApplicationMapping.restoreOpaque(
            checkNotNull(LocalApplicationMappingId.restore("03".repeat(32))),
        ),
    )

    override val values: Sequence<TargetsPreviewState> = sequenceOf(
        TargetsPreviewState("Loading", TargetsUiState()),
        TargetsPreviewState(
            "Unable to load",
            TargetsUiState(operationFailure = TargetsOperationFailure.LOAD_FAILED, isLoading = false),
        ),
        TargetsPreviewState("Empty", TargetsUiState(isLoading = false, hasLoaded = true)),
        TargetsPreviewState(
            "Application mappings loading",
            TargetsUiState(
                applicationPolicyName = "Social feeds",
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Application mapping required",
            TargetsUiState(
                domains = domains,
                applicationPolicyName = "Social feeds",
                isApplicationMappingLoading = false,
                hasLoadedApplicationMappings = true,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Available application picker",
            mappingState(applicationPolicyName = "Social feeds"),
        ),
        TargetsPreviewState(
            "Mapped iOS applications",
            mappingState(applicationPolicyName = "Social feeds", applicationMappings = opaqueMappings),
        ),
        TargetsPreviewState(
            "Authorization required with retained mapping",
            mappingState(
                applicationPolicyName = "Social feeds",
                applicationMappings = mappings,
                access = LocalApplicationMappingsAccess.AUTHORIZATION_REQUIRED,
            ),
        ),
        TargetsPreviewState(
            "Authorization denied with retained mapping",
            mappingState(
                applicationPolicyName = "Social feeds",
                applicationMappings = mappings,
                access = LocalApplicationMappingsAccess.AUTHORIZATION_DENIED,
            ),
        ),
        TargetsPreviewState(
            "Authorization restricted with retained mapping",
            mappingState(
                applicationPolicyName = "Social feeds",
                applicationMappings = mappings,
                access = LocalApplicationMappingsAccess.RESTRICTED,
            ),
        ),
        TargetsPreviewState(
            "Application selection unavailable with retained mapping",
            mappingState(
                applicationPolicyName = "Social feeds",
                applicationMappings = mappings,
                isAvailable = false,
            ),
        ),
        TargetsPreviewState(
            "Choosing applications",
            mappingState(
                applicationPolicyName = "Social feeds",
                applicationMappingMutation = ApplicationMappingMutation.CHOOSE,
            ),
        ),
        TargetsPreviewState(
            "Removing application",
            mappingState(
                applicationPolicyName = "Social feeds",
                applicationMappings = mappings,
                applicationMappingMutation = ApplicationMappingMutation.REMOVE,
            ),
        ),
        TargetsPreviewState(
            "Retained application mapping",
            mappingState(applicationMappings = mappings),
        ),
        TargetsPreviewState(
            "Corrupted application mappings",
            mappingState(applicationPolicyName = "Social feeds", applicationMappingFailure = ApplicationMappingFailure.CORRUPTED_MAPPINGS),
        ),
        TargetsPreviewState(
            "Corrupted application mappings clear failed",
            mappingState(
                applicationPolicyName = "Social feeds",
                applicationMappingFailure = ApplicationMappingFailure.CORRUPTED_CLEAR_FAILED,
            ),
        ),
        TargetsPreviewState(
            "Application mapping load failure",
            mappingState(applicationPolicyName = "Social feeds", applicationMappingFailure = ApplicationMappingFailure.LOAD_FAILED),
        ),
        TargetsPreviewState(
            "Editing application group",
            TargetsUiState(
                domains = domains,
                applicationPolicyName = "Social feeds",
                isEditingApplicationPolicy = true,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Application validation",
            TargetsUiState(
                applicationPolicyInputFailure = ApplicationPolicyEntryFailure.EMPTY,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Editing website",
            TargetsUiState(
                domains = domains,
                editingDomain = "example.com",
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Websites with a rule and a daily limit",
            TargetsUiState(
                domains = domains,
                windows = persistentMapOf("news.example" to checkNotNull(WebsiteWindow.of(60, 5))),
                limits = persistentMapOf("example.com" to checkNotNull(DailyLimit.of(30))),
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Website validation",
            TargetsUiState(
                domains = domains,
                domainInputFailure = ExactDomainEntryFailure.EMPTY,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Saving application group",
            TargetsUiState(
                domains = domains,
                applicationPolicyName = "Social feeds",
                isEditingApplicationPolicy = true,
                savingMutation = TargetMutation.APPLICATION_POLICY,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Saving website",
            TargetsUiState(
                domains = domains,
                editingDomain = "example.com",
                savingMutation = TargetMutation.DOMAIN,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Reloading",
            TargetsUiState(
                domains = domains,
                applicationPolicyName = "Social feeds",
                isLoading = true,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Retryable corruption",
            TargetsUiState(
                domains = domains,
                applicationPolicyName = "Social feeds",
                operationFailure = TargetsOperationFailure.CORRUPTED_POLICY,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Revision conflict",
            TargetsUiState(
                domains = domains,
                applicationPolicyName = "Social feeds",
                operationFailure = TargetsOperationFailure.REVISION_CONFLICT,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
        TargetsPreviewState(
            "Save failure",
            TargetsUiState(
                domains = domains,
                applicationPolicyName = "Social feeds",
                operationFailure = TargetsOperationFailure.SAVE_FAILED,
                isLoading = false,
                hasLoaded = true,
            ),
        ),
    )

    internal data class TargetsPreviewState(
        val name: String,
        val state: TargetsUiState,
    ) {
        override fun toString(): String {
            return name
        }
    }

    private fun mappingState(
        applicationPolicyName: String? = null,
        applicationMappings: kotlinx.collections.immutable.PersistentList<LocalApplicationMapping> = persistentListOf(),
        applicationMappingMutation: ApplicationMappingMutation? = null,
        applicationMappingFailure: ApplicationMappingFailure? = null,
        access: LocalApplicationMappingsAccess = LocalApplicationMappingsAccess.READY,
        isAvailable: Boolean = true,
    ): TargetsUiState {
        return TargetsUiState(
            applicationPolicyName = applicationPolicyName,
            applicationMappings = applicationMappings,
            applicationMappingMutation = applicationMappingMutation,
            applicationMappingFailure = applicationMappingFailure,
            isApplicationMappingLoading = false,
            hasLoadedApplicationMappings = true,
            isApplicationMappingAvailable = isAvailable,
            applicationMappingsAccess = if (isAvailable) access else null,
            isLoading = false,
            hasLoaded = true,
        )
    }
}
