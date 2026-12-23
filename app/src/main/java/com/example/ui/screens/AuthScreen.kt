package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SaltilloZone
import com.example.data.model.Trade
import com.example.data.model.VehicleType
import com.example.data.remote.AccountType
import com.example.data.remote.PendingProfileOnboarding
import com.example.security.AppLockVault
import com.example.ui.auth.BiometricAvailability
import com.example.ui.auth.GoogleAuthResult
import com.example.ui.auth.PasswordRecoveryDialog
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.checkBiometricAvailability
import com.example.ui.auth.promptBiometricAuth
import com.example.ui.auth.signInWithGoogleInteractive
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    zones: List<SaltilloZone>,
    onAuthenticated: (PendingProfileOnboarding) -> Unit,
    modifier: Modifier = Modifier,
    onExploreMapPreview: (() -> Unit)? = null,
    applySafeInsets: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vault = remember(context) { AppLockVault(context) }
    var lockStatus by remember { mutableStateOf(vault.getStatus()) }
    val biometricAvailability = remember(context) { checkBiometricAvailability(context) }
    val biometricReady = biometricAvailability == BiometricAvailability.Available

    var selectedType by remember {
        mutableStateOf(
            if (lockStatus.rememberCredentials) lockStatus.savedAccountType else AccountType.CLIENTE
        )
    }
    var fullName by remember { mutableStateOf("") }
    var businessName by remember { mutableStateOf("") }
    var contactEmail by remember {
        mutableStateOf(if (lockStatus.rememberCredentials) lockStatus.savedEmail else "")
    }
    var phone by remember { mutableStateOf("") }
    var appPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var savePasswordToggle by remember { mutableStateOf(lockStatus.rememberCredentials || lockStatus.hasPassword) }
    var enableBiometricToggle by remember { mutableStateOf(lockStatus.biometricEnabled && biometricReady) }
    var selectedTrade by remember { mutableStateOf(Trade.ALBANILERIA) }
    var selectedVehicle by remember { mutableStateOf(VehicleType.PICKUP_VAN) }
    var selectedZoneId by remember { mutableStateOf(zones.firstOrNull()?.id ?: "z_sanpatricio") }

    var showRecoveryDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val selectedZone = zones.firstOrNull { it.id == selectedZoneId }

    fun buildOnboarding(): PendingProfileOnboarding = PendingProfileOnboarding(
        accountType = selectedType,
        contactEmail = contactEmail.trim(),
        phone = phone.trim(),
        fullName = fullName.trim(),
        businessName = businessName.trim(),
        trade = if (selectedType == AccountType.ARQUITECTO) Trade.ARQUITECTURA else selectedTrade,
        vehicle = selectedVehicle,
        zoneId = selectedZone?.id ?: "z_sanpatricio",
        zoneName = selectedZone?.name ?: "San Patricio"
    )

    fun persistLocalSecurity(emailFallback: String) {
        val effectiveEmail = contactEmail.trim().ifBlank { emailFallback }
        if (savePasswordToggle && appPassword.length >= 6) {
            vault.savePassword(
                email = effectiveEmail,
                password = appPassword,
                remember = true,
                enableBiometric = enableBiometricToggle && biometricReady,
                accountType = selectedType
            )
        } else {
            vault.updateEmailAndType(
                email = effectiveEmail,
                accountType = selectedType,
                remember = savePasswordToggle
            )
            if (biometricReady && enableBiometricToggle) {
                vault.setBiometricEnabled(true)
            }
        }
        lockStatus = vault.getStatus()
    }

    fun signInAfterQuickUnlock() {
        scope.launch {
            isLoading = true
            errorMessage = null
            val silent = attemptAutoSignIn(context)
            val result = if (silent is GoogleAuthResult.Success) silent else signInWithGoogleInteractive(context)
            isLoading = false
            when (result) {
                is GoogleAuthResult.Success -> onAuthenticated(buildOnboarding())
                GoogleAuthResult.Cancelled -> Unit
                is GoogleAuthResult.Error -> errorMessage = result.message
            }
        }
    }

    // Keep returning Firebase sessions signed in via MainActivity; let new users pick Cliente or
    // Contratista explicitly here so CredentialManager's HiddenActivity never interrupts launch preview.

    Scaffold(
        containerColor = GraphiteDeep,
        contentWindowInsets = if (applySafeInsets) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Brand header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CopperPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = "Construction Map",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CONSTRUCTION MAP",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "Piloto Saltillo, Coahuila · Perfiles separados",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB5BDC7)
                    )
                }
                if (onExploreMapPreview != null) {
                    TextButton(
                        onClick = onExploreMapPreview,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("auth_back_to_map_button")
                    ) {
                        Text("Ver mapa", color = AmberHighlight)
                    }
                }
            }

            // Quick Fingerprint Unlock Card (shown when biometric is enabled on this device)
            if (biometricReady && lockStatus.biometricEnabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmeraldVerified.copy(alpha = 0.2f),
                    border = BorderStroke(1.5.dp, EmeraldBright),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(EmeraldVerified),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = "Huella digital",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Acceso rápido con huella",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = lockStatus.savedEmail.ifBlank { "Desbloquea tu perfil ${lockStatus.savedAccountType.shortLabel}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD6EADF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                errorMessage = null
                                promptBiometricAuth(
                                    context = context,
                                    title = "Entrar a Construction Map",
                                    subtitle = "Confirma tu huella digital para acceder",
                                    negativeButtonText = "Usar Google o clave",
                                    onSuccess = {
                                        statusMessage = "Huella verificada"
                                        signInAfterQuickUnlock()
                                    },
                                    onError = { err -> errorMessage = err }
                                )
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldBright),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("biometric_quick_login_button")
                        ) {
                            Text("Entrar", color = Color.White)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Elige tu perfil para entrar",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    text = "Tu menú y herramientas cambian por completo según seas Cliente o Contratista / Empresa.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC4CCD6)
                )
            }

            // Profile Type Cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileChoiceCard(
                    title = "Soy Cliente",
                    subtitle = "Mapa de especialistas, mis obras, pagos y seguimiento sin herramientas internas de cotización.",
                    badge = "Menú: Mapa · Obras · Perfiles · Mi Perfil",
                    icon = Icons.Rounded.HomeWork,
                    selected = selectedType == AccountType.CLIENTE,
                    accentColor = EmeraldVerified,
                    testTag = "auth_role_client",
                    onClick = { selectedType = AccountType.CLIENTE }
                )
                ProfileChoiceCard(
                    title = "Soy Contratista / Empresa",
                    subtitle = "Despacho en mapa, vehículo real, cotizador con tabulador piso, Reels y estadísticas de negocio.",
                    badge = "Menú: Despacho · Obras · Cotizar · Estudio · Perfil",
                    icon = Icons.Rounded.Engineering,
                    selected = selectedType == AccountType.CONTRATISTA,
                    accentColor = CopperPrimary,
                    testTag = "auth_role_contractor",
                    onClick = { selectedType = AccountType.CONTRATISTA }
                )
                ProfileChoiceCard(
                    title = "Soy Arquitecto / Especialista",
                    subtitle = "Levantamiento técnico, planos, supervisión y cotización profesional por hora o proyecto.",
                    badge = "Menú: Despacho · Obras · Cotizar · Estudio · Perfil",
                    icon = Icons.Rounded.Architecture,
                    selected = selectedType == AccountType.ARQUITECTO,
                    accentColor = AgendaBlue,
                    testTag = "auth_role_architect",
                    onClick = {
                        selectedType = AccountType.ARQUITECTO
                        selectedTrade = Trade.ARQUITECTURA
                    }
                )
            }

            // Contact + Password + Biometric Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PureSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Badge,
                            contentDescription = null,
                            tint = CopperDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (selectedType.isContractorSide) {
                                "Datos de empresa, clave y huella"
                            } else {
                                "Datos de cliente, clave y huella"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteDeep
                        )
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Nombre completo") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_fullname_input")
                    )

                    AnimatedVisibility(visible = selectedType.isContractorSide) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = businessName,
                                onValueChange = { businessName = it },
                                label = { Text("Nombre comercial o empresa") },
                                leadingIcon = { Icon(Icons.Rounded.Business, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_business_input")
                            )
                            Text(
                                text = "Vehículo de trabajo",
                                style = MaterialTheme.typography.labelMedium,
                                color = GraphiteMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VehicleType.entries.forEach { vehicle ->
                                    FilterChip(
                                        selected = selectedVehicle == vehicle,
                                        onClick = { selectedVehicle = vehicle },
                                        label = {
                                            Text(
                                                text = vehicle.shortLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("auth_vehicle_${vehicle.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = contactEmail,
                        onValueChange = { contactEmail = it },
                        label = {
                            Text(
                                if (selectedType.isContractorSide) {
                                    "Correo de empresa (opcional)"
                                } else {
                                    "Correo de contacto (opcional)"
                                }
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input")
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == ' ' || ch == '+' || ch == '-' } },
                        label = { Text("Teléfono / WhatsApp (ej. 844 123 4567)") },
                        leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_phone_input")
                    )

                    // Local Encrypted Password Field
                    OutlinedTextField(
                        value = appPassword,
                        onValueChange = { appPassword = it; errorMessage = null },
                        label = {
                            Text(
                                if (lockStatus.hasPassword) "Contraseña guardada (para desbloquear)"
                                else "Crear contraseña de acceso rápido (mín. 6)"
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Ocultar contraseña" else "Ver contraseña"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input")
                    )

                    // Remember password + Fingerprint toggles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Checkbox(
                                checked = savePasswordToggle,
                                onCheckedChange = { savePasswordToggle = it },
                                modifier = Modifier.testTag("save_password_checkbox")
                            )
                            Text(
                                text = "Guardar contraseña",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = GraphiteDeep
                            )
                        }
                        if (lockStatus.hasPassword) {
                            TextButton(
                                onClick = { showRecoveryDialog = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("forgot_password_button")
                            ) {
                                Text("¿La olvidaste?", color = CopperDark)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = if (biometricReady) EmeraldVerified else GraphiteMuted
                            )
                            Column {
                                Text(
                                    text = "Activar acceso con huella",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = GraphiteDeep
                                )
                                Text(
                                    text = when (biometricAvailability) {
                                        BiometricAvailability.Available -> "Sensor listo en este dispositivo"
                                        BiometricAvailability.NotEnrolled -> "Registra una huella en Ajustes del teléfono"
                                        BiometricAvailability.Unavailable -> "Sin sensor biométrico disponible"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GraphiteMuted
                                )
                            }
                        }
                        Switch(
                            checked = enableBiometricToggle && biometricReady,
                            enabled = biometricReady,
                            onCheckedChange = { enableBiometricToggle = it },
                            modifier = Modifier.testTag("auth_biometric_switch")
                        )
                    }

                    if (lockStatus.hasPassword) {
                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                if (vault.verifyPassword(appPassword)) {
                                    statusMessage = "Contraseña verificada"
                                    signInAfterQuickUnlock()
                                } else {
                                    errorMessage = "Contraseña incorrecta. Usa '¿La olvidaste?' para recuperarla o modificarla."
                                }
                            },
                            enabled = !isLoading && appPassword.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("unlock_with_password_button")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Entrar con mi contraseña guardada")
                        }
                    }

                    // Honest note about Google Sign-In + local Keystore vault
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LimestoneBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = EmeraldVerified,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = "Tu contraseña y huella se cifran en este dispositivo con Android Keystore (nunca en texto plano). La sesión en la nube usa tu cuenta Google; los correos automáticos de contraseña requieren activar Email/Password en Firebase Console.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GraphiteMuted
                            )
                        }
                    }

                    if (statusMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = EmeraldVerified,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AlertCrimsonContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AlertCrimson,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isLoading) return@Button
                            errorMessage = null
                            if (savePasswordToggle && appPassword.isNotEmpty() && appPassword.length < 6) {
                                errorMessage = "La contraseña debe tener al menos 6 caracteres."
                                return@Button
                            }
                            isLoading = true
                            scope.launch {
                                when (val result = signInWithGoogleInteractive(context)) {
                                    is GoogleAuthResult.Success -> {
                                        persistLocalSecurity(result.user.email.orEmpty())
                                        isLoading = false
                                        onAuthenticated(buildOnboarding())
                                    }
                                    GoogleAuthResult.Cancelled -> {
                                        isLoading = false
                                    }
                                    is GoogleAuthResult.Error -> {
                                        isLoading = false
                                        errorMessage = result.message
                                    }
                                }
                            }
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GraphiteDeep,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Conectando con Google...")
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "G",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = GraphiteDeep
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Continuar con Google como ${selectedType.shortLabel}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        PasswordRecoveryDialog(
            savedEmail = lockStatus.savedEmail.ifBlank { contactEmail },
            biometricAvailable = biometricReady,
            onResetPassword = { newPwd ->
                vault.resetPassword(newPwd)
                appPassword = newPwd
                lockStatus = vault.getStatus()
                showRecoveryDialog = false
                errorMessage = null
                statusMessage = "Contraseña actualizada y guardada de forma segura."
            },
            onDismiss = { showRecoveryDialog = false }
        )
    }
}

@Composable
private fun ProfileChoiceCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) GraphiteSurface else Color(0xFF1F252B),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else Color(0xFF313942)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) accentColor else Color(0xFF2B323A)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Seleccionado",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFC0C8D2)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) Color.White else accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
