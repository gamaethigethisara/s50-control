package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.theme.Gradients

@Composable
fun LoginScreen(vm: AppViewModel) {
    var host by remember { mutableStateOf(vm.prefs.host) }
    var user by remember { mutableStateOf(vm.prefs.username) }
    var pass by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(vm.prefs.remember) }
    val canLogin = !vm.loggingIn && pass.isNotEmpty() && user.isNotBlank() && host.isNotBlank()

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(Gradients.Login))) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Router, null, Modifier.size(46.dp), tint = Color.White)
            }
            Spacer(Modifier.height(16.dp))
            Text("S50 Control", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Text("Manage your ZLT S50 4G router", color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(32.dp))

            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                Column(Modifier.padding(22.dp)) {
                    Text("Sign in", style = MaterialTheme.typography.titleLarge)
                    Text("Use the same details as the router's web page.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(18.dp))

                    OutlinedTextField(
                        host, { host = it }, label = { Text("Router address") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Lan, null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        user, { user = it }, label = { Text("Username") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Person, null) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        pass, { pass = it }, label = { Text("Password") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        trailingIcon = {
                            IconButton(onClick = { show = !show }) {
                                Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    if (show) "Hide password" else "Show password")
                            }
                        },
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(rememberMe, { rememberMe = it })
                        Column {
                            Text("Keep me signed in", style = MaterialTheme.typography.bodyMedium)
                            Text("Stored encrypted on this phone", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    vm.loginError?.let {
                        Spacer(Modifier.height(4.dp))
                        ErrorBanner(it, Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { vm.login(host, user, pass, rememberMe) },
                        enabled = canLogin,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        if (vm.loggingIn) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                        else Text("Sign in", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = { vm.startDemo() },
                enabled = !vm.loggingIn,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("Try the demo (no router needed)", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WifiTethering, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Your phone must be connected to the router's Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
            }
            Spacer(Modifier.height(28.dp))
            Text("Developed by Thisara Sandeepa", style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(24.dp))
        }
    }
}
