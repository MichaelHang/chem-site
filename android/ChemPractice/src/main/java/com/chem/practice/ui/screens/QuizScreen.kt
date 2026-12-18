package com.chem.practice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.chem.practice.data.model.KpCard
import com.chem.practice.data.model.Question
import com.chem.practice.ui.components.BrandButton
import com.chem.practice.ui.components.Chip
import com.chem.practice.ui.theme.*
import com.chem.practice.viewmodel.QuizSession

private val LETTERS = listOf('A', 'B', 'C', 'D', 'E', 'F')

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizScreen(
    session: QuizSession,
    question: Question?,
    kpCards: Map<String, KpCard>,
    onSubmit: (Int) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit,
    onKpClick: (KpCard) -> Unit,
) {
    if (question == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("题目未找到")
                Spacer(Modifier.height(12.dp))
                Button(onClick = onClose) { Text("返回") }
            }
        }
        return
    }
    val answered = session.answers[session.idx]
    val isCorrect = answered == question.answer

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg),
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose) { Text("关闭") }
            Text(
                session.title,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
            Text("${session.idx + 1}/${session.qids.size}", color = TextMuted, fontSize = 13.sp)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // 题干
            Row(verticalAlignment = Alignment.CenterVertically) {
                Chip(question.module)
                if (question.type != null) {
                    Spacer(Modifier.width(6.dp))
                    Chip(question.type, Color.White, Brand)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(question.q, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary, lineHeight = 24.sp)
            Spacer(Modifier.height(18.dp))

            // 选项
            question.options.forEachIndexed { i, option ->
                val state = when {
                    answered == null -> OptionState.IDLE
                    i == question.answer -> OptionState.RIGHT
                    i == answered -> OptionState.WRONG
                    else -> OptionState.DIM
                }
                OptionRow(letter = LETTERS.getOrElse(i) { '?' }, text = option, state = state, onClick = { if (answered == null) onSubmit(i) })
                Spacer(Modifier.height(9.dp))
            }

            // 解析（答后显示）
            if (answered != null) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (isCorrect) Color(0xFFE8F9F0) else Color(0xFFFDECEA)).padding(14.dp),
                ) {
                    Text(if (isCorrect) "✓ 回答正确" else "✗ 回答错误", fontWeight = FontWeight.Bold, color = if (isCorrect) Green else Red, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("解析：${question.explain}", fontSize = 13.sp, lineHeight = 20.sp, color = Color(0xFF465562))
                }

                // 知识点标签
                if (question.kp.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("相关知识点", color = TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        question.kp.forEach { id ->
                            val card = kpCards[id]
                            Chip(
                                text = card?.label ?: id,
                                background = Color(0xFFEEF4FF),
                                onClick = if (card != null) ({ onKpClick(card) }) else null,
                            )
                        }
                    }
                }
            }
        }

        // 底部操作栏
        Row(modifier = Modifier.fillMaxWidth().background(Color.White).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (session.idx > 0) {
                Button(onClick = onPrev, modifier = Modifier.weight(1f).height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEF2F7), contentColor = TextPrimary), shape = RoundedCornerShape(10.dp)) {
                    Text("上一题")
                }
            }
            if (answered == null) {
                // 未答时选项即提交，此处留占位说明
                Text("选择一个选项提交答案", modifier = Modifier.weight(1f).wrapContentWidth(), color = TextMuted, fontSize = 13.sp)
            } else {
                BrandButton(
                    text = if (session.idx < session.qids.lastIndex) "下一题" else if (session.levelId != null) "完成" else "下一题",
                    onClick = onNext,
                    modifier = Modifier.weight(1f),
                    containerColor = if (session.levelId != null) Brand else Brand,
                )
            }
        }
    }
}

private enum class OptionState { IDLE, RIGHT, WRONG, DIM }

@Composable
private fun OptionRow(letter: Char, text: String, state: OptionState, onClick: () -> Unit) {
    val (bg, border, markBg, markText) = when (state) {
        OptionState.IDLE -> Quadruple(Color.White, Line, Color.Transparent, TextMuted)
        OptionState.RIGHT -> Quadruple(Color(0xFFE8F9F0), Green, Green, Color.White)
        OptionState.WRONG -> Quadruple(Color(0xFFFDECEA), Red, Red, Color.White)
        OptionState.DIM -> Quadruple(Color.White, Line, Color.Transparent, TextMuted)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(enabled = state == OptionState.IDLE) { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(markBg).border(1.dp, if (state == OptionState.IDLE || state == OptionState.DIM) Line else Color.Transparent, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) { Text(letter.toString(), color = markText, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 15.sp, color = if (state == OptionState.DIM) TextMuted else TextPrimary)
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
