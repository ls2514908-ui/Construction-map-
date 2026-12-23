package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun RoleSwitcherBar(
    currentRole: AppRole,
    displayName: String,
    offlineStatus: OfflineStatusSummary,
    unreadAlertCount: Int,
    onProfileBadgeClick: () -> Unit,
    onSyncClick: () -> Unit,
    onContactsClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSignedIn: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = GraphiteDeep,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CopperPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = "Construction Map",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "CONSTRUCTION MAP",
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.0.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "Piloto Saltillo, Coahuila · MXN",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB5BDC7)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onNotificationsClick,
                        modifier = Modifier.testTag("notifications_bell_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadAlertCount > 0) {
                                    Badge(
                                        containerColor = AlertCrimson,
                                        contentColor = Color.White
                                    ) {
                                        Text(
                                            text = if (unreadAlertCount > 9) "9+" else unreadAlertCount.toString(),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (unreadAlertCount > 0) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                                contentDescription = "Alertas y simulador push",
                                tint = if (unreadAlertCount > 0) AmberHighlight else Color(0xFFD6DCE3),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onContactsClick,
                        modifier = Modifier.testTag("offline_contacts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Contacts,
                            contentDescription = "Contactos guardados offline",
                            tint = Color(0xFFD6DCE3),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    val syncBg by animateColorAsState(
                        targetValue = when {
                            offlineStatus.isSyncing -> AgendaBlue
                            !offlineStatus.isEffectivelyOnline -> WarningAmber
                            offlineStatus.pendingQueueCount > 0 -> CopperPrimary
                            else -> EmeraldVerified
                        },
                        label = "sync_pill_bg"
                    )
                    Surface(
                        onClick = onSyncClick,
                        shape = RoundedCornerShape(50),
                        color = syncBg,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .padding(vertical = 8.dp)
                            .testTag("sync_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    offlineStatus.isSyncing -> Icons.Rounded.Sync
                                    !offlineStatus.isEffectivelyOnline -> Icons.Rounded.CloudOff
                                    offlineStatus.pendingQueueCount > 0 -> Icons.Rounded.CloudUpload
                                    else -> Icons.Rounded.CloudDone
                                },
                                contentDescription = "Estado de sincronización",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = when {
                                    offlineStatus.isSyncing -> "Sync..."
                                    !offlineStatus.isEffectivelyOnline -> "Offline (${offlineStatus.pendingQueueCount})"
                                    offlineStatus.pendingQueueCount > 0 -> "${offlineStatus.pendingQueueCount} pend."
                                    else -> "Sync OK"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onProfileBadgeClick,
                    shape = RoundedCornerShape(8.dp),
                    color = if (currentRole == AppRole.CLIENTE) EmeraldVerified else CopperPrimary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("active_profile_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when (currentRole) {
                                AppRole.CLIENTE -> Icons.Rounded.HomeWork
                                AppRole.CONTRATISTA -> Icons.Rounded.Engineering
                                AppRole.ARQUITECTO -> Icons.Rounded.Architecture
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                !isSignedIn -> "Vista previa · Entrar (${currentRole.shortLabel})"
                                displayName.isNotBlank() -> "${currentRole.shortLabel} · $displayName"
                                else -> "Perfil ${currentRole.shortLabel}"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AmberHighlight,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Árbitro IA",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFFD0D5DC)
                    )
                }
            }
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ArchitecturalCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            content = content
        )
    }
}

@Composable
fun ProjectArtwork(
    resKey: String,
    customUri: String? = null,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var decodedBitmap by remember(customUri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(customUri) {
        if (!customUri.isNullOrBlank()) {
            decodedBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(customUri))?.use { stream ->
                        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        } else {
            decodedBitmap = null
        }
    }

    if (decodedBitmap != null) {
        Image(
            bitmap = decodedBitmap!!,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        val drawableRes = when (resKey) {
            "masonry" -> R.drawable.img_work_masonry
            "interior" -> R.drawable.img_work_interior
            "plumbing" -> R.drawable.img_reel_site
            "architect" -> R.drawable.img_architect_plan
            else -> R.drawable.img_work_masonry
        }
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}

fun openWhatsApp(context: Context, phoneDigits: String, message: String) {
    val encoded = Uri.encode(message)
    val url = "https://wa.me/$phoneDigits?text=$encoded"
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

fun openDialer(context: Context, phone: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
    }
}

fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

fun shareTextSummary(context: Context, title: String, body: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Compartir cotización"))
    }
}
