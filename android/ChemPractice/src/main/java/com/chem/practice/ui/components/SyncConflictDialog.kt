package com.chem.practice.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chem.practice.data.repository.SyncCounts
import com.chem.practice.ui.theme.Red
import com.chem.practice.viewmodel.SyncPrompt

private fun SyncCounts.describe(): String =
    "答题 $records 条 · 积分流水 $points 条 · 关卡 $levels 条 · 计时 $timed 条"

/** 仅在两边都有数据且互相不一致时出现（首次登录且本机有历史数据 / 多端冲突）：方向由用户二选一。 */
@Composable
fun SyncConflictDialog(
    prompt: SyncPrompt,
    onUseRemote: () -> Unit,
    onUseLocal: () -> Unit,
) {
    AlertDialog(
        // 空实现 = 点外部/按返回键关不掉，强制在两个方向中做选择
        onDismissRequest = {},
        title = {
            Text(if (prompt.isFirstLogin) "云端已有这个账号" else "检测到多端数据不一致")
        },
        text = {
            Column {
                Text("本机：${prompt.local.describe()}")
                Text("云端：${prompt.remote.describe()}")
                Spacer(Modifier.height(10.dp))
                Text("选择同步方向，所选一方会完整覆盖另一方。", color = Red)
            }
        },
        confirmButton = {
            TextButton(onClick = onUseRemote) { Text("用云端覆盖本机") }
        },
        dismissButton = {
            TextButton(onClick = onUseLocal) { Text("用本机覆盖云端") }
        },
    )
}
