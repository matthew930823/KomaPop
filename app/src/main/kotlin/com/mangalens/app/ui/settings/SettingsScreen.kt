package com.mangalens.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.mangalens.app.data.model.AppPreferences
import com.mangalens.app.data.model.OverlayDirectionPref
import com.mangalens.app.data.model.ReadingViewMode
import com.mangalens.app.data.router.ModelAvailability
import com.mangalens.app.data.router.computeAvailability
import com.mangalens.app.ui.MangaLensUiState
import com.mangalens.app.ui.theme.CoralTertiary
import com.mangalens.app.ui.theme.ErrorContainerRed
import com.mangalens.app.ui.theme.InkOutlineVariant
import com.mangalens.app.ui.theme.InkText
import com.mangalens.app.ui.theme.InkTextMuted
import com.mangalens.app.ui.theme.MatchaOnPrimary
import com.mangalens.app.ui.theme.MatchaPrimary
import com.mangalens.app.ui.theme.MonoApiKeyStyle
import com.mangalens.app.ui.theme.NightInkBg
import com.mangalens.app.ui.theme.NightInkContainer
import com.mangalens.app.ui.theme.NightInkHigh
import com.mangalens.app.ui.theme.NightInkHighest
import com.mangalens.app.ui.theme.NightInkLow
import com.mangalens.app.ui.theme.NightInkLowest
import com.mangalens.app.ui.theme.OnErrorContainerRose
import com.mangalens.app.ui.theme.SuccessBg

