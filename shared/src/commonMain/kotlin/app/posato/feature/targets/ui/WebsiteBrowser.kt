package app.posato.feature.targets.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.posato.core.designsystem.PosatoActionRow
import app.posato.core.designsystem.PosatoActivityIndicator
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoDivider
import app.posato.core.designsystem.PosatoEmptyState
import app.posato.core.designsystem.PosatoIcon
import app.posato.core.designsystem.PosatoIcons
import app.posato.core.designsystem.PosatoItemMenu
import app.posato.core.designsystem.PosatoItemRow
import app.posato.core.designsystem.PosatoItemSymbol
import app.posato.core.designsystem.PosatoMenuItem
import app.posato.core.designsystem.PosatoMenuSymbol
import app.posato.core.designsystem.PosatoSearchField
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoSwipeAction
import app.posato.core.designsystem.PosatoSwipeGroup
import app.posato.core.designsystem.PosatoSwipeRow
import app.posato.core.designsystem.PosatoTextField
import app.posato.core.designsystem.platformUsesCupertinoChrome
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import app.posato.generated.resources.Res
import app.posato.generated.resources.action_back_to_adding
import app.posato.generated.resources.action_cancel
import app.posato.generated.resources.action_edit
import app.posato.generated.resources.action_more_for
import app.posato.generated.resources.action_remove
import app.posato.generated.resources.count_websites
import app.posato.generated.resources.onboarding_progress
import app.posato.generated.resources.operation_error_save
import app.posato.generated.resources.targets_also_pauses
import app.posato.generated.resources.targets_daily_limit
import app.posato.generated.resources.targets_edit_website
import app.posato.generated.resources.targets_host_www
import app.posato.generated.resources.targets_open_briefly
import app.posato.generated.resources.targets_removing
import app.posato.generated.resources.targets_save_changes
import app.posato.generated.resources.targets_saved_websites
import app.posato.generated.resources.targets_search
import app.posato.generated.resources.targets_search_websites
import app.posato.generated.resources.targets_website_domain
import app.posato.generated.resources.targets_websites_empty
import app.posato.generated.resources.targets_websites_empty_body
import app.posato.generated.resources.targets_websites_none
import app.posato.generated.resources.targets_websites_none_body
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun WebsiteBrowser(
    state: TargetsUiState,
    browser: TargetsBrowserState,
    onSubmit: (String, Long) -> Unit,
    onEdit: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
    rowActionsEnabled: Boolean = true,
    onSetWindow: WindowRuleSetter = { _, _, _ -> WindowRuleSave.UNCHANGED },
    setInUse: Boolean = false,
) {
    var ruleDialog by remember { mutableStateOf<RuleDialog?>(null) }
    val swipes = remember { PosatoSwipeGroup() }
    WebsiteRuleDialogHost(state, ruleDialog, setInUse, onSetWindow) { ruleDialog = null }
    val focus = LocalFocusManager.current
    val query = browser.search.text.toString().trim()
    val domains = if (browser.searching) state.domains.filter { it.contains(query, ignoreCase = true) } else state.domains
    Column(modifier.fillMaxSize()) {
        if (browser.searching) {
            PosatoSearchField(browser.search, stringResource(Res.string.targets_search_websites))
        } else {
            WebsiteEntry(browser, state.canMutatePolicy(), onSubmit)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = PosatoSpace.Medium, bottom = PosatoSpace.Small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosatoCaption(
                websiteCountLabel(domains.size, state.domains.size, browser.searching),
                Modifier.weight(1f),
            )
            WebsiteSearchToggle(browser, focus)
        }
        PosatoDivider()
        val savedWebsites = stringResource(Res.string.targets_saved_websites)
        LazyColumn(
            state = browser.websitesScroll,
            modifier = Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = savedWebsites },
        ) {
            if (domains.isEmpty()) {
                item { WebsitesEmptyState(state.domains.isEmpty()) }
            }
            items(domains, key = { it }) { domain ->
                val removing = state.savingDomain == domain
                WebsiteRow(domain, state.domains, state.canMutatePolicy() && rowActionsEnabled, removing, {
                    focus.clearFocus()
                    onEdit(domain)
                }, {
                    focus.clearFocus()
                    onRemove(domain)
                }, WebsiteRuleCaptions(state.windows[domain], state.limits[domain]), swipes) { kind ->
                    focus.clearFocus()
                    ruleDialog = RuleDialog(domain, kind)
                }
            }
        }
    }
}

@Composable
private fun WebsiteSearchToggle(
    browser: TargetsBrowserState,
    focus: FocusManager,
) {
    PosatoButton(
        onClick = {
            focus.clearFocus()
            browser.searching = !browser.searching
            if (!browser.searching) browser.search.edit { replace(0, length, "") }
        },
        style = PosatoButtonStyle.Quiet,
        controlId = "targets_search",
    ) {
        PosatoIcon(if (browser.searching) PosatoIcons.Close else PosatoIcons.Search, null)
        Text(
            if (browser.searching) stringResource(Res.string.action_back_to_adding) else stringResource(Res.string.targets_search),
            Modifier.padding(start = PosatoSpace.Small),
        )
    }
}

