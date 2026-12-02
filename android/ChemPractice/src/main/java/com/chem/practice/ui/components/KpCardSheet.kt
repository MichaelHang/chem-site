package com.chem.practice.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chem.practice.data.model.KpCard
import com.chem.practice.ui.theme.*

private val KP_TYPE_COLORS = mapOf(
    "concept" to Color(0xFF5B8FF9),
    "substance" to Color(0xFF5AD8A6),
    "category" to Color(0xFF6F7DE3),
    "reaction" to Color(0xFFFF9885),
    "experiment" to Color(0xFF9270CA),
    "pitfall" to Color(0xFFE8684A),
)
private val KP_TYPE_NAMES = mapOf(
    "concept" to "概念", "substance" to "物质", "category" to "分类",
    "reaction" to "反应", "experiment" to "实验", "pitfall" to "易错",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KpCardSheet(card: KpCard, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(KP_TYPE_COLORS[card.type] ?: Color(0xFF5B8FF9))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(KP_TYPE_NAMES[card.type] ?: card.type, color = Color.White, fontSize = 11.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text(card.module, color = TextMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(card.label, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

            card.desc?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, fontSize = 13.sp, lineHeight = 22.sp, color = Color(0xFF374151))
            }
            card.formula?.let { KpEquation(it) }
            card.equation?.let { KpEquation(it) }
            card.condition?.let { KpLabeledText("条件", it) }
            card.phenomenon?.let { KpLabeledText("现象", it) }
            card.note?.let { KpLabeledText("备注", it) }

            card.props?.takeIf { it.isNotEmpty() }?.let { props ->
                Spacer(Modifier.height(12.dp))
                props.forEach { (k, v) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().background(Color(0xFFFAFBFD)).padding(8.dp),
                    ) {
                        Text(k, modifier = Modifier.weight(1f), color = TextMuted, fontSize = 12.sp)
                        Text(v, modifier = Modifier.weight(2f), color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
            card.points?.takeIf { it.isNotEmpty() }?.let { points ->
                Spacer(Modifier.height(12.dp))
                points.forEach { p ->
                    Row(modifier = Modifier.padding(vertical = 3.dp)) {
                        Text("• ", color = Brand, fontSize = 13.sp)
                        Text(p, fontSize = 13.sp, lineHeight = 20.sp, color = Color(0xFF374151))
                    }
                }
            }
        }
    }
}

@Composable
private fun KpEquation(text: String) {
    Spacer(Modifier.height(10.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFF5F7FB))
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Text(text, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp, color = TextPrimary)
    }
}

@Composable
private fun KpLabeledText(label: String, value: String) {
    Spacer(Modifier.height(10.dp))
    Text("$label：$value", fontSize = 13.sp, lineHeight = 20.sp, color = Color(0xFF374151))
}
