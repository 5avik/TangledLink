package com.v2ray.ang.ui.main

import com.v2ray.ang.dto.ConnectionTestResult
import com.v2ray.ang.dto.GroupMapItem
import com.v2ray.ang.dto.LocateTarget

/** Locale-neutral state formatted only when it reaches the main UI. */
sealed interface MainStatus {
    data object Disconnected : MainStatus
    data object Connected : MainStatus
    data object Testing : MainStatus
    data class TestProgress(val progress: String) : MainStatus
    data class ConnectionTest(val result: ConnectionTestResult) : MainStatus
}

/**
 * Main UI state
 */
data class MainUiState(
    val groups: List<GroupMapItem> = emptyList(),
    val selectedGroupId: String = "",
    val selectedGuid: String? = null,
    val isRunning: Boolean = false,
    val isConnecting: Boolean = false,
    val connectionFailed: Boolean = false,
    val traffic: TrafficUiState = TrafficUiState(),
    val isTesting: Boolean = false,
    val status: MainStatus = MainStatus.Disconnected,
    val locateTarget: LocateTarget? = null,
    val confirmRemove: Boolean = false,
    val doubleColumnDisplay: Boolean = false,
    val shareQRCodeBitmap: android.graphics.Bitmap? = null,
    val showTnglLoginDialog: Boolean = false,
    val authInitialized: Boolean = false,
    val showPasswordDialog: Boolean = false,
    val authBusy: Boolean = false,
    val authSuccessSequence: Long = 0,
    val authError: Int? = null,
    val verifiedEmail: String? = null,
    val emailLoaded: Boolean = false,
    val showBindEmail: Boolean = false,
    val accountAccess: com.v2ray.ang.handler.AccountAccess = com.v2ray.ang.handler.AccountAccess(),
    val trialBusy: Boolean = false,
    val trialError: Int? = null,
    val showTnglUpdateDialog: Boolean = false,
    val updateResult: com.v2ray.ang.dto.CheckUpdateResult? = null
) {
    /** Successful authentication stores the login as the dedicated TNGL subscription name. */
    val accountLogin: String?
        get() = if (showTnglLoginDialog) null else groups
            .firstOrNull { it.id == com.v2ray.ang.AppConfig.TNGL_SUB_ID }
            ?.remarks?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * All possible user interaction intents
 */
sealed interface MainAction {
    data object TerminalSubmit : MainAction
    data class TerminalInput(val value:String):MainAction
    data class TerminalHistory(val delta:Int):MainAction
    data object TerminalComplete:MainAction
    data class OpenTerminal(val page:String):MainAction
    data class ToggleFavorite(val guid: String) : MainAction
    data class SelectPremiumPlan(val months: Int) : MainAction
    data class SetConnectOnLaunch(val enabled: Boolean) : MainAction
    data class SetLanguage(val code: String) : MainAction
    data class SearchPremiumServers(val query: String) : MainAction
    data class FilterPremiumServers(val filter: Int) : MainAction
    data object OpenSystemVpnSettings : MainAction
    data object OpenNotificationSettings : MainAction
    data object Initialize : MainAction
    data object RefreshGroups : MainAction
    data object ToggleService : MainAction
    data object TestCurrentServer : MainAction
    data object TestAllServers : MainAction
    data object TestRealAllServers : MainAction
    data object CancelTesting : MainAction
    data object RemoveAllServers : MainAction
    data object RemoveDuplicateServers : MainAction
    data object RemoveInvalidServers : MainAction
    data object SortByTestResults : MainAction
    data object UpdateSubscriptions : MainAction
    data class UpdateGroupSubscription(val groupId: String) : MainAction
    data object ExportAll : MainAction

    data object ImportQRcode : MainAction
    data object ImportClipboard : MainAction
    data object ImportConfigLocal : MainAction
    data class ImportManually(val type: Int) : MainAction
    data object RestartService : MainAction
    data object LocateSelectedServer : MainAction

    data class SelectGroup(val groupId: String) : MainAction
    data class SelectServer(val guid: String) : MainAction
    data class RemoveServer(val guid: String) : MainAction
    data class EditServer(val guid: String, val profile: com.v2ray.ang.dto.entities.ProfileItem) : MainAction
    data class Search(val query: String) : MainAction
    data class ShareQRCode(val guid: String) : MainAction
    data class ShareClipboard(val guid: String) : MainAction
    data class ShareFullContent(val guid: String) : MainAction
    data object DismissQRCodeDialog : MainAction
    data class OpenSubscriptionLink(val url: String) : MainAction
    data class DownloadUpdate(val url: String) : MainAction

    data class ImportBatchConfig(val configText: String) : MainAction

    data object LocateHandled : MainAction

    data object ShowBilling : MainAction
    data object ReturnFromBilling : MainAction
    data class BeginBilling(val months: Int) : MainAction
    data object DismissBilling : MainAction
    data object CreateBillingOrder : MainAction
    data object NewBillingOrder : MainAction
    data class BillingEmail(val value: String) : MainAction
    data class BillingPromoCode(val value: String) : MainAction
    data class BillingPlanSelected(val id: String) : MainAction
    data object RefreshBilling : MainAction
    data object OpenBillingPayment : MainAction
    data object ChangeAccount : MainAction
    data class SubmitTnglCredentials(val id: String, val password: String, val activationCode: String?, val registration: Boolean = false, val email: String? = null) : MainAction
    data class SubmitEmailCode(val code:String):MainAction
    data object ResendEmailCode:MainAction
    data object CancelEmailCode:MainAction
    data object OpenRecovery:MainAction
    data object CloseRecovery:MainAction
    data class RequestRecovery(val id:String,val email:String?=null,val invite:String?=null):MainAction
    data class FinishRecovery(val code:String,val password:String,val confirmation:String):MainAction
    data object RefreshEmail:MainAction
    data object ShowBindEmail:MainAction
    data object DismissBindEmail:MainAction
    data class BindEmail(val email:String):MainAction
    data object StartTrial : MainAction
    data object RefreshAccount : MainAction
    data object ShowPasswordDialog : MainAction
    data object DismissPasswordDialog : MainAction
    data class ChangePassword(val current: String, val newPassword: String) : MainAction
    data object DismissUpdateDialog : MainAction
}