@Composable
private fun websiteCountLabel(
    visible: Int,
    total: Int,
    searching: Boolean,
): String {
    val progress = stringResource(Res.string.onboarding_progress, visible, total)
    val count = pluralStringResource(Res.plurals.count_websites, total, total)
    return if (searching) progress else count
}

@Composable
internal fun WebsiteEditor(
    state: TargetsUiState,
    input: TextFieldState,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    showsTitle: Boolean = true,
) {
    val submit: () -> Unit = { if (state.canMutatePolicy()) onSubmit(input.text.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(PosatoSpace.Section)) {
        if (showsTitle) Text(stringResource(Res.string.targets_edit_website), style = MaterialTheme.typography.titleMedium)
        PosatoTextField(
            state = input,
            label = stringResource(Res.string.targets_website_domain),
            enabled = state.canMutatePolicy(),
            errorMessage = state.domainInputFailure?.let { stringResource(it.domainMessage()) },
            supportingText = stringResource(Res.string.targets_host_www),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            onSubmit = submit,
        )
        PosatoActionRow {
            PosatoButton(
                submit,
                enabled = state.canMutatePolicy(),
                busy = state.savingMutation == TargetMutation.DOMAIN,
                controlId = "targets_save_changes",
            ) { Text(stringResource(Res.string.targets_save_changes)) }
            PosatoButton(
                onCancel,
                style = PosatoButtonStyle.Quiet,
                enabled = !state.isSaving,
                controlId = "action_cancel",
            ) { Text(stringResource(Res.string.action_cancel)) }
        }
    }
}

@Composable
private fun WebsiteRow(
    domain: String,
    listed: List<String>,
    enabled: Boolean,
    removing: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    rules: WebsiteRuleCaptions = WebsiteRuleCaptions(),
    swipes: PosatoSwipeGroup? = null,
    onOpenRule: (RuleDialogKind) -> Unit = {},
) {
    val counterpart = remember(domain, listed) {
        val value = ExactDomain.restore(domain)?.wwwCounterpart()?.canonicalValue
        if (value != null && value !in listed) value else null
    }
    val alsoPauses = stringResource(Res.string.targets_also_pauses, counterpart.orEmpty())
    val caption = if (counterpart != null) alsoPauses else null
    val ruleCaption = rules.window?.let { windowRowCaption(it) } ?: rules.limit?.let { limitRowCaption(it) }
    val captions = listOfNotNull(caption, ruleCaption)
    val openBriefly = stringResource(Res.string.targets_open_briefly)
    val dailyLimit = stringResource(Res.string.targets_daily_limit)
    val row = @Composable { rowActions: List<CustomAccessibilityAction> ->
        PosatoItemRow(
            headlineContent = { Text(domain, style = MaterialTheme.typography.bodyLarge) },
            supportingContent = captions.takeIf { it.isNotEmpty() || removing }?.let { lines ->
                { WebsiteRowCaptions(lines, removing) }
            },
            leadingContent = { PosatoItemSymbol { PosatoIcon(PosatoIcons.Globe, null) } },
            modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClickLabel = stringResource(Res.string.action_edit)) { onEdit() }
                .semantics { if (rowActions.isNotEmpty()) customActions = rowActions },
            trailingContent = {
                if (enabled) {
                    PosatoItemMenu(
                        stringResource(Res.string.action_more_for, domain),
                        controlId = "targets_website_menu",
                        onOpen = { swipes?.closeAll() },
                        items = listOf(
                            PosatoMenuItem(stringResource(Res.string.action_edit), onEdit, PosatoMenuSymbol.Edit, controlId = "action_edit"),
                            PosatoMenuItem(
                                openBriefly,
                                { onOpenRule(RuleDialogKind.WINDOW) },
                                PosatoMenuSymbol.OpenBriefly,
                                controlId = "targets_open_briefly",
                            ),
                            PosatoMenuItem(
                                dailyLimit,
                                { onOpenRule(RuleDialogKind.LIMIT) },
                                PosatoMenuSymbol.DailyLimit,
                                controlId = "targets_daily_limit",
                            ),
                            PosatoMenuItem(
                                stringResource(Res.string.action_remove),
                                onRemove,
                                PosatoMenuSymbol.Remove,
                                destructive = true,
                                controlId = "action_remove",
                                startsGroup = true,
                            ),
                        ),
                    )
                }
            },
        )
    }
    // On iOS the row also offers its actions under a left swipe, as list rows there do (DESIGN-007 keeps the swipe beside
    // the menu). While a change saves, the swipe actions stay in place but take no press.
    if (platformUsesCupertinoChrome) {
        PosatoSwipeRow(websiteSwipeActions(enabled, onRemove, onOpenRule), group = swipes) { rowActions -> row(rowActions) }
    } else {
        row(emptyList())
    }
}

