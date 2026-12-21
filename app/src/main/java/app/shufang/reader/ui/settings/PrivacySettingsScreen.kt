package app.shufang.reader.ui.settings

import app.shufang.reader.ui.components.AppToastBus

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.MainActivity
import app.shufang.reader.R
import app.shufang.reader.privacy.HiddenLibraryBiometrics
import app.shufang.reader.ui.components.shufangCardSurface
import app.shufang.reader.ui.privacy.HiddenLibraryGate
import app.shufang.reader.ui.privacy.HiddenLibraryLockViewModel
import app.shufang.reader.ui.privacy.PasscodeGatePurpose
import app.shufang.reader.ui.privacy.rememberGateMotionState
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalReduceTransparency
import app.shufang.reader.ui.theme.cardOutline
import app.shufang.reader.ui.components.GroupedCard
import app.shufang.reader.ui.components.GroupedRowDivider

/** Settings → 隐私. Only hidden-library access is gated; archives open directly. */
@Composable
fun PrivacySettingsRoute(
    onBack: () -> Unit,
    lockViewModel: HiddenLibraryLockViewModel = hiltViewModel(),
    targetSection: String? = null
) {
    val context = LocalContext.current; val resources = androidx.compose.ui.platform.LocalResources.current
    val lock by lockViewModel.lockState.collectAsState()
    val biometricAvailable = remember { HiddenLibraryBiometrics.isAvailable(context) }
    var gatePurpose by remember { mutableStateOf<PasscodeGatePurpose?>(null) }
    var enablingBiometric by remember { mutableStateOf(false) }
    val gateMotion = rememberGateMotionState()
    val blurAllowed = !LocalEInkMode.current && !LocalReduceTransparency.current

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val radius = 28.dp.toPx() * gateMotion.presence
                renderEffect = if (blurAllowed && radius > 0.01f) {
                    android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP)
                        .asComposeRenderEffect()
                } else null
            }
        ) {
            DetailPage(stringResource(R.string.category_privacy), onBack, targetSection) {
                PrivacySettingsContent(
                    hasPasscode = lock.hasPasscode,
                    biometricAvailable = biometricAvailable,
                    biometricEnabled = lock.biometricEnabled,
                    onOpenArchivedBooks = { app.shufang.reader.ui.privacy.openArchivedBooks(context) },
                    onOpenHiddenLibrary = { gatePurpose = PasscodeGatePurpose.Unlock },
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
    onBiometricChange: (Boolean) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        PrivacyCard {
            SettingsNavigationRow(
                label = stringResource(R.string.hidden_library_title),
                searchLabel = R.string.hidden_library_title,
                supportingText = stringResource(
                    if (hasPasscode) R.string.privacy_hidden_library_summary else R.string.privacy_hidden_library_no_passcode
                ),
                onClick = onOpenHiddenLibrary
            )
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
        PrivacyCard {
            SettingsNavigationRow(label = stringResource(R.string.archived_books_title), onClick = onOpenArchivedBooks)
        }
        if (hasPasscode) {
            Text(
                stringResource(R.string.privacy_section_access),
                modifier = Modifier.padding(start = 28.dp, top = AppSpace.lg, bottom = 6.dp),
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Medium,
                color = AppColors.TextSecondary
            )
            PrivacyCard {
                SettingsNavigationRow(label = stringResource(R.string.privacy_change_passcode), onClick = onChangePasscode)
                if (biometricAvailable) {
                    GroupedRowDivider()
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
            modifier = Modifier.padding(horizontal = 28.dp, vertical = AppSpace.md),
            fontSize = AppType.Caption,
            color = AppColors.TextSecondary
        )
    }
}

@Composable
private fun PrivacyCard(content: @Composable () -> Unit) {
    GroupedCard { content() }
}
