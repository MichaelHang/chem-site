package com.chem.practice.data.remote

/**
 * 与网页端 index.html 的 `credOf(pw) = String(cyrb53(pw) >>> 0)` 逐位一致。
 *
 * 服务端存的是 scrypt(cred, salt)，不是明文密码；因此 App 必须发出同一个 cred，
 * 否则同一账号在网页和 App 上会表现为「密码错误」。
 *
 * Kotlin 的 Int 乘法天然按 32 位溢出，对应 JS 的 Math.imul；ushr 对应 JS 的 >>>。
 */
object CredentialHash {

    private val H1_SEED = 0xDEADBEEF.toInt()
    private val H2_SEED = 0x41C6CE57
    private val M1 = 0x9E3779B1.toInt()  // 2654435761
    private val M2 = 0x5F356495          // 1597334677
    private val M3 = 0x85EBCA6B.toInt()  // 2246822507
    private val M4 = 0xC2B2AE35.toInt()  // 3266489909

    fun cloudCredential(password: String): String {
        var h1 = H1_SEED
        var h2 = H2_SEED
        // Kotlin 的 for(char in String) 按 UTF-16 code unit 遍历，与 JS charCodeAt 一致
        for (ch in password) {
            h1 = (h1 xor ch.code) * M1
            h2 = (h2 xor ch.code) * M2
        }
        h1 = (h1 xor (h1 ushr 16)) * M3
        h1 = h1 xor ((h2 xor (h2 ushr 13)) * M4)
        h2 = (h2 xor (h2 ushr 16)) * M3
        h2 = h2 xor ((h1 xor (h1 ushr 13)) * M4)
        // cyrb53 返回值的高位来自 h2，但 credOf 做了 >>> 0，最终只取 h1 的低 32 位。
        // 不用 Integer.toUnsignedString（API 26+），minSdk 24 下会 NoSuchMethodError。
        return (h1.toLong() and 0xFFFFFFFFL).toString()
    }
}
