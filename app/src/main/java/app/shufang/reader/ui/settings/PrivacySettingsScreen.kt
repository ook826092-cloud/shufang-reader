@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod", "UnusedImports")

package app.shufang.reader.ui.settings

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.MainActivity
import app.shufang.reader.R
import app.shufang.reader.privacy.HiddenLibraryBiometrics
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.privacy.HiddenLibraryGate
import app.shufang.reader.ui.privacy.HiddenLibraryLockViewModel
import app.shufang.reader.ui.privacy.PasscodeGatePurpose
import app.shufang.reader.ui.privacy.rememberGateMotionState
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalReduceTransparency

/** Settings → 隐私. Only hidden-library access is gated; archives open directly. */
@Composable
fun PrivacySettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    lockViewModel: HiddenLibraryLockViewModel = hiltViewModel(),
    targetSection: String? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lock by lockViewModel.lockState.collectAsState()
    val biometricAvailable = remember { HiddenLibraryBiometrics.isAvailable(context) }
    var gatePurpose by remember { mutableStateOf<PasscodeGatePurpose?>(null) }
    var enablingBiometric by remember { mutableStateOf(false) }
    val gateMotion = rememberGateMotionState()
    val blurAllowed = !LocalEInkMode.current && !LocalReduceTransparency.current

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val radius = 28.dp.toPx() * gateMotion.presence
                renderEffect = if (blurAllowed && radius > 0.01f) {
                    android.graphics.RenderEffect.createBlurEffect(
                        radius,
                        radius,
                        android.graphics.Shader.TileMode.CLAMP
                    ).asComposeRenderEffect()
                } else {
                    null
                }
            }
        ) {
            DetailPage(stringResource(R.string.category_privacy), onBack, targetSection = targetSection) {
                PrivacySettingsContent(
                    hasPasscode = lock.hasPasscode,
                    biometricAvailable = biometricAvailable,
                    biometricEnabled = lock.biometricEnabled,
                    onOpenHiddenLibrary = { gatePurpose = PasscodeGatePurpose.Unlock },
                    onOpenArchivedBooks = { app.shufang.reader.ui.privacy.openArchivedBooks(context) },
                    onChangePasscode = { gatePurpose = PasscodeGatePurpose.ChangePasscode },
                    onBiometricChange = { enabled ->
                        if (enabled) {
                            enablingBiometric = true
                            gatePurpose = PasscodeGatePurpose.Verify
                        } else {
                            lockViewModel.setBiometricEnabled(false)
                        }
                    }
                )
            }
        }
        HiddenLibraryGate(
            visible = gatePurpose != null,
            purpose = gatePurpose ?: PasscodeGatePurpose.Unlock,
            motionState = gateMotion,
            viewModel = lockViewModel,
            onDismiss = {
                gatePurpose = null
                enablingBiometric = false
            },
            onUnlocked = {
                when (gatePurpose) {
                    PasscodeGatePurpose.Unlock -> {
                        lockViewModel.unlockSession()
                        context.startActivity(
                            Intent(context, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_OPEN_DESTINATION, MainActivity.DESTINATION_HIDDEN_LIBRARY)
                        )
                    }
                    PasscodeGatePurpose.ChangePasscode ->
                        AppToastBus.show(resources.getString(R.string.passcode_changed))
                    PasscodeGatePurpose.Verify -> if (enablingBiometric) lockViewModel.setBiometricEnabled(true)
                    null -> Unit
                }
                gatePurpose = null
                enablingBiometric = false
            }
        )
    }
}

@Composable
internal fun PrivacySettingsContent(
    hasPasscode: Boolean,
    biometricAvailable: Boolean,
    biometricEnabled: Boolean,
    onOpenHiddenLibrary: () -> Unit,
    onOpenArchivedBooks: () -> Unit,
    onChangePasscode: () -> Unit,
    onBiometricChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth()) {
        Spacer(Modifier.height(AppSpace.sm))
        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.hidden_library_title),
                searchLabel = R.string.hidden_library_title,
                supportingText = stringResource(
                    if (hasPasscode) R.string.privacy_hidden_library_summary
                    else R.string.privacy_hidden_library_no_passcode
                ),
                onClick = onOpenHiddenLibrary
            )
        }
        Spacer(Modifier.height(12.dp))
        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.archived_books_title),
                onClick = onOpenArchivedBooks
            )
        }
        if (hasPasscode) {
            SettingsSectionTitle(stringResource(R.string.privacy_section_access), "privacy_access")
            DetailCard {
                SettingsNavigationRow(
                    label = stringResource(R.string.privacy_change_passcode),
                    onClick = onChangePasscode
                )
                if (biometricAvailable) {
                    SettingsDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.privacy_biometric_unlock),
                        supportingText = stringResource(R.string.privacy_biometric_unlock_summary),
                        checked = biometricEnabled,
                        onCheckedChange = onBiometricChange
                    )
                }
            }
        }
        Text(
            stringResource(R.string.privacy_hidden_footer),
            modifier = Modifier.padding(
                start = SettingsPageMargin + SettingsRowHorizontalPadding,
                end = SettingsPageMargin + SettingsRowHorizontalPadding,
                top = AppSpace.md,
                bottom = AppSpace.md
            ),
            fontSize = AppType.Footnote,
            color = AppColors.TextSecondary
        )
    }
}
