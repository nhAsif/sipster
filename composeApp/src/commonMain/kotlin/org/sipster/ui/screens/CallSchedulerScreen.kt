package org.sipster.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.sipster.domain.ScheduledCall
import org.sipster.domain.ScheduledCallStatus
import org.sipster.domain.ScheduledCallSwipeAction
import org.sipster.domain.dateTimeToEpochMs
import org.sipster.domain.daysInMonth
import org.sipster.domain.epochMsToDateTime
import org.sipster.domain.formatCountdownLabel
import org.sipster.domain.formatScheduledDateTime
import org.sipster.domain.generateScheduledCallId
import org.sipster.domain.resolveVerticalSlideAction
import org.sipster.domain.tomorrowNineAmMs
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.storage.currentEpochMs
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.icons.SipIcons
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60L * MINUTE_MS
private const val DAY_MS = 24L * HOUR_MS

/**
 * Call Scheduler screen displaying upcoming and past scheduled outbound SIP calls,
 * exact-alarm permission state, and editor/delete dialogs.
 */
@Composable
fun CallSchedulerScreen(
    calls: List<ScheduledCall>,
    contacts: List<ContactEntry>,
    accounts: List<SavedAccount>,
    canScheduleExactAlarms: Boolean = true,
    onRequestExactAlarmPermission: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSaveCall: (ScheduledCall) -> Unit,
    onDeleteCall: (String) -> Unit,
    onCallNow: (ScheduledCall) -> Unit,
    onDismissCall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowMs by remember { mutableLongStateOf(currentEpochMs()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = currentEpochMs()
        }
    }

    val upcoming = remember(calls) { calls.filter { it.isActive }.sortedBy { it.scheduledAtMs } }
    val past = remember(calls) { calls.filterNot { it.isActive }.sortedByDescending { it.scheduledAtMs } }

    var editingCall by remember { mutableStateOf<ScheduledCall?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ScheduledCall?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = SipSpacing.GutterSm, vertical = SipSpacing.GutterSm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = SipIcons.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Call Scheduler",
                            style = SipTypeTokens.TitleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (upcoming.isEmpty()) {
                                "No upcoming calls"
                            } else {
                                "${upcoming.size} upcoming"
                            },
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingCall = null
                    showEditor = true
                },
                icon = {
                    Icon(imageVector = SipIcons.Add, contentDescription = null)
                },
                text = { Text("Schedule Call") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = SipSpacing.PageMargin,
                end = SipSpacing.PageMargin,
                top = SipSpacing.GutterMd,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            if (!canScheduleExactAlarms) {
                item(key = "exact_alarm_banner") {
                    ExactAlarmPermissionBanner(
                        onAllowClick = onRequestExactAlarmPermission,
                    )
                }
            }

            if (calls.isEmpty()) {
                item(key = "empty_state") {
                    EmptySchedulerCard(
                        onScheduleClick = {
                            editingCall = null
                            showEditor = true
                        },
                    )
                }
            } else {
                if (upcoming.isNotEmpty()) {
                    item(key = "header_upcoming") {
                        SectionLabel(text = "Upcoming (${upcoming.size})")
                    }
                    items(items = upcoming, key = { it.id }) { call ->
                        ScheduledCallCard(
                            call = call,
                            nowMs = nowMs,
                            onCallNow = { onCallNow(call) },
                            onEdit = {
                                editingCall = call
                                showEditor = true
                            },
                            onDismiss = { onDismissCall(call.id) },
                            onDelete = { pendingDelete = call },
                        )
                    }
                }

                if (past.isNotEmpty()) {
                    item(key = "header_past") {
                        SectionLabel(
                            text = "Past (${past.size})",
                            modifier = Modifier.padding(top = if (upcoming.isNotEmpty()) SipSpacing.GutterSm else 0.dp),
                        )
                    }
                    items(items = past, key = { it.id }) { call ->
                        ScheduledCallCard(
                            call = call,
                            nowMs = nowMs,
                            onCallNow = { onCallNow(call) },
                            onEdit = {
                                editingCall = call
                                showEditor = true
                            },
                            onDismiss = null,
                            onDelete = { pendingDelete = call },
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        ScheduleCallEditorDialog(
            initialCall = editingCall,
            contacts = contacts,
            accounts = accounts,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                onSaveCall(saved)
                showEditor = false
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete scheduled call?") },
            text = {
                Text("Remove the scheduled call for ${target.displayTitle()} (${target.phoneNumber})?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCall(target.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ExactAlarmPermissionBanner(
    onAllowClick: (() -> Unit)?,
) {
    Card(
        shape = SipShapeTokens.Large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SipSpacing.GutterLg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            Icon(
                imageVector = SipIcons.NotificationsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Exact alarms disabled",
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = "Allow exact alarms so scheduled calls ring on time even in Doze mode.",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                )
            }
            if (onAllowClick != null) {
                Button(onClick = onAllowClick) {
                    Text("Allow")
                }
            }
        }
    }
}

@Composable
private fun EmptySchedulerCard(
    onScheduleClick: () -> Unit,
) {
    Card(
        shape = SipShapeTokens.ExtraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SipSpacing.GutterXl, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(SipShapeTokens.Full)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SipIcons.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = "No scheduled calls yet",
                style = SipTypeTokens.TitleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Set a reminder for an important callback and SIPster will alert you right on time.",
                style = SipTypeTokens.BodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(SipSpacing.GutterXs))
            Button(onClick = onScheduleClick) {
                Icon(
                    imageVector = SipIcons.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(SipSpacing.GutterSm))
                Text("Schedule a Call")
            }
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = SipTypeTokens.LabelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = SipSpacing.GutterXs),
    )
}

@Composable
private fun ScheduledCallCard(
    call: ScheduledCall,
    nowMs: Long,
    onCallNow: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val pillLabel = when (call.status) {
        ScheduledCallStatus.PENDING -> formatCountdownLabel(call.scheduledAtMs, nowMs)
        ScheduledCallStatus.TRIGGERED -> "Triggered"
        ScheduledCallStatus.COMPLETED -> "Completed"
        ScheduledCallStatus.DISMISSED -> "Dismissed"
    }
    val (pillBg, pillFg) = when (call.status) {
        ScheduledCallStatus.PENDING -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        ScheduledCallStatus.TRIGGERED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        ScheduledCallStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        ScheduledCallStatus.DISMISSED -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = SipShapeTokens.Large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SipSpacing.GutterLg),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                MonogramAvatar(label = call.displayTitle(), size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = call.displayTitle(),
                        style = SipTypeTokens.TitleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (call.contactName.isNotBlank() && call.phoneNumber.isNotBlank()) {
                        Text(
                            text = call.phoneNumber,
                            style = SipTypeTokens.MonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val subtitle = buildString {
                        append(formatScheduledDateTime(call.scheduledAtMs, nowMs))
                        if (!call.lineLabel.isNullOrBlank()) {
                            append(" · ")
                            append(call.lineLabel)
                        }
                    }
                    Text(
                        text = subtitle,
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(SipShapeTokens.Full)
                        .background(pillBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = pillLabel,
                        style = SipTypeTokens.LabelSmall,
                        color = pillFg,
                        maxLines = 1,
                    )
                }
            }

            if (call.note.isNotBlank()) {
                Text(
                    text = call.note,
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SipShapeTokens.Small)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = SipSpacing.GutterMd, vertical = SipSpacing.GutterSm),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onCallNow,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = SipIcons.Call,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Call Now", style = SipTypeTokens.LabelLarge)
                }
                OutlinedButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("Edit", style = SipTypeTokens.LabelLarge)
                }
                if (onDismiss != null) {
                    TextButton(onClick = onDismiss) {
                        Text("Dismiss", style = SipTypeTokens.LabelLarge)
                    }
                }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("Delete", style = SipTypeTokens.LabelLarge)
                }
            }
        }
    }
}

