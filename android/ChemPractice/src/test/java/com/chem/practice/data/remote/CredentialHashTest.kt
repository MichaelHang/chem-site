package com.chem.practice.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

/** 期望值由网页端 index.html 的 cyrb53 / credOf 在 Node 中实际运行得到。 */
class CredentialHashTest {

    @Test
    fun matches_web_client_hash() {
        val cases = mapOf(
            "123456" to "426792566",
            "test" to "2646139337",
            "password" to "79796822",
            "Chem@2026" to "4101745109",
            "中文密码" to "160212617",
        )
        cases.forEach { (password, expected) ->
            assertEquals(expected, CredentialHash.cloudCredential(password))
        }
    }
}
