package com.chem.practice.data.remote

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

// ---- 与 functions/api 目录下的 JS 文件 JSON 契约严格对齐 ----

@Serializable
data class AuthDto(
    val ok: Boolean = false,
    val msg: String? = null,
    val token: String? = null,
)

@Serializable
data class RecordDto(
    val id: String = "",
    val bank: String = "",
    val qid: String = "",
    val correct: Boolean = false,
    val date: String = "",
    val score: Int = 0,
)

@Serializable
data class PointDto(
    val id: String = "",
    val type: String = "",
    val amount: Int = 0,
    val reason: String = "",
    val date: String = "",
)

@Serializable
data class LevelDto(
    val id: String = "",
    val cleared: Boolean = false,
    val unlocked: Boolean = false,
    val best: Double = 0.0,
    val correct: Int = 0,
    val total: Int = 0,
    val plays: Int = 0,
)

@Serializable
data class TimedDto(
    val id: String = "",
    val duration: Int = 0,
    val count: Int = 0,
    val correct: Int = 0,
    val date: String = "",
)

@Serializable
data class CloudDataDto(
    val records: List<RecordDto> = emptyList(),
    val points: List<PointDto> = emptyList(),
    val levels: List<LevelDto> = emptyList(),
    val timed: List<TimedDto> = emptyList(),
)

@Serializable
data class SyncGetDto(
    val ok: Boolean = false,
    val msg: String? = null,
    val updated_at: Long = 0L,
    val data: CloudDataDto = CloudDataDto(),
)

@Serializable
data class SyncPostDto(
    val ok: Boolean = false,
    val msg: String? = null,
    val updated_at: Long = 0L,
)

/** functions/api/sync.js 从 body.data[k] 读取，必须包一层 data。 */
@Serializable
data class SyncPostBody(val data: CloudDataDto)

sealed class ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>()
    data class HttpError(val code: Int, val msg: String) : ApiResult<Nothing>()
    data class NetworkError(val message: String) : ApiResult<Nothing>()
}

private sealed class RawResult {
    data class Ok(val code: Int, val text: String) : RawResult()
    data class Fail(val message: String) : RawResult()
}

/**
 * Cloudflare Pages Functions 客户端。
 *
 * 说明：CORS 是浏览器策略，原生 OkHttp 不受限制，因此 App 可以直接跨域调用同源部署的 API 路径。
 */
class CloudApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build(),
) {

    private val json = Json {
        ignoreUnknownKeys = true // 兼容网页版历史数据里的 isDemo 等已停用字段
        encodeDefaults = true
    }

    suspend fun register(server: String, user: String, credential: String): ApiResult<AuthDto> =
        post(server, "/api/register", """{"user":${json.encodeToString(user)},"cred":${json.encodeToString(credential)}}""")

    suspend fun login(server: String, user: String, credential: String): ApiResult<AuthDto> =
        post(server, "/api/login", """{"user":${json.encodeToString(user)},"cred":${json.encodeToString(credential)}}""")

    suspend fun logout(server: String, token: String): ApiResult<AuthDto> =
        post(server, "/api/logout", null, token)

    suspend fun getSync(server: String, token: String): ApiResult<SyncGetDto> =
        get(server, "/api/sync", token)

    suspend fun postSync(server: String, token: String, data: CloudDataDto): ApiResult<SyncPostDto> =
        request(server, "/api/sync", "POST", token, json.encodeToString(SyncPostBody(data)))

    private suspend fun get(server: String, path: String, token: String?): ApiResult<SyncGetDto> =
        request(server, path, "GET", token, null)

    private suspend fun post(server: String, path: String, body: String?, token: String? = null): ApiResult<AuthDto> =
        request(server, path, "POST", token, body)

    private suspend inline fun <reified T : Any> request(
        server: String,
        path: String,
        method: String,
        token: String?,
        body: String?,
    ): ApiResult<T> {
        val url = server.trimEnd('/') + path
        val builder = Request.Builder().url(url)
        if (!token.isNullOrEmpty()) builder.header("Authorization", "Bearer $token")
        val mediaType = "application/json; charset=utf-8".toMediaType()
        if (body != null) {
            builder.method(method, body.toRequestBody(mediaType))
        } else {
            builder.method(method, null)
        }

        return when (val raw = execute(builder.build())) {
            is RawResult.Fail -> ApiResult.NetworkError(raw.message)
            is RawResult.Ok -> {
                if (raw.code !in 200..299) {
                    val msg = runCatching { json.decodeFromString<AuthDto>(raw.text).msg }
                        .getOrNull()?.takeIf { it.isNotEmpty() }
                        ?: "请求失败（HTTP ${raw.code}）"
                    ApiResult.HttpError(raw.code, msg)
                } else {
                    val parsed = runCatching { json.decodeFromString<T>(raw.text) }.getOrNull()
                        ?: return ApiResult.NetworkError("服务端响应格式错误")
                    ApiResult.Success(parsed)
                }
            }
        }
    }

    private suspend fun execute(request: Request): RawResult = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { runCatching { call.cancel() } }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resume(RawResult.Fail(e.message ?: "网络错误"))
            }

            override fun onResponse(call: Call, response: Response) {
                val text = response.use { it.body?.string().orEmpty() }
                if (!cont.isCancelled) cont.resume(RawResult.Ok(response.code, text))
            }
        })
    }
}
