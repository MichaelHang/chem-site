package com.chem.practice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chem.practice.ui.components.BrandButton
import com.chem.practice.ui.components.SectionCard
import com.chem.practice.ui.theme.*
/** 登录注册页：云端地址内置，用户只需填账号密码。 */
@Composable
fun AuthScreen(
    busy: Boolean,
    message: String?,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String) -> Unit,
) {
    var isRegister by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("账号与同步", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = BrandDark)

        SectionCard {
            Text(if (isRegister) "注册新账号" else "登录已有账号", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("用户名（3-20 位字母数字下划线）") },
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("密码") },
                visualTransformation = PasswordVisualTransformation(),
            )
            if (isRegister) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("确认密码") },
                    visualTransformation = PasswordVisualTransformation(),
                )
            }

            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = if (it.startsWith("网络错误") || it.contains("失败")) Red else BrandDark, fontSize = 12.sp)
            }

            Spacer(Modifier.height(12.dp))
            BrandButton(
                text = if (busy) "请稍候…" else if (isRegister) "注册并同步" else "登录",
                enabled = !busy,
                onClick = {
                    if (isRegister && password != confirm) return@BrandButton
                    if (isRegister) onRegister(user, password) else onLogin(user, password)
                },
            )
            TextButton(
                onClick = { isRegister = !isRegister },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(if (isRegister) "已有账号？去登录" else "没有账号？去注册")
            }
            if (isRegister && password != confirm && password.isNotEmpty() && confirm.isNotEmpty()) {
                Text("两次输入的密码不一致", color = Red, fontSize = 11.sp)
            }
        }
    }
}
