package com.daybook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel

@Composable
fun SignIn(m: MainViewModel) {
    val p = LocalPalette.current
    var create by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }

    var show by remember { mutableStateOf(false) }

    @Composable
    fun field(value: String, label: String, type: KeyboardType, onChange: (String) -> Unit) = OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(bottom = 10.dp), label = { T(label, 12, color = p.sub) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (type == KeyboardType.Password && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (type != KeyboardType.Password) null else {
            {
                IconButton(onClick = { show = !show }) {
                    Icon(if (show) Icons.EyeOff else Icons.Eye, if (show) "Hide password" else "Show password", tint = p.sub)
                }
            }
        },
    )

    Column(
        Modifier.fillMaxSize().background(p.bg).systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        T("Daybook", 44, 600, family = p.heading)
        T(if (create) "Start your journal" else "Welcome back", 15, color = p.sub)
        Spacer(Modifier.height(28.dp))
        field(email, "Email or username", KeyboardType.Email) { email = it }
        field(password, "Password", KeyboardType.Password) { password = it }
        if (create) field(code, "Invite code", KeyboardType.Ascii) { code = it }
        if (m.authError.isNotEmpty()) T(m.authError, 13, 600, p.accent, modifier = Modifier.padding(bottom = 8.dp))
        Button(
            onClick = { m.signIn(email, password, code, create) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !m.busy && email.isNotBlank() && password.length >= 8 && (!create || code.isNotBlank()),
        ) { T(if (m.busy) "Please wait…" else if (create) "Create account" else "Sign in", 15, 700, p.onAccent) }
        TextButton(onClick = { create = !create; m.authError = "" }) {
            T(if (create) "I already have an account" else "Create an account", 13)
        }
    }
}

@Composable
fun Conflict(m: MainViewModel) {
    if (m.cloudCopy == null) return
    AlertDialog(
        onDismissRequest = {},
        title = { T("Two copies of your journal", 19, 600, family = LocalPalette.current.heading) },
        text = { T("This phone and your account hold different data. Which one should be kept?") },
        confirmButton = { TextButton(onClick = { m.resolveConflict(false) }) { T("Keep this phone", 14, 700) } },
        dismissButton = { TextButton(onClick = { m.resolveConflict(true) }) { T("Use cloud copy", 14, 700) } },
    )
}
