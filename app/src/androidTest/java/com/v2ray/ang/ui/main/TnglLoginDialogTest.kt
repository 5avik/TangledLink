package com.v2ray.ang.ui.main

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.v2ray.ang.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@androidx.compose.runtime.Composable
private fun StaticAuthTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(com.v2ray.ang.ui.compose.LocalReduceEffects provides true) {
        MaterialTheme(content = content)
    }
}

class TnglLoginDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tvRemoteLeavesLoginAndPasswordFields() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        org.junit.Assume.assumeTrue(mode == Configuration.UI_MODE_TYPE_TELEVISION)
        compose.setContent { StaticAuthTheme { TnglLoginDialog(onConfirm = { _, _, _ -> }) } }

        val fields = compose.onAllNodes(hasSetTextAction())
        val login = fields[0]
        val password = fields[1]
        login.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        login.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        password.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNode(hasText(context.getString(R.string.tngl_login_button)) and hasClickAction() and !hasSetTextAction())
            .assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        password.assertIsFocused()
    }

    @Test fun registrationIsVisibleAndDisabled() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent { StaticAuthTheme { TnglLoginDialog(onConfirm = { _, _, _ -> }) } }
        compose.onNodeWithText(context.getString(R.string.auth_registration))
            .performScrollTo().assertIsNotEnabled()
    }

    @Test fun registrationSubmitsOnlyToRegistrationAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var submitted: Pair<String,String>? = null
        compose.setContent {
            StaticAuthTheme {
                TnglLoginDialog(onRegister={id,password,email->assertEquals("buyer@example.com",email);submitted=id to password},
                    onConfirm={_,_,_->throw AssertionError("Registration must not log in or activate")})
            }
        }
        compose.onNodeWithText(context.getString(R.string.auth_registration)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.auth_id)).performTextInput("new-user")
        compose.onNodeWithText(context.getString(R.string.auth_password)).performTextInput("test-password-123")
        compose.onNodeWithText(context.getString(R.string.email_address)).performScrollTo().performTextInput("buyer@example.com")
        compose.onNodeWithText(context.getString(R.string.registration_submit)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals("new-user" to "test-password-123",submitted) }
    }

    @Test fun loginSubmitsCredentialsWithoutActivationCode() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var submitted: Triple<String, String, String?>? = null
        compose.setContent {
            StaticAuthTheme {
                TnglLoginDialog(onConfirm = { id, password, code -> submitted = Triple(id, password, code) })
            }
        }
        compose.onNode(hasText(context.getString(R.string.auth_id)) and hasSetTextAction())
            .performTextInput("example123")
        compose.onNodeWithText(context.getString(R.string.auth_password)).performTextInput("local-password")
        compose.onNode(hasText(context.getString(R.string.tngl_login_button)) and !hasSetTextAction())
            .performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("example123", submitted?.first)
            assertEquals("local-password", submitted?.second)
            assertNull(submitted?.third)
        }
    }

    @Test fun forgottenPasswordOpensRecoveryInsteadOfFirstActivation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var opened = false
        compose.setContent {
            StaticAuthTheme { TnglLoginDialog(onForgot = { opened = true }, onConfirm = { _, _, _ -> }) }
        }
        compose.onNodeWithText(context.getString(R.string.auth_activate)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.recovery_title)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(true, opened) }
    }
}