/**
 * Dialog for creating or editing a [ScheduledCall] with line selection, searchable contact
 * picker, quick time presets, and pure-KMP day/hour/minute steppers.
 */
@Composable
fun ScheduleCallEditorDialog(
    initialCall: ScheduledCall? = null,
    contacts: List<ContactEntry>,
    accounts: List<SavedAccount>,
    onDismiss: () -> Unit,
    onSave: (ScheduledCall) -> Unit,
) {
    val nowMs = remember { currentEpochMs() }
    val defaultTimeMs = remember(initialCall) {
        if (initialCall != null && initialCall.scheduledAtMs > nowMs) {
            initialCall.scheduledAtMs
        } else {
            nowMs + 15L * MINUTE_MS
        }
    }

    var phoneNumber by remember(initialCall) { mutableStateOf(initialCall?.phoneNumber.orEmpty()) }
    var contactName by remember(initialCall) { mutableStateOf(initialCall?.contactName.orEmpty()) }
    var note by remember(initialCall) { mutableStateOf(initialCall?.note.orEmpty()) }
    var selectedLineId by remember(initialCall) { mutableStateOf(initialCall?.lineId) }
    var selectedLineLabel by remember(initialCall) { mutableStateOf(initialCall?.lineLabel) }
    var scheduledAtMs by remember(initialCall) { mutableLongStateOf(defaultTimeMs) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showContactPicker by remember { mutableStateOf(false) }

    val dt = remember(scheduledAtMs) { epochMsToDateTime(scheduledAtMs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialCall == null) "Schedule Call" else "Edit Scheduled Call")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                if (accounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                        Text(
                            text = "Calling line",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                        ) {
                            FilterChip(
                                selected = selectedLineId == null,
                                onClick = {
                                    selectedLineId = null
                                    selectedLineLabel = null
                                },
                                label = { Text("Ask") },
                            )
                            accounts.forEach { account ->
                                val label = account.label.ifBlank { account.username }
                                FilterChip(
                                    selected = selectedLineId == account.id,
                                    onClick = {
                                        selectedLineId = account.id
                                        selectedLineLabel = label
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }

                if (contacts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showContactPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = SipIcons.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(SipSpacing.GutterSm))
                        Text("Pick from Contacts")
                    }
                }

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = {
                        phoneNumber = it
                        validationError = null
                    },
                    label = { Text("Phone number *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Contact name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                    Text(
                        text = "Quick presets",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
                    ) {
                        PresetChip("+5 min") {
                            scheduledAtMs = currentEpochMs() + 5L * MINUTE_MS
                            validationError = null
                        }
                        PresetChip("+15 min") {
                            scheduledAtMs = currentEpochMs() + 15L * MINUTE_MS
                            validationError = null
                        }
                        PresetChip("+1 hour") {
                            scheduledAtMs = currentEpochMs() + HOUR_MS
                            validationError = null
                        }
                        PresetChip("+2 hours") {
                            scheduledAtMs = currentEpochMs() + 2L * HOUR_MS
                            validationError = null
                        }
                        PresetChip("Tomorrow 9 AM") {
                            scheduledAtMs = tomorrowNineAmMs(currentEpochMs())
                            validationError = null
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SipShapeTokens.Medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(SipSpacing.GutterMd),
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatScheduledDateTime(scheduledAtMs, currentEpochMs()),
                            style = SipTypeTokens.TitleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = formatCountdownLabel(scheduledAtMs, currentEpochMs()),
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    StepperRow(
                        label = "Day",
                        value = "${dt.year}-${dt.month.toString().padStart(2, '0')}-${dt.day.toString().padStart(2, '0')}",
                        onDecrement = {
                            scheduledAtMs -= DAY_MS
                            validationError = null
                        },
                        onIncrement = {
                            scheduledAtMs += DAY_MS
                            validationError = null
                        },
                    )
                    StepperRow(
                        label = "Hour",
                        value = dt.hour.toString().padStart(2, '0'),
                        onDecrement = {
                            val nextHour = if (dt.hour == 0) 23 else dt.hour - 1
                            scheduledAtMs = dateTimeToEpochMs(dt.copy(hour = nextHour))
                            validationError = null
                        },
                        onIncrement = {
                            val nextHour = if (dt.hour == 23) 0 else dt.hour + 1
                            scheduledAtMs = dateTimeToEpochMs(dt.copy(hour = nextHour))
                            validationError = null
                        },
                    )
                    StepperRow(
                        label = "Minute",
                        value = dt.minute.toString().padStart(2, '0'),
                        onDecrement = {
                            val nextMin = if (dt.minute == 0) 59 else dt.minute - 1
                            val safeDay = dt.day.coerceIn(1, daysInMonth(dt.year, dt.month))
                            scheduledAtMs = dateTimeToEpochMs(dt.copy(day = safeDay, minute = nextMin))
                            validationError = null
                        },
                        onIncrement = {
                            val nextMin = if (dt.minute == 59) 0 else dt.minute + 1
                            val safeDay = dt.day.coerceIn(1, daysInMonth(dt.year, dt.month))
                            scheduledAtMs = dateTimeToEpochMs(dt.copy(day = safeDay, minute = nextMin))
                            validationError = null
                        },
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = SipTypeTokens.LabelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedNumber = phoneNumber.trim()
                    val now = currentEpochMs()
                    when {
                        trimmedNumber.isEmpty() -> {
                            validationError = "Please enter a phone number."
                        }
                        scheduledAtMs <= now -> {
                            validationError = "Please choose a time in the future."
                        }
                        else -> {
                            onSave(
                                ScheduledCall(
                                    id = initialCall?.id ?: generateScheduledCallId(),
                                    contactName = contactName.trim(),
                                    phoneNumber = trimmedNumber,
                                    scheduledAtMs = scheduledAtMs,
                                    note = note.trim(),
                                    lineId = selectedLineId,
                                    lineLabel = selectedLineLabel,
                                    status = ScheduledCallStatus.PENDING,
                                    createdAtMs = initialCall?.createdAtMs ?: now,
                                ),
                            )
                        }
                    }
                },
            ) {
                Text(if (initialCall == null) "Schedule" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )

    if (showContactPicker) {
        ContactPickerDialog(
            contacts = contacts,
            onDismiss = { showContactPicker = false },
            onSelect = { entry ->
                contactName = entry.displayName
                phoneNumber = entry.number
                validationError = null
                showContactPicker = false
            },
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = SipShapeTokens.Full,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .clip(SipShapeTokens.Full)
            .clickable(
                role = Role.Button,
                onClickLabel = "Select preset $label",
                onClick = onClick,
            ),
    ) {
        Text(
            text = label,
            style = SipTypeTokens.LabelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = SipTypeTokens.BodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            OutlinedButton(
                onClick = onDecrement,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                modifier = Modifier.height(34.dp),
            ) {
                Text("−", style = SipTypeTokens.TitleMedium)
            }
            Text(
                text = value,
                style = SipTypeTokens.MonoMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.heightIn(min = 20.dp),
            )
            OutlinedButton(
                onClick = onIncrement,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                modifier = Modifier.height(34.dp),
            ) {
                Text("+", style = SipTypeTokens.TitleMedium)
            }
        }
    }
}

@Composable
private fun ContactPickerDialog(
    contacts: List<ContactEntry>,
    onDismiss: () -> Unit,
    onSelect: (ContactEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(contacts, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            contacts
        } else {
            contacts.filter {
                it.displayName.lowercase().contains(q) || it.number.lowercase().contains(q)
            }
        }
    }
    // Group by normalized display name to support multi-number contacts clearly.
    val grouped = remember(filtered) {
        filtered.groupBy { it.displayName.ifBlank { it.number } }
            .entries
            .sortedBy { it.key.lowercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Contact") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name or number") },
                    leadingIcon = {
                        Icon(imageVector = SipIcons.Search, contentDescription = null)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (grouped.isEmpty()) {
                    Text(
                        text = "No matching contacts.",
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = SipSpacing.GutterLg),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
                    ) {
                        grouped.forEach { (name, entries) ->
                            items(
                                items = entries,
                                key = { "${it.id}_${it.number}" },
                            ) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(SipShapeTokens.Small)
                                        .clickable { onSelect(entry) }
                                        .padding(horizontal = SipSpacing.GutterSm, vertical = SipSpacing.GutterSm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                                ) {
                                    MonogramAvatar(label = name, size = 36.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            style = SipTypeTokens.TitleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = entry.number,
                                            style = SipTypeTokens.MonoSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (entries.size > 1) {
                                        Text(
                                            text = "Tap",
                                            style = SipTypeTokens.LabelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

/**
 * Full-screen Material 3 alert overlay shown when a scheduled call is due.
 * Supports swiping UP to confirm & call, swiping DOWN to dismiss, or tapping explicit buttons.
 */
@Composable
fun ScheduledCallAlertOverlay(
    call: ScheduledCall,
    onCallNow: (ScheduledCall) -> Unit,
    onSnooze: (ScheduledCall) -> Unit,
    onDismiss: (ScheduledCall) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val thresholdPx = remember(density) { with(density) { 120.dp.toPx() } }
    val dragOffsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val swipeHint = when {
        dragOffsetY.value < -20f -> "Release to call now"
        dragOffsetY.value > 20f -> "Release to dismiss"
        else -> "Swipe up to call · Swipe down to dismiss"
    }
    val progress = (abs(dragOffsetY.value) / thresholdPx).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(call.id, thresholdPx) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        scope.launch {
                            dragOffsetY.snapTo((dragOffsetY.value + dragAmount).coerceIn(-thresholdPx * 1.6f, thresholdPx * 1.6f))
                        }
                    },
                    onDragEnd = {
                        when (resolveVerticalSlideAction(dragOffsetY.value, thresholdPx)) {
                            ScheduledCallSwipeAction.CONFIRM_UP -> onCallNow(call)
                            ScheduledCallSwipeAction.REJECT_DOWN -> onDismiss(call)
                            ScheduledCallSwipeAction.NONE -> {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(stiffness = 500f))
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(0f, spring(stiffness = 500f))
                        }
                    },
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = SipSpacing.GutterXl, vertical = SipSpacing.GutterXl)
                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            ) {
                Icon(
                    imageVector = SipIcons.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Scheduled Call Reminder",
                    style = SipTypeTokens.LabelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                MonogramAvatar(
                    label = call.displayTitle(),
                    size = 112.dp,
                    largeText = true,
                )
                Text(
                    text = call.displayTitle(),
                    style = SipTypeTokens.HeadlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (call.phoneNumber.isNotBlank()) {
                    Text(
                        text = call.phoneNumber,
                        style = SipTypeTokens.MonoMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!call.lineLabel.isNullOrBlank()) {
                    Text(
                        text = "Line: ${call.lineLabel}",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (call.note.isNotBlank()) {
                    Surface(
                        shape = SipShapeTokens.Medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = call.note,
                            style = SipTypeTokens.BodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterSm),
                        )
                    }
                }
                Text(
                    text = swipeHint,
                    style = SipTypeTokens.LabelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alpha(0.75f + 0.25f * progress),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Button(
                    onClick = { onCallNow(call) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = SipShapeTokens.Full,
                ) {
                    Icon(
                        imageVector = SipIcons.Call,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(SipSpacing.GutterSm))
                    Text("Call Now", style = SipTypeTokens.TitleMedium)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                ) {
                    OutlinedButton(
                        onClick = { onSnooze(call) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = SipShapeTokens.Full,
                    ) {
                        Icon(
                            imageVector = SipIcons.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Snooze 5m")
                    }
                    OutlinedButton(
                        onClick = { onDismiss(call) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = SipShapeTokens.Full,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(
                            imageVector = SipIcons.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Dismiss")
                    }
                }
            }
        }
    }
}
