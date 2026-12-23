package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainUiState

@Composable
fun ProfileReelsScreen(
    state: MainUiState,
    onSelectContractor: (String) -> Unit,
    onWhatsappClick: (String) -> Unit,
    onScheduleVisit: (ContractorProfile) -> Unit,
    onRequestService: (ContractorProfile, String) -> Unit = { _, _ -> },
    onPublishMediaPost: (MediaPostType, String, String, String, Boolean, (Boolean) -> Unit) -> Unit,
    onDeleteMediaPost: (UserMediaPost) -> Unit,
    onClearMediaErrors: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isProMode = state.role != AppRole.CLIENTE
    val pro = state.selectedContractor ?: state.contractors.firstOrNull()
    var subTab by remember(isProMode) { mutableIntStateOf(0) } // 0 = Publicaciones, 1 = Videos, 2 = Reels, 3 = Studio Stats (Pro only)
    var showComposer by remember { mutableStateOf(false) }
    var composerInitialType by remember { mutableStateOf(MediaPostType.REEL) }
    var viewingPost by remember { mutableStateOf<UserMediaPost?>(null) }

    if (pro == null) return

    val userPhotos = remember(state.userPosts) { state.userPosts.filter { it.type == MediaPostType.POST } }
    val userVideos = remember(state.userPosts) { state.userPosts.filter { it.type == MediaPostType.VIDEO } }
    val userReels = remember(state.userPosts) { state.userPosts.filter { it.type == MediaPostType.REEL } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Horizontal quick selector between contractors/architects
        if (state.contractors.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.contractors.forEach { c ->
                        FilterChip(
                            selected = c.id == pro.id,
                            onClick = { onSelectContractor(c.id) },
                            label = { Text(c.businessName.take(18), maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (c.isArchitect) Icons.Rounded.Architecture else Icons.Rounded.Engineering,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        // Profile Header (Instagram + Business Studio aesthetic)
        item {
            ArchitecturalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, if (pro.quarantined) AlertCrimson else EmeraldVerified, CircleShape)
                    ) {
                        ProjectArtwork(
                            resKey = pro.avatarResKey,
                            contentDescription = pro.businessName,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = pro.businessName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = GraphiteDeep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!pro.quarantined) {
                                Icon(Icons.Rounded.Verified, contentDescription = "Verificado", tint = EmeraldVerified, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = "${pro.ownerName} · ${pro.trade.label}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = CopperDark
                        )
                        Text(
                            text = "${pro.zoneName}, Saltillo · Tel. ${pro.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = pro.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GraphiteDeep
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Quick stats row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SoftStoneSurface)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatCell("${pro.portfolio.size + pro.reels.size + state.userPosts.size}", "Posts")
                    StatCell("${pro.completedWorks}", "Obras")
                    StatCell(String.format("%.2f ★", pro.rating), "Reputación")
                    StatCell("${pro.reelViewsTotal / 1000}.${(pro.reelViewsTotal % 1000) / 100}k", "Vistas")
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Giant WhatsApp Directo + Agendar Cita
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onWhatsappClick(pro.id)
                            openWhatsApp(
                                context,
                                pro.whatsappDigits,
                                "Hola ${pro.ownerName}, te contacto desde Construction Map (Saltillo) para cotizar un trabajo de ${pro.trade.label}."
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .heightIn(min = 50.dp)
                            .testTag("whatsapp_direct_button")
                    ) {
                        Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("WhatsApp Directo", maxLines = 1)
                    }
                    if (isProMode) {
                        Button(
                            onClick = { onScheduleVisit(pro) },
                            colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("profile_schedule_button")
                        ) {
                            Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Agendar Cita", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onRequestService(pro, state.selectedZoneId)
                                openWhatsApp(
                                    context,
                                    pro.whatsappDigits,
                                    "Hola ${pro.ownerName}, quiero solicitar un servicio de ${pro.trade.label} en Saltillo desde Construction Map."
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CopperDark),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("profile_request_service_button")
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Solicitar servicio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Visible Upload Error Banner if Firebase Storage / Firestore failed
        if (!state.mediaErrorMessage.isNullOrBlank()) {
            item {
                Surface(
                    color = WarningAmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reels_media_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = state.mediaErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteDeep,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearMediaErrors) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar aviso", tint = GraphiteDeep, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Sub-tabs: Publicaciones | Videos | Reels | (Studio Stats solo Pro)
        item {
            val visibleSubTabs = if (isProMode) {
                listOf(
                    "Publicaciones (${pro.portfolio.size + userPhotos.size})",
                    "Videos (${userVideos.size})",
                    "Reels (${pro.reels.size + userReels.size})",
                    "Studio Stats"
                )
            } else {
                listOf(
                    "Publicaciones (${pro.portfolio.size + userPhotos.size})",
                    "Videos (${userVideos.size})",
                    "Reels (${pro.reels.size + userReels.size})"
                )
            }
            val safeSubTab = subTab.coerceIn(0, visibleSubTabs.lastIndex)
            ScrollableTabRow(
                selectedTabIndex = safeSubTab,
                containerColor = PureSurface,
                contentColor = CopperPrimary,
                edgePadding = 8.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
            ) {
                visibleSubTabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = safeSubTab == idx,
                        onClick = { subTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("profile_subtab_$idx")
                    )
                }
            }
        }

        // Upload CTA on content tabs (accessible to test uploads immediately)
        val activeIdx = if (isProMode) subTab.coerceIn(0, 3) else subTab.coerceIn(0, 2)
        if (activeIdx in 0..2) {
            item {
                OutlinedButton(
                    onClick = {
                        onClearMediaErrors()
                        composerInitialType = when (activeIdx) {
                            0 -> MediaPostType.POST
                            1 -> MediaPostType.VIDEO
                            else -> MediaPostType.REEL
                        }
                        showComposer = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("upload_reel_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        when (activeIdx) {
                            0 -> Icons.Rounded.AddPhotoAlternate
                            1 -> Icons.Rounded.Videocam
                            else -> Icons.Rounded.VideoLibrary
                        },
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when (activeIdx) {
                            0 -> "Publicar foto o avance de obra"
                            1 -> "Subir video (MP4 / WEBM / MOV)"
                            else -> "Subir Reel vertical de obra"
                        }
                    )
                }
            }
        }

        when (activeIdx) {
            0 -> {
                if (userPhotos.isNotEmpty()) {
                    item {
                        Text(
                            text = "Mis publicaciones subidas",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteMuted
                        )
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            userPhotos.chunked(3).forEach { rowItems ->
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
                                    repeat(3 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                if (pro.portfolio.isEmpty() && userPhotos.isEmpty()) {
                    item {
                        EmptySectionCard(
                            icon = Icons.Rounded.PhotoLibrary,
                            title = "Portafolio en construcción",
                            subtitle = "Las obras concluidas con cierre bilateral reciben automáticamente el sello 'Obra Verificada en App'."
                        )
                    }
                } else {
                    items(pro.portfolio, key = { it.id }) { item ->
                        PortfolioCard(
                            item = item,
                            onClick = {
                                viewingPost = UserMediaPost(
                                    id = item.id,
                                    authorName = pro.businessName,
                                    authorRole = if (pro.isArchitect) AppRole.ARQUITECTO else AppRole.CONTRATISTA,
                                    type = MediaPostType.POST,
                                    title = item.title,
                                    description = "Antes: ${item.beforeSummary}\nDespués: ${item.afterSummary}",
                                    mediaUrl = item.mediaUrl.orEmpty(),
                                    localPath = item.customPhotoUri,
                                    resKey = item.imageResKey,
                                    isVideo = item.isVideo,
                                    zoneName = item.zoneName,
                                    syncState = item.syncState,
                                    uploadError = item.uploadError
                                )
                            }
                        )
                    }
                }
            }
            1 -> {
                if (userVideos.isEmpty()) {
                    item {
                        EmptySectionCard(
                            icon = Icons.Rounded.Videocam,
                            title = "Aún no hay videos subidos",
                            subtitle = "Sube recorridos MP4, WEBM o MOV con reproductor integrado (play/pause y volumen)."
                        )
                    }
                } else {
                    items(userVideos, key = { it.id }) { post ->
                        UploadedMediaShowcaseCard(
                            post = post,
                            onClick = { viewingPost = post }
                        )
                    }
                }
            }
            2 -> {
                if (userReels.isNotEmpty()) {
                    items(userReels, key = { it.id }) { post ->
                        UploadedMediaShowcaseCard(
                            post = post,
                            onClick = { viewingPost = post }
                        )
                    }
                }
                if (pro.reels.isEmpty() && userReels.isEmpty()) {
                    item {
                        EmptySectionCard(
                            icon = Icons.Rounded.VideoLibrary,
                            title = "Aún no hay Reels publicados",
                            subtitle = "Comparte avances cortos verticales en Saltillo para aumentar clics a WhatsApp."
                        )
                    }
                } else {
                    items(pro.reels, key = { it.id }) { reel ->
                        ReelShowcaseCard(
                            reel = reel,
                            ownerName = pro.businessName,
                            onClick = {
                                viewingPost = UserMediaPost(
                                    id = reel.id,
                                    authorName = pro.businessName,
                                    authorRole = if (pro.isArchitect) AppRole.ARQUITECTO else AppRole.CONTRATISTA,
                                    type = MediaPostType.REEL,
                                    title = reel.title,
                                    description = "${reel.views} vistas · ${reel.likes} me gusta",
                                    mediaUrl = reel.mediaUrl.orEmpty(),
                                    localPath = reel.customPhotoUri,
                                    resKey = reel.imageResKey,
                                    isVideo = reel.isVideo,
                                    zoneName = reel.zoneName,
                                    durationSec = reel.durationSec,
                                    views = reel.views,
                                    likes = reel.likes,
                                    syncState = reel.syncState,
                                    uploadError = reel.uploadError
                                )
                            }
                        )
                    }
                }
            }
            3 -> {
                item {
                    ArchitecturalCard {
                        RevenueBarChart(metrics = pro.monthlyMetrics)
                    }
                }
                item {
                    ArchitecturalCard {
                        ReputationThermometer(rating = pro.rating, quarantined = pro.quarantined)
                    }
                }
                item {
                    ArchitecturalCard {
                        Text(
                            text = "Conversión Comercial (Studio)",
                            style = MaterialTheme.typography.titleSmall,
                            color = GraphiteDeep
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val totalQuoted = pro.monthlyMetrics.sumOf { it.quotedMxn }
                        val totalClosed = pro.monthlyMetrics.sumOf { it.closedMxn }
                        val closeRate = if (totalQuoted > 0) (totalClosed / totalQuoted * 100).toInt() else 0
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricMiniCard(
                                label = "Cotizado (6 m)",
                                value = formatMxnCompact(totalQuoted),
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniCard(
                                label = "Cerrado (6 m)",
                                value = formatMxnCompact(totalClosed),
                                accent = EmeraldVerified,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniCard(
                                label = "Tasa cierre",
                                value = "$closeRate%",
                                accent = CopperPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Vehículo registrado: ${pro.vehicle.label} (${formatMxnCompact(pro.vehicle.baseFee)} + $${pro.vehicle.perKmRate.toInt()}/km)",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showComposer) {
        MediaComposerDialog(
            initialType = composerInitialType,
            isUploading = state.isMediaUploading,
            uploadProgress = state.mediaUploadProgress,
            errorBanner = state.mediaErrorMessage,
            onClearError = onClearMediaErrors,
            onPublish = { type, title, desc, uri, isVid ->
                onPublishMediaPost(type, title, desc, uri, isVid) { saved ->
                    if (saved) {
                        subTab = when (type) {
                            MediaPostType.POST -> 0
                            MediaPostType.VIDEO -> 1
                            MediaPostType.REEL -> 2
                        }
                        showComposer = false
                    }
                }
            },
            onDismiss = { showComposer = false }
        )
    }

    val selectedPost = viewingPost
    if (selectedPost != null) {
        val isUserOwned = state.userPosts.any { it.id == selectedPost.id }
        MediaPostViewerDialog(
            post = selectedPost,
            canDelete = isUserOwned,
            onDelete = {
                onDeleteMediaPost(it)
                viewingPost = null
            },
            onDismiss = { viewingPost = null }
        )
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = GraphiteDeep)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
    }
}

@Composable
private fun UploadedMediaShowcaseCard(
    post: UserMediaPost,
    onClick: () -> Unit
) {
    ArchitecturalCard {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (post.type == MediaPostType.REEL) 300.dp else 210.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .clickable(onClick = onClick)
        ) {
            if (post.isVideo) {
                VideoReelPlayerView(
                    mediaUrl = post.mediaUrl,
                    localPath = post.localPath,
                    autoPlay = false,
                    looping = post.type == MediaPostType.REEL,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                PersistentMediaImage(
                    mediaUrl = post.mediaUrl,
                    localPath = post.localPath,
                    resKey = post.resKey,
                    contentDescription = post.title,
                    modifier = Modifier.fillMaxSize()
                )
            }
            StatusBadge(
                text = when (post.syncState) {
                    SyncState.SYNCED -> "${post.type.label} · Nube OK"
                    SyncState.PENDING_SYNC -> "${post.type.label} · Pend. Firestore"
                    SyncState.LOCAL_ONLY -> "${post.type.label} · Solo local"
                },
                containerColor = if (post.syncState == SyncState.SYNCED) EmeraldVerified else WarningAmber,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = post.title.ifBlank { post.type.label }, style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        if (post.description.isNotBlank()) {
            Text(text = post.description, style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
        }
        if (!post.uploadError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = post.uploadError, style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
        }
    }
}

@Composable
private fun ReelShowcaseCard(reel: ReelItem, ownerName: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, SubtleOutline, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        PersistentMediaImage(
            mediaUrl = reel.mediaUrl,
            localPath = reel.customPhotoUri,
            resKey = reel.imageResKey,
            contentDescription = reel.title,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                        startY = 180f
                    )
                )
        )
        Surface(
            color = GraphiteDeep.copy(alpha = 0.75f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text("${reel.durationSec}s · ${reel.zoneName}", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(text = ownerName, style = MaterialTheme.typography.labelMedium, color = CopperContainer)
            Text(text = reel.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("👁 ${reel.views} vistas", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f))
                Text("❤ ${reel.likes} me gusta", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f))
            }
        }
    }
}

@Composable
private fun PortfolioCard(item: PortfolioItem, onClick: () -> Unit) {
    ArchitecturalCard(modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            PersistentMediaImage(
                mediaUrl = item.mediaUrl,
                localPath = item.customPhotoUri,
                resKey = item.imageResKey,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize()
            )
            StatusBadge(
                text = if (item.verifiedInApp) "Obra Verificada en App" else "Foto de Referencia",
                containerColor = if (item.verifiedInApp) EmeraldVerified else GraphiteDeep.copy(alpha = 0.8f),
                contentColor = Color.White,
                icon = if (item.verifiedInApp) Icons.Rounded.Verified else Icons.Rounded.Photo,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = item.title, style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        Text(text = "${item.zoneName}, Saltillo · ${item.projectDate}", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SoftStoneSurface)
                    .padding(8.dp)
            ) {
                Text("ANTES", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = GraphiteMuted)
                Text(item.beforeSummary, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(EmeraldContainer)
                    .padding(8.dp)
            ) {
                Text("DESPUÉS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = EmeraldVerified)
                Text(item.afterSummary, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
            }
        }
    }
}

@Composable
private fun MetricMiniCard(
    label: String,
    value: String,
    accent: Color = GraphiteDeep,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SoftStoneSurface)
            .padding(10.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
        Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = accent)
    }
}

@Composable
private fun EmptySectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    ArchitecturalCard(containerColor = SoftStoneSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = GraphiteMuted, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
        }
    }
}
