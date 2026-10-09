package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SignalStrong
import com.example.ui.theme.SignalWeak
import com.example.util.AppStrings
import com.example.util.StringsZh

@Composable
fun TcpClientTesterCard(
    isConnected: Boolean,
    responses: List<String>,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSendCommand: (String) -> Unit,
    onClear: () -> Unit,
    strings: AppStrings = StringsZh,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var customCommand by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(responses.size) {
        if (responses.isNotEmpty()) {
            listState.animateScrollToItem(responses.size - 1)
        }
    }

    // Categorized Query Commands
    val fixCommands = listOf("GET_FIX_STATUS", "GET_FIX_TIME", "GET_ACCURACY", "GET_GPS", "CLEAR_FIX")
    val cn0Commands = listOf("GET_CN0_GPS", "GET_CN0_BEIDOU", "GET_CN0_GLONASS", "GET_CN0_GALILEO", "GET_SATS")
    val generalCommands = listOf("GET_ALL", "PING", "HELP")

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tcp_client_tester_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header & Connect Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) SignalStrong else SignalWeak)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isConnected) strings.testClientConnected else strings.testClientDisconnected,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (isConnected) SignalStrong else MaterialTheme.colorScheme.onSurface
                        )
                    )
                }

                Button(
                    onClick = {
                        if (isConnected) onDisconnect() else onConnect()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = if (isConnected) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isConnected) strings.btnDisconnect else strings.btnConnectLocal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isConnected) strings.btnDisconnect else strings.btnConnectLocal)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Categorized Quick Command Chips
            Text(
                text = "分类查询指令 (点击直接发送)",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            Spacer(modifier = Modifier.height(6.dp))

            // 1. 定位状态与重置
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                fixCommands.forEach { cmd ->
                    val isClear = cmd == "CLEAR_FIX"
                    FilledTonalButton(
                        onClick = { onSendCommand(cmd) },
                        enabled = isConnected,
                        shape = RoundedCornerShape(8.dp),
                        colors = if (isClear) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        } else ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier.height(34.dp)
                    ) {
                        if (isClear) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(cmd, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. 分星座 C/N0 查询
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                cn0Commands.forEach { cmd ->
                    FilledTonalButton(
                        onClick = { onSendCommand(cmd) },
                        enabled = isConnected,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(cmd, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3. 综合与基础工具
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                generalCommands.forEach { cmd ->
                    FilledTonalButton(
                        onClick = { onSendCommand(cmd) },
                        enabled = isConnected,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(cmd, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Custom command text field
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customCommand,
                    onValueChange = { customCommand = it },
                    placeholder = { Text(strings.commandInputPlaceholder) },
                    singleLine = true,
                    enabled = isConnected,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        if (customCommand.isNotBlank()) {
                            onSendCommand(customCommand)
                            customCommand = ""
                        }
                    },
                    enabled = isConnected && customCommand.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (isConnected && customCommand.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(10.dp)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Send,
                        contentDescription = strings.sendCommand,
                        tint = if (isConnected && customCommand.isNotBlank()) Color.White else Color.Gray
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Console output Box - Adjusted to Double Height (440.dp)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0F172A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.clientOutputTitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFF38BDF8),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        Row {
                            IconButton(
                                onClick = {
                                    val text = responses.joinToString("\n")
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Client Response", text))
                                    Toast.makeText(context, strings.outputCopied, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = strings.copyOutput,
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(
                                onClick = onClear,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = strings.clearOutput,
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (responses.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp), // Double empty state height
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isConnected) "已连接！点击上方分类指令 (如 GET_FIX_STATUS、GET_CN0_BEIDOU) 查询数据" else strings.clientWaitingTip,
                                color = Color(0xFF64748B),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(440.dp), // Double height
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(responses) { resp ->
                                val color = when {
                                    resp.startsWith(">") -> Color(0xFF38BDF8)
                                    resp.startsWith("❌") || resp.contains("ERROR") -> Color(0xFFF87171)
                                    resp.startsWith("✅") || resp.contains("OK") -> Color(0xFF34D399)
                                    resp.contains("CLEAR_FIX") -> Color(0xFFFBBF24)
                                    else -> Color(0xFFE2E8F0)
                                }
                                Text(
                                    text = resp,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = color,
                                        lineHeight = 14.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
