package com.v2ray.ang.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MainScreen(
    mainViewModel: MainViewModel,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    val state by mainViewModel.uiState.collectAsStateWithLifecycle()
    val email by mainViewModel.emailVerification.uiState.collectAsStateWithLifecycle()
    val recovery by mainViewModel.recoveryState.collectAsStateWithLifecycle()
    if (!state.authInitialized) {
        Surface {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    } else if (state.showTnglLoginDialog) {
            TnglLoginDialog(busy=state.authBusy || email.busy,
                portalLoading=!email.visible && (state.authBusy || email.busy),
                error=state.authError ?: emailError(email.error),
                onForgot={onAction(MainAction.OpenRecovery)},
                onRegister={id,password,address->onAction(MainAction.SubmitTnglCredentials(id,password,null,registration=true,email=address))},
                onConfirm={id,password,code->onAction(MainAction.SubmitTnglCredentials(id,password,code))})
    } else {
        DesktopShell(mainViewModel, onAction, onNavigate)
    }
        recovery?.let { RecoveryDialog(it,onAction) }
        if(state.showBindEmail) BindEmailDialog(email.busy,email.error,onAction)
        if(email.visible) EmailVerificationScreen(email,onAction)
        if (state.showPasswordDialog) {
            TnglPasswordDialog(busy=state.authBusy,error=state.authError,
                onDismiss={onAction(MainAction.DismissPasswordDialog)},
                onConfirm={current,next->onAction(MainAction.ChangePassword(current,next))})
        }
        state.updateResult?.takeIf {state.showTnglUpdateDialog}?.let { result ->
            TnglUpdateDialog(result,onConfirmUpdate={onAction(MainAction.DownloadUpdate(it))},
                onDismiss={onAction(MainAction.DismissUpdateDialog)})
        }
}