@Composable
fun SettingsScreen(
    uiState: MangaLensUiState,
    todayPacificDate: String,
    onBack: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onFetchModels: () -> Unit,
    onMoveModel: (Int, Int) -> Unit,
    onToggleModelEnabled: (String) -> Unit,
    onAddCustomModel: (String, String) -> Unit,
    onRemoveCustomModel: (String) -> Unit,
    onResetModelStates: () -> Unit,
    onRestoreDefaultModels: () -> Unit,
    onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
) {
    val context = LocalContext.current
    var apiKeyDraft by remember(uiState.preferences.apiKey) { mutableStateOf(uiState.preferences.apiKey) }
    var showKeyText by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showAddModelDialog by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NightInkBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Stitch Screen 5 Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NightInkLow)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(NightInkContainer)
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = InkText,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = "設定",
                style = MaterialTheme.typography.titleLarge,
                color = InkText,
            )
        }
        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card 1: API 金鑰 (with free Google AI Studio link + 3-step guide)
            item {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = NightInkLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "API 金鑰",
                                fontFamily = FontFamily.Serif,
                                color = InkText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = MatchaPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Text(
                            text = "貼上 Google AI Studio API Key",
                            color = InkTextMuted,
                            fontSize = 12.sp,
                        )

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = { apiKeyDraft = it },
                            textStyle = MonoApiKeyStyle,
                            singleLine = true,
                            shape = RoundedCornerShape(4.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NightInkLowest,
                                unfocusedContainerColor = NightInkLowest,
                                focusedBorderColor = MatchaPrimary,
                                unfocusedBorderColor = InkOutlineVariant,
                            ),
                            visualTransformation = if (showKeyText) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showKeyText = !showKeyText }) {
                                    Icon(
                                        imageVector = if (showKeyText) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "顯示金鑰",
                                        tint = InkTextMuted,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { onSaveApiKey(apiKeyDraft) },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MatchaPrimary,
                                    contentColor = MatchaOnPrimary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                            ) {
                                Text("儲存", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onSaveApiKey(apiKeyDraft)
                                    onFetchModels()
                                },
                                enabled = !uiState.isFetchingModels,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                            ) {
                                if (uiState.isFetchingModels) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MatchaPrimary,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text("測試連線", color = InkText, fontWeight = FontWeight.Medium)
                            }
                        }

                        uiState.modelsFetchMessage?.let { msg ->
                            val isSuccess = msg.contains("成功")
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isSuccess) SuccessBg else ErrorContainerRed.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (isSuccess) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MatchaPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Text(
                                        text = msg,
                                        color = if (isSuccess) InkText else OnErrorContainerRose,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

                        // Clickable external link to Google AI Studio API Key page
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        val intent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://aistudio.google.com/apikey"),
                                        )
                                        runCatching { context.startActivity(intent) }
                                    }
                                    .padding(vertical = 2.dp),
                            ) {
                                Text(
                                    text = "免費取得 API 金鑰（前往 Google AI Studio）",
                                    color = MatchaPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "開啟連結",
                                    tint = MatchaPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = "免綁信用卡：1. 登入 Google 帳號 → 2. 點選「Create API key」→ 3. 複製貼回上方欄位",
                                color = InkTextMuted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }
            }

            // Card 2: 相機與閱讀設定
            item {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = NightInkLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "相機與閱讀設定",
                            fontFamily = FontFamily.Serif,
                            color = InkText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("預設閱讀模式", color = InkTextMuted, fontSize = 12.sp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(NightInkLowest)
                                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                                    .padding(3.dp),
                            ) {
                                ReadingViewMode.entries.forEach { mode ->
                                    val selected = uiState.preferences.defaultViewMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (selected) MatchaPrimary else Color.Transparent)
                                            .clickable { onUpdatePrefs { it.copy(defaultViewMode = mode) } }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = mode.displayName,
                                            color = if (selected) MatchaOnPrimary else InkTextMuted,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("翻譯文字方向", color = InkTextMuted, fontSize = 12.sp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(NightInkLowest)
                                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                                    .padding(3.dp),
                            ) {
                                OverlayDirectionPref.entries.forEach { dir ->
                                    val selected = uiState.preferences.overlayDirection == dir
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (selected) MatchaPrimary else Color.Transparent)
                                            .clickable { onUpdatePrefs { it.copy(overlayDirection = dir) } }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dir.displayName,
                                            color = if (selected) MatchaOnPrimary else InkTextMuted,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)
                        PrefToggleRow(
                            title = "音量鍵拍照",
                            checked = uiState.preferences.volumeKeyShutter,
                            onCheckedChange = { v -> onUpdatePrefs { it.copy(volumeKeyShutter = v) } },
                        )
                        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)
                        PrefToggleRow(
                            title = "顯示擬聲詞",
                            checked = uiState.preferences.showSfxBadges,
                            onCheckedChange = { v -> onUpdatePrefs { it.copy(showSfxBadges = v) } },
                        )
                        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)
                        PrefToggleRow(
                            title = "低光增強",
                            checked = uiState.preferences.enhanceLowLight,
                            onCheckedChange = { v -> onUpdatePrefs { it.copy(enhanceLowLight = v) } },
                        )
                    }
                }
            }

            // Discreet, collapsed-by-default Advanced section
            item {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = NightInkLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                        .clickable { showAdvanced = !showAdvanced },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("進階設定", color = InkTextMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Icon(
                            imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = InkTextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (showAdvanced) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("背景模型接力順序", color = InkText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showAddModelDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = MatchaPrimary, modifier = Modifier.size(15.dp))
                                Text("新增", color = MatchaPrimary, fontSize = 12.sp)
                            }
                        }
                        val lastId = uiState.lastModelUsed
                        val lastMs = uiState.lastLatencyMs
                        if (lastId != null && lastMs != null) {
                            val lastName = uiState.modelConfigs.firstOrNull { it.id == lastId }?.displayName ?: lastId
                            val secText = String.format(Locale.US, "%.1f", lastMs / 1000.0)
                            Text(
                                text = "最近一次翻譯：$lastName（$secText 秒）",
                                color = InkTextMuted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }

                itemsIndexed(uiState.modelConfigs, key = { _, cfg -> cfg.id }) { idx, cfg ->
                    val state = uiState.modelStates[cfg.id]
                    val avail = computeAvailability(cfg, state, now, todayPacificDate)
                    val statusColor = when (avail.availability) {
                        ModelAvailability.READY -> MatchaPrimary
                        ModelAvailability.COOLDOWN, ModelAvailability.RPM_THROTTLED -> Color(0xFFFFD166)
                        ModelAvailability.DAILY_SLEEP -> CoralTertiary
                        ModelAvailability.UNAVAILABLE, ModelAvailability.DISABLED -> InkTextMuted
                    }
                    val callsToday = if (state?.pacificDate == todayPacificDate) state.callsToday else 0

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NightInkContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(28.dp),
                            ) {
                                IconButton(
                                    onClick = { onMoveModel(idx, -1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "上移", modifier = Modifier.size(14.dp))
                                }
                                IconButton(
                                    onClick = { onMoveModel(idx, 1) },
                                    enabled = idx < uiState.modelConfigs.lastIndex,
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "下移", modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(statusColor),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(cfg.displayName, color = InkText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    text = "${avail.availability.label} · 今日 $callsToday/${cfg.rpdHint}",
                                    color = InkTextMuted,
                                    fontSize = 10.sp,
                                )
                            }
                            if (cfg.isCustom) {
                                IconButton(
                                    onClick = { onRemoveCustomModel(cfg.id) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "移除", tint = CoralTertiary, modifier = Modifier.size(15.dp))
                                }
                            }
                            Switch(
                                checked = cfg.enabled,
                                onCheckedChange = { onToggleModelEnabled(cfg.id) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MatchaOnPrimary,
                                    checkedTrackColor = MatchaPrimary,
                                    uncheckedTrackColor = NightInkHighest,
                                    uncheckedThumbColor = InkTextMuted,
                                ),
                            )
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onResetModelStates, shape = RoundedCornerShape(6.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("重置冷卻", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onRestoreDefaultModels, shape = RoundedCornerShape(6.dp)) {
                            Text("恢復預設", fontSize = 12.sp)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showAddModelDialog) {
        var modelId by remember { mutableStateOf("") }
        var displayName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddModelDialog = false },
            containerColor = NightInkLow,
            shape = RoundedCornerShape(6.dp),
            title = { Text("新增模型 ID", color = InkText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = modelId,
                        onValueChange = { modelId = it },
                        label = { Text("Model ID") },
                        singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("顯示名稱（選填）") },
                        singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (modelId.isNotBlank()) {
                            onAddCustomModel(modelId, displayName)
                            showAddModelDialog = false
                        }
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatchaPrimary,
                        contentColor = MatchaOnPrimary,
                    ),
                ) {
                    Text("加入", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddModelDialog = false }) {
                    Text("取消", color = InkTextMuted)
                }
            },
        )
    }
}

@Composable
private fun PrefToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = InkText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MatchaOnPrimary,
                checkedTrackColor = MatchaPrimary,
                uncheckedTrackColor = NightInkHighest,
                uncheckedThumbColor = InkTextMuted,
            ),
        )
    }
}
