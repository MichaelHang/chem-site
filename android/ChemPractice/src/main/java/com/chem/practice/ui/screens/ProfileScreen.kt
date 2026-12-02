package com.chem.practice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chem.practice.ui.components.*
import com.chem.practice.ui.theme.*
import com.chem.practice.viewmodel.AccountUiState
import com.chem.practice.viewmodel.HomeStats

@Composable
fun ProfileScreen(
    stats: HomeStats,
    clearedModules: Int,
    totalModules: Int,
    account: AccountUiState,
    syncMessage: String?,
    onLogin: () -> Unit,
    onSyncNow: () -> Unit,
    onLogout: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard {
            Text("${stats.rankName}段位", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = BrandDark)
            Spacer(Modifier.height(6.dp))
            Text("已掌握 ${stats.mastered} / ${stats.total} 题 · 已通关 $clearedModules/$totalModules 个模块", color = TextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            ProgressBar(stats.progress)
            Spacer(Modifier.height(8.dp))
            Text(
                if (stats.nextNeed != null) "还差 ${stats.nextNeed - stats.mastered} 题升 ${stats.nextName} 段" else "已达最高段位",
                color = TextMuted, fontSize = 12.sp,
            )
        }

        SectionCard {
            Row {
                StatBlock("${stats.balance}", "当前积分", Orange)
                StatBlock("${stats.totalAnswered}", "累计作答", Brand)
                StatBlock("${stats.correctRate}%", "正确率", Green)
            }
        }

        SectionCard {
            Text("账号与同步", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            if (account.username != null) {
                Text("已登录：${account.username}", color = TextPrimary, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onSyncNow,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand),
                    ) { Text("立即同步", fontSize = 13.sp) }
                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier.weight(1f),
                    ) { Text("退出登录", fontSize = 13.sp) }
                }
                syncMessage?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = TextMuted, fontSize = 11.sp)
                }
            } else {
                Button(
                    onClick = onLogin,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Brand),
                ) { Text("登录 / 注册", fontSize = 13.sp) }
                syncMessage?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}
