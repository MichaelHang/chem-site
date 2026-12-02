package com.chem.practice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.chem.practice.data.local.TimedResultEntity
import com.chem.practice.data.model.Question
import com.chem.practice.ui.components.BrandButton
import com.chem.practice.ui.components.Chip
import com.chem.practice.ui.components.EmptyHint
import com.chem.practice.ui.components.SectionCard
import com.chem.practice.ui.theme.*
import kotlin.math.ceil

@Composable
fun TimedSetupScreen(
    groups: Map<Int, List<TimedResultEntity>>,
    onStart: (Int) -> Unit,
) {
    var duration by remember { mutableIntStateOf(5) }
    Column(
        modifier = Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard {
            Text("计时挑战", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("限时内尽可能多答题，答题自动计入记录与积分", color = TextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            Text("选择时长：$duration 分钟", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Slider(
                value = duration.toFloat(),
                onValueChange = { duration = it.toInt().coerceIn(1, 10) },
                valueRange = 1f..10f,
                steps = 8,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("1 分钟", color = TextMuted, fontSize = 11.sp)
                Text("10 分钟", color = TextMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(16.dp))
            BrandButton("开始挑战", { onStart(duration) })
        }

        SectionCard {
            Text("历史成绩 TOP 5", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            if (groups.isEmpty()) {
                EmptyHint("还没有刷题记录")
            } else {
                groups.forEach { (dur, list) ->
                    Text("${dur} 分钟", color = Brand, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    list.forEachIndexed { i, r ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", color = TextMuted, fontSize = 12.sp, modifier = Modifier.width(24.dp))
                            Text("${r.count}题", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(58.dp))
                            Text("对${r.correct}", color = Green, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                            Text("${if (r.count > 0) r.correct * 100 / r.count else 0}%", color = Brand, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                            Text(r.date, color = TextMuted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
fun TimedActiveScreen(
    remainMs: Long,
    count: Int,
    correct: Int,
    question: Question?,
    onSubmit: (Int) -> Unit,
    onAbort: () -> Unit,
) {
    var chosen by remember(question?.id) { mutableStateOf<Int?>(null) }
    val minutes = ceil(remainMs / 60000.0).toInt()
    val seconds = ((remainMs % 60000) / 1000).toInt()

    Column(modifier = Modifier.fillMaxSize().background(Bg)) {
        Row(modifier = Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onAbort) { Text("提前结束") }
            Text(
                String.format("%02d:%02d", minutes.coerceAtLeast(0), seconds.coerceAtLeast(0)),
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (remainMs < 30_000) Red else Brand,
            )
            Text("已答 $count · 对 $correct", fontSize = 12.sp, color = TextMuted)
        }

        if (question == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("题目加载中…") }
            return
        }

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Chip(question.module)
            if (question.type != null) { Spacer(Modifier.width(6.dp)); Chip(question.type, Color.White, Brand) }
            Spacer(Modifier.height(14.dp))
            Text(question.q, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
            Spacer(Modifier.height(18.dp))
            question.options.forEachIndexed { i, opt ->
                val isRight = chosen != null && i == question.answer
                val isWrong = chosen != null && i == chosen && chosen != question.answer
                val bg = if (isRight) Color(0xFFE8F9F0) else if (isWrong) Color(0xFFFDECEA) else Color.White
                val bd = if (isRight) Green else if (isWrong) Red else Line
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(bg)
                        .border(1.dp, bd, RoundedCornerShape(10.dp))
                        .clickable(enabled = chosen == null) { chosen = i; onSubmit(i) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${('A'.code + i).toChar()}", fontWeight = FontWeight.Bold, color = if (isRight) Green else if (isWrong) Red else TextMuted)
                    Spacer(Modifier.width(10.dp))
                    Text(opt, fontSize = 15.sp)
                }
                Spacer(Modifier.height(9.dp))
            }
        }
    }
}
