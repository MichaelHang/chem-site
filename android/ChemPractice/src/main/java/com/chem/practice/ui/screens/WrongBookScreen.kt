package com.chem.practice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chem.practice.data.local.AnswerRecordEntity
import com.chem.practice.data.model.Question
import com.chem.practice.data.repository.WrongBookView
import com.chem.practice.ui.components.Chip
import com.chem.practice.ui.components.EmptyHint
import com.chem.practice.ui.theme.*

@Composable
fun WrongBookScreen(
    wrongBook: WrongBookView,
    questions: List<Question>,
    onReview: (String) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    val pageSize = 10
    val qMap = remember(questions) { questions.associateBy { it.id } }
    val source = if (tab == 0) wrongBook.pending else wrongBook.mastered
    val totalPages = maxOf(1, (source.size + pageSize - 1) / pageSize)
    page = page.coerceIn(1, totalPages)
    val pageItems = source.drop((page - 1) * pageSize).take(pageSize)

    Column(modifier = Modifier.fillMaxSize().background(Bg)) {
        Row(modifier = Modifier.fillMaxWidth().background(Color.White).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabButton("待攻克 ${wrongBook.pending.size}", tab == 0, Modifier.weight(1f)) { tab = 0; page = 1 }
            TabButton("已掌握 ${wrongBook.mastered.size}", tab == 1, Modifier.weight(1f)) { tab = 1; page = 1 }
        }
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (pageItems.isEmpty()) {
                item {
                    EmptyHint(if (tab == 0) "没有待攻克的错题，太棒了！" else "还没有已掌握的错题（先做错、再答对就会出现在这里）")
                }
            }
            items(pageItems, key = { it.qid }) { rec ->
                WrongItem(rec, qMap[rec.qid], onReview)
            }
            if (totalPages > 1) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Button(onClick = { page-- }, enabled = page > 1, modifier = Modifier.height(38.dp)) { Text("上一页") }
                        Text("第 $page / $totalPages 页 · 共 ${source.size} 题", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
                        Button(onClick = { page++ }, enabled = page < totalPages, modifier = Modifier.height(38.dp)) { Text("下一页") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabButton(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(42.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Color(0xFFEFF4FF) else Color.White,
            contentColor = if (selected) Brand else TextMuted,
        ),
        shape = RoundedCornerShape(9.dp),
    ) { Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun WrongItem(rec: AnswerRecordEntity, q: Question?, onReview: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
    ) {
        // 左侧红条效果用 background 模拟（简化）
        Text(q?.q ?: "[题目已删除]", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Row {
            Chip(
                when (rec.bank) { "knowledge" -> "知识点"; "exam" -> "实战"; else -> "实验" },
                when (rec.bank) { "knowledge" -> Brand; "exam" -> Color(0xFF27AE60); else -> Orange },
                when (rec.bank) { "knowledge" -> Color(0xFFEEF5FF); "exam" -> Color(0xFFE8F9F0); else -> Color(0xFFFFF3E6) },
            )
            Spacer(Modifier.width(6.dp))
            Text(q?.module ?: "", color = TextMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = { onReview(rec.qid) }, modifier = Modifier.height(36.dp), shape = RoundedCornerShape(8.dp)) {
            Text("去练习", fontSize = 13.sp)
        }
    }
}
