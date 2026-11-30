package com.example.mockup_mobapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.mockup_mobapp.data.remote.AuthService
import com.example.mockup_mobapp.data.remote.supabase
import com.example.mockup_mobapp.ui.components.AppCard
import io.github.jan.supabase.compose.auth.composable.rememberSignInWithGoogle
import io.github.jan.supabase.compose.auth.composeAuth
import kotlinx.coroutines.launch

@Composable
fun AuthScreen() {
    val authService = remember { AuthService() }
    val coroutineScope = rememberCoroutineScope()
    val googleAuthState = supabase.composeAuth.rememberSignInWithGoogle()

    var isRegistering by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var messageIsError by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        "SIT",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    "Lost & Found",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "SIT Department",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (isRegistering) "Create your account" else "Welcome back",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            if (isRegistering) {
                                "Register to report found items and track claims."
                            } else {
                                "Sign in to continue to Lost & Found."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isRegistering) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Full name") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            )
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email address") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Next
                        )
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(onClick = { passwordVisible = !passwordVisible }) {
                                Text(if (passwordVisible) "Hide" else "Show")
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Done
                        )
                    )

                    Button(
                        onClick = {
                            message = ""
                            messageIsError = false
                            if (
                                email.isBlank() || password.isBlank() ||
                                (isRegistering && fullName.isBlank())
                            ) {
                                message = "Please complete all required fields."
                                messageIsError = true
                                return@Button
                            }

                            coroutineScope.launch {
                                isSubmitting = true
                                try {
                                    if (isRegistering) {
                                        authService.register(
                                            fullName = fullName.trim(),
                                            email = email.trim(),
                                            password = password
                                        )
                                        message = "Registration successful. Check your email to confirm your account."
                                    } else {
                                        authService.login(
                                            email = email.trim(),
                                            password = password
                                        )
                                        message = "Sign-in successful."
                                    }
                                } catch (_: Exception) {
                                    message = if (isRegistering) {
                                        "Unable to create your account. Check your details and try again."
                                    } else {
                                        "Unable to sign in. Check your email and password, then try again."
                                    }
                                    messageIsError = true
                                } finally {
                                    isSubmitting = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSubmitting
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            when {
                                isSubmitting -> if (isRegistering) "Creating account…" else "Signing in…"
                                isRegistering -> "Create account"
                                else -> "Sign in"
                            }
                        )
                    }

                    if (message.isNotBlank()) {
                        Text(
                            message,
                            color = if (messageIsError) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    HorizontalDivider()
                    OutlinedButton(
                        onClick = { googleAuthState.startFlow() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSubmitting
                    ) {
                        Text("Continue with Google")
                    }
                }
            }

            TextButton(
                onClick = {
                    isRegistering = !isRegistering
                    message = ""
                    messageIsError = false
                },
                enabled = !isSubmitting
            ) {
                Text(
                    if (isRegistering) "Already have an account? Sign in"
                    else "New to Lost & Found? Create an account"
                )
            }
        }
    }
}
