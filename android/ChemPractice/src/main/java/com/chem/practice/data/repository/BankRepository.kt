package com.chem.practice.data.repository

import android.content.Context
import com.chem.practice.data.model.BankMeta
import com.chem.practice.data.model.KpCard
import com.chem.practice.data.model.Question
import com.chem.practice.data.model.QuestionBankDto
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 题库仓库 —— 只读 assets 中的 JSON。
 *
 * 【预留通道】网页版 bank.js 是题库唯一数据源。换题时：
 *   1) 改 bank.js → 2) 运行 node android/tools/export-data.mjs → 3) 重打包。
 * 未来若要支持「用户导入题库 / 云端下发」，只需替换本类的 load() 实现，
 * 上层 ViewModel / UI 一行不用改。
 */
class BankRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private var cachedBank: QuestionBankDto? = null
    private var cachedCards: Map<String, KpCard>? = null

    /** 模块展示顺序，逐字对齐网页版 MODULES 常量 */
    val moduleOrder: Map<String, List<String>> = mapOf(
        "knowledge" to listOf(
            "必修一·基本概念", "必修二", "选择性必修1·反应原理",
            "选择性必修2·物质结构与性质", "选择性必修3·有机化学",
        ),
        "experiment" to listOf("必修一", "必修二", "选择性必修1", "选择性必修2", "选择性必修3"),
        "exam" to listOf("综合实战", "综合实战2"),
    )

    suspend fun loadBank(): QuestionBankDto = withContext(Dispatchers.IO) {
        cachedBank ?: run {
            val text = context.assets.open("questions.json").bufferedReader().use { it.readText() }
            json.decodeFromString<QuestionBankDto>(text).also { cachedBank = it }
        }
    }

    suspend fun loadKpCards(): Map<String, KpCard> = withContext(Dispatchers.IO) {
        cachedCards ?: run {
            val text = context.assets.open("kp-cards.json").bufferedReader().use { it.readText() }
            json.decodeFromString<Map<String, KpCard>>(text).also { cachedCards = it }
        }
    }

    /** 清缓存：若未来实现「导入新题库」，导入后调用本方法即可热重载 */
    fun invalidate() {
        cachedBank = null
        cachedCards = null
    }

    fun meta(): BankMeta? = cachedBank?.meta

    suspend fun allQuestions(): List<Question> {
        val bank = loadBank()
        return bank.knowledge + bank.experiment + bank.exam
    }

    suspend fun questionById(id: String): Question? =
        allQuestions().firstOrNull { it.id == id }
}
