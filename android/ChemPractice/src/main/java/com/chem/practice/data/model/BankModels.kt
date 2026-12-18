package com.chem.practice.data.model

import kotlinx.serialization.Serializable

/** 与 bank.js 题目结构逐字段对应：{ id, module, q, options[], answer, explain, kp[], type? } */
@Serializable
data class Question(
    val id: String,
    val module: String,
    val q: String,
    val options: List<String>,
    val answer: Int,
    val explain: String,
    val kp: List<String> = emptyList(),
    val type: String? = null,
) {
    /** 题库归类：z 前缀=综合实战，e 前缀=实验，其余=知识点 */
    val bank: String get() = when {
        id.startsWith('z') -> "exam"
        id.startsWith('e') -> "experiment"
        else -> "knowledge"
    }
}

@Serializable
data class QuestionBankDto(
    val meta: BankMeta? = null,
    val knowledge: List<Question> = emptyList(),
    val experiment: List<Question> = emptyList(),
    val exam: List<Question> = emptyList(),
)

@Serializable
data class BankMeta(
    val source: String? = null,
    val exportedAt: String? = null,
    val total: Int = 0,
    val knowledge: Int = 0,
    val experiment: Int = 0,
    val exam: Int = 0,
)

/** 知识点卡片：对应 graph.json 的 node（公式/表格字段均为可选） */
@Serializable
data class KpCard(
    val id: String,
    val label: String,
    val type: String = "",
    val module: String = "",
    val desc: String? = null,
    val formula: String? = null,
    val equation: String? = null,
    val condition: String? = null,
    val phenomenon: String? = null,
    val note: String? = null,
    val props: Map<String, String>? = null,
    val points: List<String>? = null,
)
