@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.encryptedbackup

// Created by 随身书房 (2026-12-22): M3 #44 可选 AES-256 加密备份 —— 紧凑确认 / 密码输入弹层。
// mochi-compose MochiDialog + MochiTextField（secure 掩码 + 小眼睛）实现；
// 密码只驻留内存（remember，绝不 rememberSaveable），确认后立刻把输入框清空并把 CharArray 交给编解码层清零。

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiTextField

private val DialogFieldSpacing = 10.dp

/**
 * 「加密备份」设置密码弹层：两枚掩码输入框（密码 + 确认密码），不一致时即时在确认框下方提示并禁用主按钮。
 * 点「加密并导出」时把密码包成 CharArray 交给 [onConfirm]（后续由编解码层在返回前清零），并立即清空输入框。
 */
@Composable
fun EncryptedBackupCreateDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: (CharArray) -> Unit,
    modifier: Modifier = Modifier
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val mismatch = confirmation.isNotEmpty() && confirmation != password
    val canConfirm = password.isNotEmpty() && password == confirmation
    val actions = persistentListOf(
        MochiDialogAction(
            label = stringResource(R.string.cancel),
            role = MochiDialogActionRole.Cancel,
            onClick = {
                password = ""
                confirmation = ""
            }
        ),
        MochiDialogAction(
            label = stringResource(R.string.encrypted_backup_create_confirm),
            role = MochiDialogActionRole.Primary,
            enabled = canConfirm,
            onClick = {
                val chars = password.toCharArray()
                password = ""
                confirmation = ""
                onConfirm(chars)
            }
        )
    )
    MochiDialog(
        visible = visible,
        onDismissRequest = {
            password = ""
            confirmation = ""
            onDismissRequest()
        },
        title = stringResource(R.string.encrypted_backup_create_title),
        message = stringResource(R.string.encrypted_backup_create_message),
        actions = actions,
        modifier = modifier,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(DialogFieldSpacing)) {
                MochiTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = stringResource(R.string.encrypted_backup_password_placeholder),
                    secure = true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                MochiTextField(
                    value = confirmation,
                    onValueChange = { confirmation = it },
                    placeholder = stringResource(R.string.encrypted_backup_confirm_placeholder),
                    secure = true,
                    singleLine = true,
                    error = if (mismatch) stringResource(R.string.encrypted_backup_password_mismatch) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    )
}

/**
 * 「恢复加密备份」密码弹层：单个掩码输入框；[errorText] 非空时在输入框下方显示错误并触发抖动。
 * 点「解密并恢复」后输入框立即清空；结果错误时保留弹层（由调用方传入新的 [errorText] 并允许直接重输）。
 */
@Composable
fun EncryptedBackupRestoreDialog(
    visible: Boolean,
    busy: Boolean,
    errorText: String?,
    onPasswordEdited: () -> Unit,
    onDismissRequest: () -> Unit,
    onConfirm: (CharArray) -> Unit,
    modifier: Modifier = Modifier
) {
    var password by remember { mutableStateOf("") }
    val canConfirm = password.isNotEmpty() && !busy
    val actions = persistentListOf(
        MochiDialogAction(
            label = stringResource(R.string.cancel),
            role = MochiDialogActionRole.Cancel,
            enabled = !busy,
            onClick = { password = "" }
        ),
        MochiDialogAction(
            label = stringResource(R.string.encrypted_backup_restore_confirm),
            role = MochiDialogActionRole.Primary,
            enabled = canConfirm,
            onClick = {
                val chars = password.toCharArray()
                password = ""
                onConfirm(chars)
            }
        )
    )
    MochiDialog(
        visible = visible,
        onDismissRequest = {
            password = ""
            onDismissRequest()
        },
        title = stringResource(R.string.encrypted_backup_restore_title),
        message = stringResource(R.string.encrypted_backup_restore_message),
        actions = actions,
        modifier = modifier,
        content = {
            MochiTextField(
                value = password,
                onValueChange = { input ->
                    password = input
                    onPasswordEdited()
                },
                placeholder = stringResource(R.string.encrypted_backup_restore_placeholder),
                enabled = !busy,
                secure = true,
                singleLine = true,
                error = errorText,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
        }
    )
}
