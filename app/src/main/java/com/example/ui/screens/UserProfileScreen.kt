package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MediaPostType
import com.example.data.model.SaltilloZone
import com.example.data.model.SyncState
import com.example.data.model.Trade
import com.example.data.model.UserMediaPost
import com.example.data.model.VehicleType
import com.example.data.remote.AccountType
import com.example.data.remote.RoleProfileDoc
import com.example.data.remote.UserAccountDoc
import com.example.security.AppLockVault
import com.example.ui.auth.BiometricAvailability
import com.example.ui.auth.ChangePasswordDialog
import com.example.ui.auth.PasswordRecoveryDialog
import com.example.ui.auth.checkBiometricAvailability
import com.example.ui.auth.promptBiometricAuth
import com.example.ui.components.ArchitecturalCard
import com.example.ui.components.MediaComposerDialog
import com.example.ui.components.MediaPostViewerDialog
import com.example.ui.components.PersistentMediaImage
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*

@Composable
fun UserProfileScreen(
    account: UserAccountDoc?,
    profiles: Map<AccountType, RoleProfileDoc>,
    localProfilePhotoPaths: Map<AccountType, String>,
    activeType: AccountType,
    googleEmail: String,
    zones: List<SaltilloZone>,
    isSaving: Boolean,
    clientJobsCount: Int,
    clientCashBlocked: Boolean,
    userPosts: List<UserMediaPost>,
    isMediaUploading: Boolean,
    mediaUploadProgress: Float,
    mediaErrorMessage: String?,
    profilePhotoError: String?,
    onClearMediaErrors: () -> Unit,
    onSaveProfile: (RoleProfileDoc) -> Unit,
    onUploadProfilePhoto: (RoleProfileDoc, String) -> Unit,
    onPublishMediaPost: (MediaPostType, String, String, String, Boolean, (Boolean) -> Unit) -> Unit,
    onDeleteMediaPost: (UserMediaPost) -> Unit,
    onSwitchProfileType: (AccountType) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentProfile = profiles[activeType] ?: RoleProfileDoc(
        profileType = activeType.name,
        googleEmail = googleEmail,
        contactEmail = account?.contactEmail.orEmpty().ifBlank { googleEmail },
        phone = account?.phone.orEmpty(),
        fullName = account?.displayName.orEmpty(),
        zoneId = account?.zoneId ?: "z_sanpatricio",
        zoneName = account?.zoneName ?: "San Patricio",
        photoUrl = account?.photoUrl.orEmpty(),
        followersCount = account?.followersCount ?: 0,
        projectsCount = clientJobsCount
    )

    var fullName by remember(activeType, currentProfile.fullName) { mutableStateOf(currentProfile.fullName) }
    var contactEmail by remember(activeType, currentProfile.contactEmail) { mutableStateOf(currentProfile.contactEmail) }
    var phone by remember(activeType, currentProfile.phone) { mutableStateOf(currentProfile.phone) }
    var businessName by remember(activeType, currentProfile.businessName) { mutableStateOf(currentProfile.businessName) }
    var clabe by remember(activeType, currentProfile.clabe) { mutableStateOf(currentProfile.clabe) }
    var bio by remember(activeType, currentProfile.bio) { mutableStateOf(currentProfile.bio) }
    var selectedTrade by remember(activeType, currentProfile.trade) { mutableStateOf(currentProfile.tradeEnum) }
    var selectedVehicle by remember(activeType, currentProfile.vehicle) { mutableStateOf(currentProfile.vehicleEnum) }
    var selectedZoneId by remember(activeType, currentProfile.zoneId) { mutableStateOf(currentProfile.zoneId) }

    val localPhotoPath = localProfilePhotoPaths[activeType]
    val effectivePhotoUrl = currentProfile.photoUrl.ifBlank { account?.photoUrl.orEmpty() }

    var showEditForm by remember { mutableStateOf(true) }
    var activeMediaTab by remember { mutableStateOf(MediaPostType.POST) }
    var showComposer by remember { mutableStateOf(false) }
    var viewingPost by remember { mutableStateOf<UserMediaPost?>(null) }
    var avatarPickError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val vault = remember(context) { AppLockVault(context) }
    var lockStatus by remember { mutableStateOf(vault.getStatus()) }
    val biometricAvailability = remember(context) { checkBiometricAvailability(context) }
    val biometricReady = biometricAvailability == BiometricAvailability.Available
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var securityNotice by remember { mutableStateOf<String?>(null) }

    val selectedZone = zones.firstOrNull { it.id == selectedZoneId }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            avatarPickError = null
            onClearMediaErrors()
            val draftProfile = currentProfile.copy(
                profileType = activeType.name,
                googleEmail = googleEmail,
                contactEmail = contactEmail.trim(),
                phone = phone.trim(),
                fullName = fullName.trim(),
                businessName = businessName.trim(),
                trade = selectedTrade.name,
                vehicle = selectedVehicle.name,
                zoneId = selectedZone?.id ?: selectedZoneId,
                zoneName = selectedZone?.name ?: currentProfile.zoneName,
                clabe = clabe.trim(),
                bio = bio.trim(),
                profileCompleted = true
            )
            onUploadProfilePhoto(draftProfile, uri.toString())
        }
    }

    val filteredPosts = remember(userPosts, activeMediaTab) {
        userPosts.filter { it.type == activeMediaTab }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Instagram-style Profile Header (Cliente, Contratista, Arquitecto)
        item {
            ArchitecturalCard(
                containerColor = PureSurface,
                borderColor = SubtleOutline
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Circular Editable Avatar
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clickable(enabled = !isSaving) {
                                runCatching {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }.onFailure { err ->
                                    avatarPickError = "No se pudo abrir la galería: ${err.message}"
                                }
                            }
                            .testTag("profile_avatar_picker")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .border(
                                    2.5.dp,
                                    if (activeType == AccountType.CLIENTE) EmeraldVerified else CopperPrimary,
                                    CircleShape
                                )
                                .background(SoftStoneSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            if (effectivePhotoUrl.isNotBlank() || !localPhotoPath.isNullOrBlank()) {
                                PersistentMediaImage(
                                    mediaUrl = effectivePhotoUrl,
                                    localPath = localPhotoPath,
                                    resKey = if (activeType == AccountType.ARQUITECTO) "architect" else "masonry",
                                    contentDescription = "Foto de perfil de ${fullName.ifBlank { activeType.shortLabel }}",
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = when (activeType) {
                                        AccountType.CLIENTE -> Icons.Rounded.Person
                                        AccountType.CONTRATISTA -> Icons.Rounded.Engineering
                                        AccountType.ARQUITECTO -> Icons.Rounded.Architecture
                                    },
                                    contentDescription = activeType.label,
                                    tint = if (activeType == AccountType.CLIENTE) EmeraldVerified else CopperPrimary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                        Surface(
                            color = CopperPrimary,
                            shape = CircleShape,
                            border = BorderStroke(2.dp, PureSurface),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = "Cambiar foto de perfil",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Instagram-style counters
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IgCounterCell("${userPosts.size}", "Publicaciones")
                        IgCounterCell("${maxOf(currentProfile.projectsCount, clientJobsCount)}", "Proyectos")
                        IgCounterCell("${currentProfile.followersCount}", "Seguidores")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Name / Business + Role Badge + Bio + Contact Info
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (activeType.isContractorSide && businessName.isNotBlank()) {
                            businessName
                        } else {
                            fullName.ifBlank { account?.displayName.orEmpty().ifBlank { "Mi Perfil" } }
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = GraphiteDeep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusBadge(
                        text = activeType.shortLabel,
                        containerColor = if (activeType == AccountType.CLIENTE) EmeraldVerified else CopperPrimary,
                        contentColor = Color.White,
                        icon = Icons.Rounded.Verified
                    )
                }
                if (activeType.isContractorSide && fullName.isNotBlank() && businessName.isNotBlank()) {
                    Text(
                        text = "$fullName · ${selectedTrade.label}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = CopperDark
                    )
                }
                if (bio.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = GraphiteDeep
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(
                        selectedZone?.name?.takeIf { it.isNotBlank() }?.let { "$it, Saltillo" },
                        phone.takeIf { it.isNotBlank() }?.let { "Tel. $it" },
                        contactEmail.ifBlank { googleEmail }.takeIf { it.isNotBlank() }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted
                )

                val photoErr = avatarPickError ?: profilePhotoError
                if (!photoErr.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = AlertCrimsonContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_photo_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(16.dp))
                            Text(
                                text = photoErr,
                                style = MaterialTheme.typography.labelSmall,
                                color = AlertCrimson,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    avatarPickError = null
                                    onClearMediaErrors()
                                }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar aviso", tint = AlertCrimson, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Instagram-style action buttons: Editar perfil | Subir contenido
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showEditForm = !showEditForm },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("toggle_edit_profile_button")
                    ) {
                        Icon(
                            if (showEditForm) Icons.Rounded.ExpandLess else Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (showEditForm) "Ocultar edición" else "Editar perfil")
                    }
                    Button(
                        onClick = {
                            onClearMediaErrors()
                            showComposer = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("profile_upload_media_button")
                    ) {
                        Icon(Icons.Rounded.AddBox, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Subir")
                    }
                }
            }
        }

        // Media Grid Section (Publicaciones | Videos | Reels)
        item {
            ArchitecturalCard {
                TabRow(
                    selectedTabIndex = activeMediaTab.ordinal,
                    containerColor = SoftStoneSurface,
                    contentColor = CopperPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                ) {
                    MediaPostType.entries.forEach { type ->
                        val count = userPosts.count { it.type == type }
                        Tab(
                            selected = activeMediaTab == type,
                            onClick = { activeMediaTab = type },
                            text = {
                                Text(
                                    text = "${type.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("profile_media_tab_${type.name.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (!mediaErrorMessage.isNullOrBlank()) {
                    Surface(
                        color = WarningAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag("profile_media_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                            Text(
                                text = mediaErrorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = GraphiteDeep,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearMediaErrors) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar aviso", tint = GraphiteDeep, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (filteredPosts.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when (activeMediaTab) {
                                MediaPostType.POST -> Icons.Rounded.PhotoLibrary
                                MediaPostType.VIDEO -> Icons.Rounded.Videocam
                                MediaPostType.REEL -> Icons.Rounded.MovieCreation
                            },
                            contentDescription = null,
                            tint = GraphiteMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Aún no tienes ${activeMediaTab.label.lowercase()}",
                            style = MaterialTheme.typography.titleSmall,
                            color = GraphiteDeep
                        )
                        Text(
                            text = "Toca \"Subir\" para compartir fotos, videos o reels de tus obras.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                } else {
                    // 3-column Instagram grid
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        filteredPosts.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                rowItems.forEach { post ->
                                    MediaGridTile(
                                        post = post,
                                        onClick = { viewingPost = post },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Client-only trust summary
        if (activeType == AccountType.CLIENTE) {
            item {
                ArchitecturalCard {
                    Text(
                        text = "Resumen de tu cuenta Cliente",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = GraphiteDeep
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LimestoneBg,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Obras / visitas", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                                Text(
                                    "$clientJobsCount",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = GraphiteDeep
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (clientCashBlocked) AlertCrimsonContainer else EmeraldContainer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Pago en efectivo", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                                Text(
                                    if (clientCashBlocked) "Restringido" else "Habilitado",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (clientCashBlocked) AlertCrimson else EmeraldVerified
                                )
                            }
                        }
                    }
                }
            }
        }

        // Editable Profile Form (All 3 roles: Cliente, Contratista, Arquitecto)
        item {
            AnimatedVisibility(visible = showEditForm) {
                ArchitecturalCard {
                    Text(
                        text = when (activeType) {
                            AccountType.CLIENTE -> "Editar datos de Cliente"
                            AccountType.CONTRATISTA -> "Editar datos de Contratista / Empresa"
                            AccountType.ARQUITECTO -> "Editar datos de Arquitecto / Especialista"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = GraphiteDeep
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Nombre completo") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_fullname_input")
                        )

                        if (activeType.isContractorSide) {
                            OutlinedTextField(
                                value = businessName,
                                onValueChange = { businessName = it },
                                label = { Text("Razón social / Nombre de empresa") },
                                leadingIcon = { Icon(Icons.Rounded.Business, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_business_input")
                            )
                        }

                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it.take(400) },
                            label = { Text("Biografía / descripción corta") },
                            placeholder = {
                                Text(
                                    if (activeType == AccountType.CLIENTE) "Ej. Remodelando mi casa en San Patricio"
                                    else "Especialidad, años de experiencia y garantías"
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_bio_input")
                        )

                        OutlinedTextField(
                            value = contactEmail,
                            onValueChange = { contactEmail = it },
                            label = {
                                Text(
                                    if (activeType.isContractorSide) "Correo de empresa / facturación"
                                    else "Correo electrónico de contacto"
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_email_input")
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == ' ' || ch == '+' || ch == '-' } },
                            label = { Text("Teléfono / WhatsApp") },
                            leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_phone_input")
                        )

                        Text(
                            text = "Colonia / Zona en Saltillo",
                            style = MaterialTheme.typography.labelMedium,
                            color = GraphiteMuted
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            zones.forEach { zone ->
                                FilterChip(
                                    selected = selectedZoneId == zone.id,
                                    onClick = { selectedZoneId = zone.id },
                                    label = { Text(zone.name) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        if (activeType.isContractorSide) {
                            Text(
                                text = "Especialidad principal",
                                style = MaterialTheme.typography.labelMedium,
                                color = GraphiteMuted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Trade.entries.forEach { trade ->
                                    FilterChip(
                                        selected = selectedTrade == trade,
                                        onClick = { selectedTrade = trade },
                                        label = { Text(trade.label) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Vehículo de traslado",
                                style = MaterialTheme.typography.labelMedium,
                                color = GraphiteMuted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VehicleType.entries.forEach { v ->
                                    FilterChip(
                                        selected = selectedVehicle == v,
                                        onClick = { selectedVehicle = v },
                                        label = { Text(v.shortLabel) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = clabe,
                                onValueChange = { clabe = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(22) },
                                label = { Text("CLABE interbancaria (pago directo)") },
                                leadingIcon = { Icon(Icons.Rounded.AccountBalance, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                onSaveProfile(
                                    currentProfile.copy(
                                        profileType = activeType.name,
                                        googleEmail = googleEmail,
                                        contactEmail = contactEmail.trim(),
                                        phone = phone.trim(),
                                        fullName = fullName.trim(),
                                        businessName = businessName.trim(),
                                        trade = selectedTrade.name,
                                        vehicle = selectedVehicle.name,
                                        zoneId = selectedZone?.id ?: selectedZoneId,
                                        zoneName = selectedZone?.name ?: currentProfile.zoneName,
                                        clabe = clabe.trim(),
                                        bio = bio.trim(),
                                        photoUrl = effectivePhotoUrl,
                                        profileCompleted = true
                                    )
                                )
                            },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("save_profile_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Guardando...")
                            } else {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Guardar perfil en Firebase")
                            }
                        }
                    }
                }
            }
        }

        // Separate Profile Switcher (Cliente, Contratista, Arquitecto)
        item {
            ArchitecturalCard {
                Text(
                    text = "Perfiles separados en tu cuenta",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = GraphiteDeep
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Cambia de perfil para usar un menú totalmente distinto según actúes como Cliente, Contratista o Arquitecto.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountType.entries.forEach { type ->
                        val isCurrent = type == activeType
                        val exists = profiles.containsKey(type)
                        Surface(
                            onClick = { if (!isCurrent) onSwitchProfileType(type) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) CopperContainer else LimestoneBg,
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) CopperPrimary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("switch_account_${type.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = when (type) {
                                            AccountType.CLIENTE -> Icons.Rounded.HomeWork
                                            AccountType.CONTRATISTA -> Icons.Rounded.Engineering
                                            AccountType.ARQUITECTO -> Icons.Rounded.Architecture
                                        },
                                        contentDescription = type.label,
                                        tint = if (isCurrent) CopperDark else GraphiteDeep
                                    )
                                    Column {
                                        Text(
                                            text = type.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = GraphiteDeep
                                        )
                                        Text(
                                            text = if (isCurrent) "Activo ahora" else if (exists) "Configurado · tocar para abrir" else "Tocar para crear perfil",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GraphiteMuted
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (isCurrent) Icons.Rounded.CheckCircle else Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = if (isCurrent) CopperPrimary else GraphiteMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // Security & Access card: Fingerprint + Save/Modify/Recover Password
        item {
            ArchitecturalCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = EmeraldVerified)
                    Text(
                        text = "Seguridad, huella y contraseña",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = GraphiteDeep
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Acceso con huella digital",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = GraphiteDeep
                        )
                        Text(
                            text = when (biometricAvailability) {
                                BiometricAvailability.Available -> if (lockStatus.biometricEnabled) "Activado en este dispositivo" else "Disponible para activar"
                                BiometricAvailability.NotEnrolled -> "Registra tu huella en Ajustes del teléfono"
                                BiometricAvailability.Unavailable -> "Dispositivo sin sensor biométrico"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted
                        )
                    }
                    Switch(
                        checked = lockStatus.biometricEnabled && biometricReady,
                        enabled = biometricReady,
                        onCheckedChange = { enable ->
                            if (enable) {
                                promptBiometricAuth(
                                    context = context,
                                    title = "Activar huella digital",
                                    subtitle = "Confirma tu huella para desbloquear tu perfil",
                                    negativeButtonText = "Cancelar",
                                    onSuccess = {
                                        vault.setBiometricEnabled(true)
                                        lockStatus = vault.getStatus()
                                        securityNotice = "Acceso con huella activado."
                                    },
                                    onError = { securityNotice = it }
                                )
                            } else {
                                vault.setBiometricEnabled(false)
                                lockStatus = vault.getStatus()
                                securityNotice = "Acceso con huella desactivado."
                            }
                        },
                        modifier = Modifier.testTag("profile_biometric_switch")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Guardar credenciales de acceso",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = GraphiteDeep
                        )
                        Text(
                            text = "Cifrado local con Android Keystore",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted
                        )
                    }
                    Switch(
                        checked = lockStatus.rememberCredentials,
                        onCheckedChange = { remember ->
                            vault.updateEmailAndType(
                                email = contactEmail.ifBlank { googleEmail },
                                accountType = activeType,
                                remember = remember
                            )
                            lockStatus = vault.getStatus()
                            securityNotice = if (remember) "Credenciales guardadas en bóveda cifrada." else "Recordatorio de credenciales desactivado."
                        },
                        modifier = Modifier.testTag("profile_remember_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showChangePasswordDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("profile_change_password_button")
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (lockStatus.hasPassword) "Modificar clave" else "Crear clave")
                    }
                    OutlinedButton(
                        onClick = { showRecoveryDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("profile_recover_password_button")
                    ) {
                        Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Recuperar")
                    }
                }

                if (!securityNotice.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = securityNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = EmeraldVerified
                    )
                }
            }
        }

        // AI-only governance info (replaces any human admin panel)
        item {
            ArchitecturalCard(
                containerColor = GraphiteDeep,
                borderColor = GraphiteSurface
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AmberHighlight,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Moderación exclusiva por IA",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "No existe perfil de administrador humano. Solo la inteligencia artificial resuelve disputas y apelaciones revisando evidencias de ambas partes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFC4CCD6)
                        )
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cerrar sesión de Google")
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showComposer) {
        MediaComposerDialog(
            initialType = activeMediaTab,
            isUploading = isMediaUploading,
            uploadProgress = mediaUploadProgress,
            errorBanner = mediaErrorMessage,
            onClearError = onClearMediaErrors,
            onPublish = { type, title, desc, uri, isVid ->
                onPublishMediaPost(type, title, desc, uri, isVid) { saved ->
                    if (saved) {
                        activeMediaTab = type
                        showComposer = false
                    }
                }
            },
            onDismiss = { showComposer = false }
        )
    }

    val selectedPost = viewingPost
    if (selectedPost != null) {
        MediaPostViewerDialog(
            post = selectedPost,
            canDelete = true,
            onDelete = {
                onDeleteMediaPost(it)
                viewingPost = null
            },
            onDismiss = { viewingPost = null }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            hasExistingPassword = lockStatus.hasPassword,
            biometricAvailable = biometricReady,
            onVerifyCurrent = { vault.verifyPassword(it) },
            onSaveNewPassword = { newPwd ->
                if (lockStatus.hasPassword) {
                    vault.resetPassword(newPwd)
                } else {
                    vault.savePassword(
                        email = contactEmail.ifBlank { googleEmail },
                        password = newPwd,
                        remember = true,
                        enableBiometric = lockStatus.biometricEnabled,
                        accountType = activeType
                    )
                }
                lockStatus = vault.getStatus()
                showChangePasswordDialog = false
                securityNotice = "Contraseña actualizada correctamente."
            },
            onForgotPasswordClick = {
                showChangePasswordDialog = false
                showRecoveryDialog = true
            },
            onDismiss = { showChangePasswordDialog = false }
        )
    }

    if (showRecoveryDialog) {
        PasswordRecoveryDialog(
            savedEmail = lockStatus.savedEmail.ifBlank { contactEmail.ifBlank { googleEmail } },
            biometricAvailable = biometricReady,
            onResetPassword = { newPwd ->
                vault.resetPassword(newPwd)
                lockStatus = vault.getStatus()
                showRecoveryDialog = false
                securityNotice = "Contraseña recuperada y cifrada con éxito."
            },
            onDismiss = { showRecoveryDialog = false }
        )
    }
}

@Composable
private fun IgCounterCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = GraphiteDeep
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = GraphiteMuted
        )
    }
}

@Composable
fun MediaGridTile(
    post: UserMediaPost,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(if (post.type == MediaPostType.REEL) 0.78f else 1f)
            .clip(RoundedCornerShape(8.dp))
            .background(GraphiteDeep)
            .border(0.5.dp, SubtleOutline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("media_grid_tile_${post.id}")
    ) {
        PersistentMediaImage(
            mediaUrl = post.mediaUrl,
            localPath = post.localPath,
            resKey = post.resKey,
            contentDescription = post.title,
            modifier = Modifier.fillMaxSize()
        )
        if (post.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
        // Sync status dot (green = cloud permanent URL, amber = local fallback)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(if (post.syncState == SyncState.SYNCED) EmeraldVerified else WarningAmber)
                .border(1.dp, Color.White, CircleShape)
        )
        if (post.type != MediaPostType.POST) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
            ) {
                Text(
                    text = post.type.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}
