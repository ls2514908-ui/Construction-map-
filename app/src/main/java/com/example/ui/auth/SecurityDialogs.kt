package com.example.ui.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun PasswordRecoveryDialog(
    savedEmail: String,
    biometricAvailable: Boolean,
    onResetPassword: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var identityVerified by remember { mutableStateOf(false) }
    var verificationMethod by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureSurface,
        icon = {
            Icon(
                imageVector = if (identityVerified) Icons.Rounded.LockOpen else Icons.Rounded.LockReset,
                contentDescription = null,
                tint = CopperPrimary
            )
        },
        title = {
            Text(
                text = if (identityVerified) "Crea tu nueva contraseña" else "Recuperar contraseña",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = GraphiteDeep
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!identityVerified) {
                    Text(
                        text = if (savedEmail.isNotBlank()) {
                            "Confirma tu identidad para restablecer la clave de acceso de $savedEmail."
                        } else {
                            "Confirma tu identidad para restablecer tu clave de acceso guardada en este dispositivo."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = GraphiteMuted
                    )

                    if (biometricAvailable) {
                        Button(
                            onClick = {
                                errorMessage = null
                                promptBiometricAuth(
                                    context = context,
                                    title = "Verificar identidad",
                                    subtitle = "Usa tu huella para recuperar tu contraseña",
                                    negativeButtonText = "Cancelar",
                                    onSuccess = {
                                        identityVerified = true
                                        verificationMethod = "Huella digital verificada"
                                    },
                                    onError = { err -> errorMessage = err }
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("recover_verify_biometric_button")
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Verificar con huella digital")
                        }
                    }

                    Button(
                        onClick = {
                            if (isVerifying) return@Button
                            errorMessage = null
                            isVerifying = true
                            scope.launch {
                                when (val result = signInWithGoogleInteractive(context)) {
                                    is GoogleAuthResult.Success -> {
                                        isVerifying = false
                                        identityVerified = true
                                        verificationMethod = "Cuenta Google verificada (${result.user.email.orEmpty()})"
                                    }
                                    GoogleAuthResult.Cancelled -> {
                                        isVerifying = false
                                    }
                                    is GoogleAuthResult.Error -> {
                                        isVerifying = false
                                        errorMessage = result.message
                                    }
                                }
                            }
                        },
                        enabled = !isVerifying,
                        colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("recover_verify_google_button")
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isVerifying) "Verificando Google..." else "Verificar con mi cuenta Google")
                    }

                    Surface(
                        color = LimestoneBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Nota: Esta clave protege tu acceso rápido cifrado con Android Keystore. Los correos de restablecimiento por servidor requieren activar Email/Password en Firebase Console.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    Surface(
                        color = EmeraldContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldVerified,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = verificationMethod,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = EmeraldVerified
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it; errorMessage = null },
                        label = { Text("Nueva contraseña (mín. 6 caracteres)") },
                        singleLine = true,
                        visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPasswords = !showPasswords }) {
                                Icon(
                                    imageVector = if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPasswords) "Ocultar contraseña" else "Ver contraseña"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recover_new_password_input")
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; errorMessage = null },
                        label = { Text("Confirmar nueva contraseña") },
                        singleLine = true,
                        visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recover_confirm_password_input")
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AlertCrimson
                    )
                }
            }
        },
        confirmButton = {
            if (identityVerified) {
                Button(
                    onClick = {
                        when {
                            newPassword.length < 6 -> errorMessage = "La contraseña debe tener al menos 6 caracteres."
                            newPassword != confirmPassword -> errorMessage = "Las contraseñas no coinciden."
                            else -> onResetPassword(newPassword)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("recover_save_password_button")
                ) {
                    Text("Guardar nueva clave")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun ChangePasswordDialog(
    hasExistingPassword: Boolean,
    biometricAvailable: Boolean,
    onVerifyCurrent: (String) -> Boolean,
    onSaveNewPassword: (String) -> Unit,
    onForgotPasswordClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var currentPassword by remember { mutableStateOf("") }
    var currentVerifiedByBiometric by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureSurface,
        icon = {
            Icon(Icons.Rounded.Key, contentDescription = null, tint = CopperPrimary)
        },
        title = {
            Text(
                text = if (hasExistingPassword) "Modificar contraseña" else "Configurar contraseña",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = GraphiteDeep
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasExistingPassword && !currentVerifiedByBiometric) {
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it; errorMessage = null },
                        label = { Text("Contraseña actual") },
                        singleLine = true,
                        visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("change_current_password_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (biometricAvailable) {
                            TextButton(
                                onClick = {
                                    promptBiometricAuth(
                                        context = context,
                                        title = "Confirmar con huella",
                                        subtitle = "Valida tu identidad para cambiar tu clave",
                                        negativeButtonText = "Usar clave actual",
                                        onSuccess = {
                                            currentVerifiedByBiometric = true
                                            errorMessage = null
                                        },
                                        onError = { errorMessage = it }
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Usar huella")
                            }
                        }
                        TextButton(
                            onClick = onForgotPasswordClick,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("¿La olvidaste?", color = CopperDark)
                        }
                    }
                } else if (currentVerifiedByBiometric) {
                    Surface(
                        color = EmeraldContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "✓ Identidad confirmada con huella digital",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = EmeraldVerified,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it; errorMessage = null },
                    label = { Text("Nueva contraseña (mín. 6 caracteres)") },
                    singleLine = true,
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPasswords) "Ocultar contraseña" else "Ver contraseña"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_new_password_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; errorMessage = null },
                    label = { Text("Confirmar nueva contraseña") },
                    singleLine = true,
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_confirm_password_input")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AlertCrimson
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        hasExistingPassword && !currentVerifiedByBiometric && !onVerifyCurrent(currentPassword) ->
                            errorMessage = "La contraseña actual no es correcta."
                        newPassword.length < 6 ->
                            errorMessage = "La nueva contraseña debe tener al menos 6 caracteres."
                        newPassword != confirmPassword ->
                            errorMessage = "Las contraseñas no coinciden."
                        else -> onSaveNewPassword(newPassword)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("change_save_password_button")
            ) {
                Text("Guardar", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}
