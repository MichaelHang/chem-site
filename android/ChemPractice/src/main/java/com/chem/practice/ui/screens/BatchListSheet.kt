package com.chem.practice.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chem.practice.data.local.LevelStateEntity
import com.chem.practice.domain.*
import com.chem.practice.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchListSheet(
    level: Level,
    allLevels: List<Level>,
    states: Map<String, LevelStateEntity>,
    balance: Int,
    onStart: (Int) -> Unit,
    onUnlock: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val batches = buildBatches(level)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("${level.module}（${level.qids.size} 题）", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(batches) { i, batch ->
                    val st = states[batch.id]
                    val unlocked = isBatchUnlocked(batch, allLevels, states)
                    val status = when {
                        st?.cleared == true -> "已通关"
                        st?.unlocked == true -> "已解锁"
                        unlocked -> "可挑战"
                        else -> "未解锁"
                    }
                    val statusColor = if (st?.cleared == true) Green else if (unlocked) Brand else TextMuted
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFD))) {
                        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("第 ${i + 1} 关", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                val best = if (st != null && st.best > 0) " · 最佳${(st.best * 100).toInt()}%" else ""
                                Text("${batch.qids.size} 题 · 达标 60%$best", color = TextMuted, fontSize = 12.sp)
                                Text(status, color = statusColor, fontSize = 11.sp)
                            }
                            if (unlocked) {
                                Button(onClick = { onStart(i) }, modifier = Modifier.height(36.dp), shape = MaterialTheme.shapes.small) { Text("进入", fontSize = 13.sp) }
                            } else {
                                Button(
                                    onClick = { onUnlock(batch.id, BATCH_UNLOCK_COST) },
                                    enabled = balance >= BATCH_UNLOCK_COST,
                                    modifier = Modifier.height(36.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Orange),
                                    shape = MaterialTheme.shapes.small,
                                ) { Text("解锁·50分", fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
