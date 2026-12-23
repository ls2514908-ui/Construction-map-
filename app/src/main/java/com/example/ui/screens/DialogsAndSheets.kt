package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PilotTermsDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    var checked by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Gavel, contentDescription = null, tint = CopperPrimary) },
        title = { Text("Términos del Piloto — Saltillo, MX") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Al usar Construction Map aceptas las 4 reglas clave del piloto:", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                TermBullet("Cero custodia de dinero: la app no retiene fondos ni actúa como escrow; todo pago es directo.")
                TermBullet("Visitas bonificables: la visita técnica (base vehículo + km + tiempo) se descuenta 100% al aprobar la cotización.")
                TermBullet("Cambios de alcance bilaterales: ningún extra se cobra sin Anexo aprobado y sellado por ambas partes.")
                TermBullet("Auditoría de 48 h y bloqueos: impagos confirmados bloquean efectivo y protegen la reputación 5★ de la contraparte.")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SoftStoneSurface)
                        .clickable { checked = !checked }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = { checked = it })
                    Text("Acepto los Términos del Piloto Saltillo", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                enabled = checked,
                colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                modifier = Modifier.testTag("accept_terms_confirm_button")
            ) {
                Text("Entrar al Piloto")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Luego") }
        }
    )
}

@Composable
private fun TermBullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldVerified, modifier = Modifier.size(16.dp).padding(top = 2.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineSyncCenterSheet(
    offlineStatus: OfflineStatusSummary,
    syncQueue: List<SyncQueueItem>,
    onToggleSimulatedOffline: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRefreshSaltilloMap: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale("es", "MX")) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Sincronización Offline-First", style = MaterialTheme.typography.headlineSmall, color = GraphiteDeep)
                    Text("Almacenamiento local SQLite (Room) + cola Outbox", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                }
                StatusBadge(
                    text = if (offlineStatus.isEffectivelyOnline) "En línea" else "Sin señal",
                    containerColor = if (offlineStatus.isEffectivelyOnline) EmeraldContainer else WarningAmberContainer,
                    contentColor = if (offlineStatus.isEffectivelyOnline) EmeraldVerified else WarningAmber
                )
            }

            // Simulate field offline mode toggle
            Surface(
                color = SoftStoneSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Simular Modo Obra Sin Señal", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                        Text("Todo cambio se encola localmente y se sincroniza al volver.", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                    }
                    Switch(
                        checked = offlineStatus.simulatedOffline,
                        onCheckedChange = onToggleSimulatedOffline,
                        modifier = Modifier.testTag("simulate_offline_switch")
                    )
                }
            }

            // Cached resources grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CacheMetricBox("Mapa Saltillo", "${offlineStatus.cachedZonesCount} zonas", offlineStatus.mapCacheVersion, Modifier.weight(1f))
                CacheMetricBox("Obras activas", "${offlineStatus.cachedProjectsCount}", "Room local", Modifier.weight(1f))
                CacheMetricBox("Contactos", "${offlineStatus.cachedContactsCount}", "Offline OK", Modifier.weight(1f))
            }

            if (offlineStatus.lastSyncedAtMillis > 0L) {
                Text(
                    "Última sincronización: ${dateFormat.format(Date(offlineStatus.lastSyncedAtMillis))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GraphiteMuted
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRefreshSaltilloMap,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.DownloadForOffline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cachear mapa")
                }
                Button(
                    onClick = onSyncNow,
                    enabled = !offlineStatus.isSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sync_now_button")
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (offlineStatus.isSyncing) "Sincronizando..." else "Sincronizar (${offlineStatus.pendingQueueCount})")
                }
            }

            Text("Cola de Sincronización (Outbox)", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
            if (syncQueue.isEmpty()) {
                Text("No hay operaciones registradas todavía.", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(syncQueue.take(10), key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (item.status == "SYNCED") EmeraldContainer.copy(alpha = 0.4f) else WarningAmberContainer.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.summary, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
                                Text("${item.entityType} · ${item.operationType}", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                            }
                            Text(
                                text = if (item.status == "SYNCED") "✓ OK" else "Pend.",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (item.status == "SYNCED") EmeraldVerified else WarningAmber
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CacheMetricBox(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PureSurface)
            .border(1.dp, SubtleOutline, RoundedCornerShape(10.dp))
            .padding(9.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = EmeraldVerified)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineContactsSheet(
    contractors: List<ContractorProfile>,
    clients: List<ClientContact>,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureSurface) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Text("Contactos Guardados Offline", style = MaterialTheme.typography.headlineSmall, color = GraphiteDeep)
                Text("Disponibles en obra sin señal (Room SQLite).", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
            }
            item { Text("Especialistas y Contratistas (${contractors.size})", style = MaterialTheme.typography.titleSmall, color = CopperDark) }
            items(contractors, key = { it.id }) { pro ->
                Surface(
                    color = SoftStoneSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pro.businessName, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                            Text("${pro.trade.label} · ${pro.phone} · ${pro.zoneName}", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                        }
                        IconButton(onClick = { openDialer(context, pro.phone) }) {
                            Icon(Icons.Rounded.Phone, contentDescription = "Llamar", tint = GraphiteDeep)
                        }
                        IconButton(onClick = { onOpenProfile(pro.id); onDismiss() }) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Ver perfil", tint = CopperPrimary)
                        }
                    }
                }
            }
            item { Text("Clientes Saltillo (${clients.size})", style = MaterialTheme.typography.titleSmall, color = CopperDark) }
            items(clients, key = { it.id }) { cl ->
                Surface(
                    color = PureSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cl.name, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                            Text("Col. ${cl.zoneName} · ${cl.phone} · ${String.format("%.1f ★", cl.reputation)}", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                            if (cl.cashBlocked) {
                                Text("⚠ Efectivo bloqueado — Solo transferencia previa", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                            }
                        }
                        IconButton(onClick = { openDialer(context, cl.phone) }) {
                            Icon(Icons.Rounded.Phone, contentDescription = "Llamar cliente", tint = GraphiteDeep)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduleVisitDialog(
    contractor: ContractorProfile,
    clientZone: SaltilloZone,
    distanceKm: Double,
    initialUrgent: Boolean,
    cashBlocked: Boolean,
    onConfirm: (isUrgent2h: Boolean, method: VisitPaymentMethod, title: String, receiptUri: String?, isRefundableIfHired: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var urgent by remember { mutableStateOf(initialUrgent) }
    var isRefundable by remember { mutableStateOf(true) }
    var method by remember {
        mutableStateOf(if (cashBlocked) VisitPaymentMethod.TRANSFERENCIA_PREVIA else VisitPaymentMethod.TRANSFERENCIA_PREVIA)
    }
    var title by remember { mutableStateOf("Levantamiento en ${clientZone.name}") }
    var receiptUri by remember { mutableStateOf<String?>(null) }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) receiptUri = uri.toString() }

    val breakdown = calculateVisitBreakdown(
        vehicle = contractor.vehicle,
        distanceKm = distanceKm,
        isArchitect = contractor.isArchitect,
        isForeign = clientZone.isForeign,
        isUrgent2h = urgent,
        blocks30Min = 0
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agendar Visita · ${contractor.businessName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Motivo de la visita") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Ruta: ${contractor.zoneName} → ${clientZone.name} (${String.format("%.1f", distanceKm)} km) · ${contractor.vehicle.shortLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted
                )
                com.example.ui.components.VisitBreakdownRows(
                    breakdown = breakdown,
                    vehicleLabel = contractor.vehicle.shortLabel
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Urgencia 2 h (+$180 MXN)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = urgent, onCheckedChange = { urgent = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Bonificable si contrata: ${if (isRefundable) "SÍ (100%)" else "NO"}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            "Si rechaza la cotización, la visita queda cobrada sin reembolso.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted
                        )
                    }
                    Switch(
                        checked = isRefundable,
                        onCheckedChange = { isRefundable = it },
                        modifier = Modifier.testTag("schedule_bonus_toggle")
                    )
                }
                Text("Pago directo (cero custodia):", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = method == VisitPaymentMethod.TRANSFERENCIA_PREVIA,
                        onClick = { method = VisitPaymentMethod.TRANSFERENCIA_PREVIA },
                        label = { Text("Transferencia") }
                    )
                    FilterChip(
                        selected = method == VisitPaymentMethod.EFECTIVO_AL_LLEGAR,
                        onClick = { if (!cashBlocked) method = VisitPaymentMethod.EFECTIVO_AL_LLEGAR },
                        enabled = !cashBlocked,
                        label = { Text("Efectivo") }
                    )
                }
                if (method == VisitPaymentMethod.TRANSFERENCIA_PREVIA) {
                    OutlinedButton(
                        onClick = { receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (receiptUri != null) "Comprobante adjunto ✓" else "Adjuntar comprobante (opcional ahora)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(urgent, method, title, receiptUri, isRefundable) },
                colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                modifier = Modifier.testTag("confirm_schedule_visit_button")
            ) {
                Text("Confirmar Visita")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun AddScopeAnnexDialog(
    project: ActiveProject,
    tabulador: List<TabuladorItem>,
    onConfirm: (TabuladorItem, Double, Int, VisitPaymentMethod, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedItem by remember { mutableStateOf(tabulador.firstOrNull()) }
    var quantity by remember { mutableFloatStateOf(5f) }
    var extraDays by remember { mutableIntStateOf(1) }
    var method by remember { mutableStateOf(VisitPaymentMethod.TRANSFERENCIA_PREVIA) }
    var note by remember { mutableStateOf("Área adicional detectada en obra") }
    var photoUri by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) photoUri = uri.toString() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Cambio de Alcance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Obra: ${project.title}", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                if (selectedItem != null) {
                    Text(
                        "Concepto: ${selectedItem!!.concept} (${formatMxnCompact(selectedItem!!.floorPriceMxn)}/${selectedItem!!.unit})",
                        style = MaterialTheme.typography.labelLarge,
                        color = CopperDark
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tabulador.take(3).forEach { t ->
                            FilterChip(
                                selected = selectedItem?.id == t.id,
                                onClick = { selectedItem = t },
                                label = { Text(t.concept.take(10), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                Text("Cantidad: ${quantity.toInt()} ${selectedItem?.unit ?: "u"} · Días extra: +$extraDays", style = MaterialTheme.typography.bodySmall)
                Slider(value = quantity, onValueChange = { quantity = it }, valueRange = 1f..40f)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Justificación") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(if (photoUri != null) "Foto del área adjunta ✓" else "Subir foto del área")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val item = selectedItem ?: return@Button
                    onConfirm(item, quantity.toDouble(), extraDays, method, note, photoUri)
                },
                colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary)
            ) {
                Text("Proponer Anexo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
