package com.zcab.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZCabBlack = Color(0xFFFFFFFF)
private val ZCabCardBg = Color(0xFFFFFFFF)
private val ZCabInnerCardBg = Color(0xFFF3F8F4)
private val ZCabGold = Color(0xFF16A34A)
private val ZCabGoldText = Color(0xFFFFFFFF)
private val ZCabBorder = Color(0xFFDCE7DE)
private val ZCabGreen = Color(0xFF15803D)
private val ZCabMuted = Color(0xFF4B5563)

data class ZCabUserItem(
    val uid: String,
    val name: String,
    val email: String,
    val role: String,
    val requestedRole: String = ""
)

data class ZCabTripItem(
    val id: String,
    val child: String,
    val route: String,
    val pickup: String,
    val driver: String,
    val status: String,
    val update: String
)

data class ZCabDutyGroupItem(val key: String, val title: String, val subtitle: String, val enabled: Boolean)

@Composable
fun ZCabDutyDashboardScreen(
    userName: String,
    driverId: String,
    userRole: String,
    isAdmin: Boolean,
    isDutyOn: Boolean,
    planLabel: String,
    users: List<ZCabUserItem>,
    trips: List<ZCabTripItem>,
    assignedDutyGroups: List<ZCabDutyGroupItem>,
    onToggleDuty: (Boolean) -> Unit,
    onOpenMap: () -> Unit,
    onOpenMyTrips: () -> Unit,
    onOpenDutySchedules: () -> Unit,
    onOpenAssignedDutyGroups: () -> Unit,
    onOpenBooking: () -> Unit,
    onOpenBookingApprovals: () -> Unit,
    onOpenUserApprovals: () -> Unit,
    onManageDutyGroups: () -> Unit,
    onAllTrips: () -> Unit,
    onOpenHistoryBackup: () -> Unit,
    onOpenAppPermissions: () -> Unit,
    onSignOut: () -> Unit
) {
    var adminExpanded by remember { mutableStateOf(false) }
    var driverExpanded by remember { mutableStateOf(true) }
    var tripsExpanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val drivers = users.count { it.role.equals("driver", true) }
    val parents = users.count { it.role.equals("parent", true) }
    val pending = users.count { it.role.equals("pending", true) }

    Column(
        Modifier.fillMaxSize()
            .background(ZCabBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = ZCabCardBg,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, ZCabBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Z-CAB", color = ZCabGold, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text(if (isAdmin) "ONE DASHBOARD • DRIVER + ADMIN" else "DRIVER DUTY DASHBOARD",
                        color = Color(0xFF111827), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Welcome, $userName • ${userRole.uppercase()}",
                        color = ZCabMuted, fontSize = 12.sp)
                }
                if (isAdmin) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { adminExpanded = !adminExpanded },
                            border = BorderStroke(1.dp, ZCabGold),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (adminExpanded) ZCabInnerCardBg else ZCabGold,
                                contentColor = if (adminExpanded) ZCabGold else ZCabGoldText
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(if (adminExpanded) "HIDE ADMIN" else "SHOW ADMIN",
                                fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { driverExpanded = !driverExpanded },
                            border = BorderStroke(1.dp, ZCabGold),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (driverExpanded) ZCabInnerCardBg else ZCabGold,
                                contentColor = if (driverExpanded) ZCabGold else ZCabGoldText
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(if (driverExpanded) "HIDE DRIVER" else "SHOW DRIVER",
                                fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            AnimatedVisibility(visible = adminExpanded) {
                Surface(
                    color = ZCabCardBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ZCabBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ADMIN WORKSPACE", color = ZCabGold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Review new Parent and Driver registrations separately from transport booking requests.", color = ZCabMuted, fontSize = 11.sp)
                        val pendingAccounts = users.count { it.role.equals("pending", true) }
                        CompactGoldActionButton(
                            "USER APPROVALS • PENDING (${pendingAccounts})",
                            onOpenUserApprovals,
                            Modifier.fillMaxWidth()
                        )
                        CompactGoldActionButton("BOOKING APPROVALS • SCHOOL / COLLEGE / OFFICE", onOpenBookingApprovals, Modifier.fillMaxWidth())
                        CompactGoldActionButton("DUTY GROUP MANAGEMENT • SCHEDULES & STUDENTS", onManageDutyGroups, Modifier.fillMaxWidth())
                        CompactGoldActionButton(
                            if (tripsExpanded) "HIDE ALL TRIPS ▲" else "SHOW ALL TRIPS ▼",
                            { tripsExpanded = !tripsExpanded },
                            Modifier.fillMaxWidth()
                        )
                        if (tripsExpanded) {
                            Text("ALL CLOUD TRIPS • ${trips.size}", color = ZCabGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            if (trips.isEmpty()) {
                                Text("No cloud trips found yet.", color = ZCabMuted, fontSize = 12.sp)
                            } else {
                                trips.forEach { trip ->
                                    Surface(
                                        color = ZCabInnerCardBg,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, ZCabBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(trip.child, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Text(trip.route, color = ZCabMuted, fontSize = 11.sp)
                                            Text("Pickup: ${trip.pickup}", color = ZCabMuted, fontSize = 11.sp)
                                            Text("Driver: ${trip.driver.ifBlank { "Not assigned" }}", color = ZCabMuted, fontSize = 11.sp)
                                            Text("Status: ${trip.status}", color = ZCabGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            if (trip.update.isNotBlank()) Text(trip.update, color = ZCabMuted, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = ZCabInnerCardBg,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, ZCabGold.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Z-CAB FLEET STATUS", color = ZCabMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(planLabel, color = ZCabGold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        CompactGoldActionButton("APP PERMISSIONS • LOCATION • NOTIFICATIONS", onOpenAppPermissions, Modifier.fillMaxWidth())

        AnimatedVisibility(visible = !isAdmin || driverExpanded) {
            Surface(
                color = ZCabCardBg,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, ZCabBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (userRole.equals("parent", true)) "PARENT WORKSPACE" else "DRIVER WORKSPACE", color = ZCabGold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Text(userName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        if (!userRole.equals("parent", true)) {
                            Text("Driver ID: $driverId", color = ZCabMuted, fontSize = 11.sp)
                            Text(if (isDutyOn) "DUTY ON" else "DUTY OFF",
                                color = if (isDutyOn) ZCabGreen else ZCabMuted,
                                fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        } else {
                            Text("BOOKING & JOURNEY MANAGEMENT", color = ZCabMuted, fontSize = 11.sp)
                        }
                    }
                    if (!userRole.equals("parent", true)) {
                        Button(
                            onClick = { onToggleDuty(!isDutyOn) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDutyOn) ZCabGold else ZCabInnerCardBg,
                                contentColor = if (isDutyOn) ZCabGoldText else Color(0xFF111827)
                            ),
                            border = BorderStroke(1.dp, ZCabGold),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text(if (isDutyOn) "ON •" else "OFF ◦", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                if (userRole.equals("parent", true)) {
                    GoldActionButton("BOOK SCHOOL • COLLEGE • OFFICE TRANSPORT", onOpenBooking, Modifier.fillMaxWidth())
                    GoldActionButton("MY CHILD'S JOURNEYS", onOpenMyTrips, Modifier.fillMaxWidth())
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldActionButton("GO TO / MAP", onOpenMap, Modifier.weight(1f))
                        GoldActionButton("MY TRIPS", onOpenMyTrips, Modifier.weight(1f))
                    }
                    GoldActionButton("MY DUTY SCHEDULES • PICKUP & DROP", onOpenDutySchedules, Modifier.fillMaxWidth())
                    GoldActionButton("ALL DUTY HISTORY • BACKUP • N2N SYNC", onOpenHistoryBackup, Modifier.fillMaxWidth())
                    Surface(
                        color = ZCabInnerCardBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ZCabBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("MY ASSIGNED DUTY GROUPS", color = ZCabGold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Groups assigned to your driver account and currently switched ON.", color = ZCabMuted, fontSize = 10.sp)
                            if (assignedDutyGroups.isEmpty()) {
                                Text("No active duty groups assigned yet. Ask Admin to assign you to a group and switch it ON.", color = ZCabMuted, fontSize = 11.sp)
                            } else {
                                assignedDutyGroups.forEach { group ->
                                    Surface(color = ZCabCardBg, shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, ZCabGold.copy(alpha = 0.35f)), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(group.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text(group.subtitle, color = ZCabMuted, fontSize = 10.sp)
                                            Text(if (group.enabled) "ASSIGNED • DUTY ON" else "ASSIGNED • DUTY OFF",
                                                color = if (group.enabled) ZCabGreen else ZCabMuted,
                                                fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                            OutlinedButton(onClick = onOpenAssignedDutyGroups,
                                                border = BorderStroke(1.dp, ZCabGold),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ZCabGold),
                                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                                Text("VIEW STUDENTS & PICKUP", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text("Location sharing starts with an assigned trip and required permission.", color = ZCabMuted, fontSize = 10.sp)
                }
            }
        }
        }

        GoldActionButton("SIGN OUT", onSignOut, Modifier.fillMaxWidth())
        Text("SECURE ACCOUNT • Role: ${userRole.lowercase()}", color = ZCabMuted, fontSize = 10.sp)
    }
}


@Composable
private fun CompactGoldActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Button(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        colors = ButtonDefaults.buttonColors(containerColor = ZCabGold, contentColor = ZCabGoldText),
        shape = RoundedCornerShape(6.dp),
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
        modifier = modifier.height(36.dp)
    ) {
        Text(text, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.1.sp)
    }
}

@Composable
private fun GoldActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Button(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        colors = ButtonDefaults.buttonColors(containerColor = ZCabGold, contentColor = ZCabGoldText),
        shape = RoundedCornerShape(6.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier.height(42.dp)
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.2.sp)
    }
}
