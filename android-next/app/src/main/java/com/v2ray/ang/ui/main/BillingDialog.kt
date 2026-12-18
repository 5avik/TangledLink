package com.v2ray.ang.ui.main
import com.v2ray.ang.ui.compose.mintFrame

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.ui.compose.BrandButton

@Composable
internal fun BillingDialog(state: BillingUiState, onAction: (MainAction) -> Unit) {
    val order=state.snapshot?.order
    val emailForm = state.checkoutForm
    AlertDialog(
        modifier = Modifier.mintFrame(),
        onDismissRequest = { onAction(MainAction.DismissBilling) },
        title = { Text(stringResource(R.string.renew_subscription),
            style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.snapshot != null) {
                    if (emailForm) {
                        OutlinedTextField(value = state.email, onValueChange = { onAction(MainAction.BillingEmail(it)) },
                            enabled = !state.busy, singleLine = true, modifier = Modifier.fillMaxWidth().tvFieldNavigation(),
                            label = { Text(stringResource(R.string.billing_email)) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Email))
                        Text(stringResource(R.string.billing_email_note), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(value = state.promoCode,
                            onValueChange = { onAction(MainAction.BillingPromoCode(it)) },
                            enabled = !state.busy, singleLine = true, modifier = Modifier.fillMaxWidth().tvFieldNavigation(),
                            label = { Text(stringResource(R.string.billing_promo)) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                                autoCorrectEnabled = false))
                        Text(stringResource(R.string.billing_promo_note), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { onAction(MainAction.CreateBillingOrder) }, shape = MaterialTheme.shapes.small,
                            enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.billing_pay))
                        }
                    } else {
                        order?.amountKopecks?.let {
                            Text(stringResource(R.string.billing_total,
                                java.math.BigDecimal.valueOf(it.toLong(), 2).toPlainString()))
                        }
                        order?.promoCode?.let { Text(stringResource(R.string.billing_promo_value, it)) }
                        Text(stringResource(when {
                            order?.status == "paid" && order.pendingSync -> R.string.billing_syncing
                            order?.status == "paid" -> R.string.billing_paid
                            order?.status == "applying" || order?.status == "retry" -> R.string.billing_processing
                            order?.amountKopecks == 0 -> R.string.billing_zero_pending
                            else -> R.string.billing_pending
                        }))
                        if (order?.status == "paid" && !order.pendingSync) {
                            order.expiresAt?.takeIf { it > 0 }?.let { expiry ->
                                val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                                    ?: java.util.Locale.ROOT
                                val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, locale)
                                    .format(java.util.Date(expiry))
                                Text(stringResource(R.string.billing_renewed_until, date))
                            }
                        }
                        if (state.canStartNewOrder) {
                            TextButton(enabled = !state.busy, onClick = { onAction(MainAction.NewBillingOrder) }) {
                                Text(stringResource(R.string.billing_new_order))
                            }
                        }
                        if (state.hasPaymentLink) {
                            Button(onClick = { onAction(MainAction.OpenBillingPayment) }, shape = MaterialTheme.shapes.small,
                                enabled = state.canPay, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.billing_pay))
                            }
                        }
                    }
                }
                state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (!emailForm || state.error != null) TextButton(enabled = !state.busy, onClick = { onAction(MainAction.RefreshBilling) }) {
                Text(stringResource(R.string.billing_check))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(MainAction.DismissBilling) }) { Text(stringResource(R.string.auth_cancel)) }
        }
    )
}