@Composable
private fun websiteSwipeActions(
    enabled: Boolean,
    onRemove: () -> Unit,
    onOpenRule: (RuleDialogKind) -> Unit,
): List<PosatoSwipeAction> {
    val remove = stringResource(Res.string.action_remove)
    val openBriefly = stringResource(Res.string.targets_open_briefly)
    val dailyLimit = stringResource(Res.string.targets_daily_limit)
    return listOf(
        PosatoSwipeAction(remove, onRemove, destructive = true, controlId = "action_remove", enabled = enabled),
        PosatoSwipeAction(openBriefly, { onOpenRule(RuleDialogKind.WINDOW) }, controlId = "targets_open_briefly", enabled = enabled),
        PosatoSwipeAction(dailyLimit, { onOpenRule(RuleDialogKind.LIMIT) }, controlId = "targets_daily_limit", enabled = enabled),
    )
}

@Composable
private fun WebsiteRowCaptions(
    lines: List<String>,
    removing: Boolean,
) {
    Column {
        lines.forEach { line -> PosatoCaption(line) }
        if (removing) TargetRowProgress()
    }
}

/** "Removing…" with an indicator, under a row whose removal is being saved. */
@Composable
internal fun TargetRowProgress() {
    Row(horizontalArrangement = Arrangement.spacedBy(PosatoSpace.Small), verticalAlignment = Alignment.CenterVertically) {
        PosatoActivityIndicator()
        PosatoCaption(stringResource(Res.string.targets_removing))
    }
}

/** Which rule dialog a website row opened: Open briefly (TARGETS-013) or Daily limit (TARGETS-015). */
internal enum class RuleDialogKind { WINDOW, LIMIT }

/** The rule dialog shown for [domain]. */
private data class RuleDialog(
    val domain: String,
    val kind: RuleDialogKind,
)

/** A website row's rule: its Open briefly rule or its daily limit, for the row's second caption. */
@Immutable
private data class WebsiteRuleCaptions(
    val window: WebsiteWindow? = null,
    val limit: DailyLimit? = null,
)

/**
 * The Open briefly or Daily limit dialog for a website while it is still in the set. Saving or clearing keeps it
 * open, busy, until the rule is saved; a save that fails or cannot start says so in the dialog, which stays open for
 * another try.
 */
@Composable
private fun WebsiteRuleDialogHost(
    state: TargetsUiState,
    dialog: RuleDialog?,
    setInUse: Boolean,
    onSetRule: WindowRuleSetter,
    onClose: () -> Unit,
) {
    var pending by remember(dialog) { mutableStateOf<WindowRulePending?>(null) }
    var failure by remember(dialog) { mutableStateOf<StringResource?>(null) }
    val shown = dialog?.takeIf { it.domain in state.domains } ?: return
    val request: (WindowRulePending, WebsiteRule) -> Unit = { kind, rule ->
        failure = null
        val started = onSetRule(shown.domain, rule) { failed ->
            pending = null
            if (failed == null) onClose() else failure = failed.operationMessage()
        }
        when (started) {
            WindowRuleSave.SAVING -> pending = kind
            WindowRuleSave.UNCHANGED -> onClose()
            WindowRuleSave.REFUSED -> failure = Res.string.operation_error_save
        }
    }
    val dismiss = { if (pending == null) onClose() }
    when (shown.kind) {
        RuleDialogKind.WINDOW -> WebsiteWindowDialog(
            domain = shown.domain,
            current = state.windows[shown.domain],
            inUse = setInUse,
            onSave = { window -> request(WindowRulePending.SAVE, WebsiteRule.Window(window)) },
            onClear = { request(WindowRulePending.CLEAR, WebsiteRule.Window(null)) },
            onDismiss = dismiss,
            saving = pending,
            failure = failure?.let { stringResource(it) },
            replacesLimit = shown.domain in state.limits,
        )

        RuleDialogKind.LIMIT -> WebsiteLimitDialog(
            domain = shown.domain,
            current = state.limits[shown.domain],
            replacesWindow = shown.domain in state.windows,
            inUse = setInUse,
            onSave = { limit -> request(WindowRulePending.SAVE, WebsiteRule.Limit(limit)) },
            onClear = { request(WindowRulePending.CLEAR, WebsiteRule.Limit(null)) },
            onDismiss = dismiss,
            saving = pending,
            failure = failure?.let { stringResource(it) },
        )
    }
}

/** No saved websites at all, or none matching the search. */
@Composable
private fun WebsitesEmptyState(noneSaved: Boolean) {
    PosatoEmptyState(
        title = stringResource(if (noneSaved) Res.string.targets_websites_empty else Res.string.targets_websites_none),
        description = stringResource(if (noneSaved) Res.string.targets_websites_empty_body else Res.string.targets_websites_none_body),
        modifier = Modifier.padding(vertical = PosatoSpace.Section),
    )
}
