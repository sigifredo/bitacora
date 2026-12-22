package app.bitacora.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bitacora.AppViewModel
import app.bitacora.BuildConfig
import app.bitacora.R
import app.bitacora.ui.theme.BitacoraTheme

@Composable
fun ErrorDialog(vm: AppViewModel) {
    val message = vm.error ?: return
    AlertDialog(
        onDismissRequest = { vm.error = null },
        confirmButton = { TextButton({ vm.error = null }) { Text("Cerrar") } },
        text = { Text(message) },
    )
}

@Composable
fun LoginScreen(vm: AppViewModel) {
    var server by rememberSaveable { mutableStateOf(vm.api.serverUrl) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.ic_bitacora_mark), contentDescription = null, modifier = Modifier.size(64.dp).align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(12.dp))
        Text("Bitácora", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            server, { server = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Servidor") }, placeholder = { Text("https://midominio.com/bitacora") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, shape = MaterialTheme.shapes.small, label = { Text("Usuario") })
        OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text("Contraseña") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Button(
            { vm.login(server, username.trim(), password) },
            Modifier.fillMaxWidth().padding(top = 16.dp),
            enabled = !vm.loading && server.isNotBlank() && username.isNotBlank() && password.isNotEmpty(),
        ) { Text(if (vm.loading) "Entrando…" else "Entrar") }
        Text(
            "v${BuildConfig.VERSION_NAME}", Modifier.fillMaxWidth().padding(top = 24.dp), textAlign = TextAlign.Center,
            color = BitacoraTheme.colors.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp,
        )
    }
}
