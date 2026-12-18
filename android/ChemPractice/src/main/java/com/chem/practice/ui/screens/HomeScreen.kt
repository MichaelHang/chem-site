package com.chem.practice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chem.practice.data.local.LevelStateEntity
import com.chem.practice.domain.Level
import com.chem.practice.domain.buildBatches
import com.chem.practice.domain.isLevelUnlocked
import com.chem.practice.ui.components.*
import com.chem.practice.ui.theme.*
import com.chem.practice.viewmodel.HomeStats

@Composable
fun HomeScreen(
    stats: HomeStats,
    levels: List<Level>,
    states: Map<String, LevelStateEntity>,
    balance: Int,
    onOpenLevel: (Level, Boolean) -> Unit,   // Level, unlocked
    onUnlock: (String, Int) -> Unit,
    onFreeQuiz: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 进度卡
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${stats.rankName}段位", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = BrandDark)
                Chip("积分 $balance", Orange, Color(0xFFFEF4E0))
            }
            Spacer(Modifier.height(4.dp))
            if (stats.nextNeed != null) {
                Text("已掌握 ${stats.mastered} / ${stats.total} 题（还差 ${stats.nextNeed - stats.mastered} 题升 ${stats.nextName} 段）", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                ProgressBar(stats.progress)
            } else {
                Text("已掌握 ${stats.mastered} / ${stats.total} 题，已达最高段位", color = TextMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row {
                StatBlock("${stats.balance}", "积分", Orange)
                StatBlock("${stats.streak}", "连续天数", Brand)
                StatBlock("${stats.todayCount}", "今日答题", Green)
            }
        }

        // 自由练习
        SectionCard {
            Text("快速开始", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BrandButton("知识点练习", { onFreeQuiz("knowledge") }, Modifier.weight(1f))
                BrandButton("实验练习", { onFreeQuiz("experiment") }, Modifier.weight(1f), containerColor = Orange)
                BrandButton("实战练习", { onFreeQuiz("exam") }, Modifier.weight(1f), containerColor = Color(0xFF27AE60))
            }
        }

        // 关卡地图
        for ((bankKey, title) in listOf("knowledge" to "知识点闯关", "experiment" to "实验闯关", "exam" to "实战闯关")) {
            SectionCard {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                val bankLevels = levels.filter { it.bank == bankKey }
                if (bankLevels.isEmpty()) {
                    EmptyHint("题库加载中…")
                } else {
                    bankLevels.forEach { lv ->
                        val unlocked = isLevelUnlocked(lv, levels, states)
                        val st = states[lv.id]
                        val batches = buildBatches(lv)
                        val clearedBatches = batches.count { states[it.id]?.cleared == true }
                        LevelCard(
                            level = lv,
                            unlocked = unlocked,
                            cleared = st?.cleared == true,
                            clearedBatches = clearedBatches,
                            totalBatches = batches.size,
                            best = st?.best,
                            onClick = { onOpenLevel(lv, unlocked) },
                            onUnlock = { onUnlock(lv.id, 100) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelCard(
    level: Level, unlocked: Boolean, cleared: Boolean,
    clearedBatches: Int, totalBatches: Int, best: Double?,
    onClick: () -> Unit, onUnlock: () -> Unit,
) {
    val statusColor = if (cleared) Green else if (unlocked) Brand else TextMuted
    val statusText = if (cleared) "已通关" else if (unlocked) "可挑战" else "未解锁"
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .then(if (unlocked) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(level.module, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(3.dp))
                val bestText = if (best != null && best > 0) " · 最佳${(best * 100).toInt()}%" else ""
                Text("${level.qids.size} 题 · ${totalBatches} 关 · 已通 $clearedBatches/$totalBatches$bestText", color = TextMuted, fontSize = 12.sp)
                Text(statusText, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            if (unlocked) {
                Button(onClick = onClick, modifier = Modifier.height(36.dp), shape = RoundedCornerShape(8.dp)) {
                    Text("进入", fontSize = 13.sp)
                }
            } else {
                Button(
                    onClick = onUnlock,
                    modifier = Modifier.height(36.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Orange),
                    shape = RoundedCornerShape(8.dp),
                ) { Text("解锁 · 100分", fontSize = 12.sp) }
            }
        }
    }
}
