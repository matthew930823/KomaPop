package com.mangalens.app.ui.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.MotionEvent
import android.view.OrientationEventListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mangalens.app.data.model.AppPreferences
import com.mangalens.app.data.model.CaptureMode
import com.mangalens.app.data.model.TranslatedPageRecord
import com.mangalens.app.data.queue.BurstProgressSummary
import com.mangalens.app.data.queue.buildQueuePillSubtitle
import com.mangalens.app.ui.MangaLensUiState
import com.mangalens.app.ui.theme.CoralTertiary
import com.mangalens.app.ui.theme.ErrorContainerRed
import com.mangalens.app.ui.theme.InkOutlineVariant
import com.mangalens.app.ui.theme.InkText
import com.mangalens.app.ui.theme.InkTextMuted
import com.mangalens.app.ui.theme.MatchaOnPrimary
import com.mangalens.app.ui.theme.MatchaPrimary
import com.mangalens.app.ui.theme.NightInkBg
import com.mangalens.app.ui.theme.NightInkContainer
import com.mangalens.app.ui.theme.NightInkLow
import com.mangalens.app.ui.theme.NightInkLowest
import com.mangalens.app.ui.theme.OnErrorContainerRose
import com.mangalens.app.ui.theme.OnPaperCream
import com.mangalens.app.ui.theme.PaperCream
import com.mangalens.app.util.CameraOrientationHelper
import com.mangalens.app.util.DeviceOrientation
import com.mangalens.app.util.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    uiState: MangaLensUiState,
    resolveImageFile: (TranslatedPageRecord) -> File,
    onRegisterShutter: ((() -> Unit)?) -> Unit,
    onCapturedFile: (File) -> Unit,
    onGalleryImagesPicked: (List<Uri>) -> Unit,
    onSetCaptureMode: (CaptureMode) -> Unit,
    onOpenBurstReader: () -> Unit,
    onToggleDoublePage: () -> Unit,
    onOpenBooks: () -> Unit,
    onOpenSettings: () -> Unit,
    shouldRequestNotificationPermission: () -> Boolean,
    onNotificationPermissionRequested: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Non-blocking: whether granted or denied, background service still runs
    }

    fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            hasCameraPermission &&
            shouldRequestNotificationPermission() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            onNotificationPermissionRequested()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            if (uris.size > 1) maybeAskNotificationPermission()
            onGalleryImagesPicked(uris)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var deviceOrientation by remember { mutableStateOf(DeviceOrientation.PORTRAIT) }
    val iconRotation by animateFloatAsState(
        targetValue = deviceOrientation.iconRotationDegrees,
        label = "iconRotation",
    )

    LaunchedEffect(showShutterFlash) {
        if (showShutterFlash) {
            delay(110L)
            showShutterFlash = false
        }
    }

    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                val next = CameraOrientationHelper.resolveOrientation(orientation, deviceOrientation)
                if (next != deviceOrientation) {
                    deviceOrientation = next
                    imageCapture?.targetRotation = next.surfaceRotation
                }
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        onDispose { listener.disable() }
    }

    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(1200L)
            focusPoint = null
        }
    }

    fun takePhoto() {
        val cap = imageCapture ?: return
        if (isCapturing) return
        isCapturing = true
        captureError = null
        cap.targetRotation = deviceOrientation.surfaceRotation
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)

        val photoFile = File(context.cacheDir, "manga_capture_${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
        cap.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturing = false
                    if (uiState.preferences.captureMode == CaptureMode.BURST) {
                        showShutterFlash = true
                    }
                    onCapturedFile(photoFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    photoFile.delete()
                    captureError = "拍照失敗：${exception.message}"
                }
            },
        )
    }

    DisposableEffect(imageCapture, hasCameraPermission) {
        if (hasCameraPermission && imageCapture != null) {
            onRegisterShutter { takePhoto() }
        } else {
            onRegisterShutter(null)
        }
        onDispose { onRegisterShutter(null) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NightInkBg),
    ) {
        if (hasCameraPermission) {
            @SuppressLint("ClickableViewAccessibility")
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }

                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .setJpegQuality(92)
                            .setTargetRotation(deviceOrientation.surfaceRotation)
                            .build()

                        runCatching {
                            provider.unbindAll()
                            val boundCamera = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                capture,
                            )
                            camera = boundCamera
                            imageCapture = capture
                        }.onFailure {
                            captureError = "相機啟動失敗：${it.message}"
                        }
                    }, ContextCompat.getMainExecutor(ctx))

                    previewView.setOnTouchListener { _, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            camera?.cameraControl?.startFocusAndMetering(action)
                            focusPoint = Offset(event.x, event.y)
                        }
                        true
                    }
                    previewView
                },
            )

            PageFramingGuide(
                isDoublePage = uiState.preferences.doublePageMode,
                isDeviceLandscape = deviceOrientation.isLandscape,
                modifier = Modifier.fillMaxSize(),
            )

            // Subtle burst shutter flash feedback
            AnimatedVisibility(
                visible = showShutterFlash,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PaperCream.copy(alpha = 0.28f)),
                )
            }

            // Compact orientation badge in double-page spread mode
            if (uiState.preferences.doublePageMode) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = NightInkLow.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .rotate(iconRotation)
                        .border(1.dp, MatchaPrimary, RoundedCornerShape(4.dp)),
                ) {
                    Text(
                        text = if (deviceOrientation.isLandscape) "橫拍跨頁" else "直拍跨頁",
                        color = MatchaPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            focusPoint?.let { pt ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = MatchaPrimary,
                        radius = 32.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = MatchaPrimary,
                        radius = 4.dp.toPx(),
                        center = pt,
                    )
                }
                val labelOffsetX = with(density) { (pt.x - 44.dp.toPx()).roundToInt() }
                val labelOffsetY = with(density) { (pt.y + 40.dp.toPx()).roundToInt() }
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = NightInkLow.copy(alpha = 0.88f),
                    modifier = Modifier
                        .offset { IntOffset(labelOffsetX.coerceAtLeast(16), labelOffsetY.coerceAtLeast(16)) }
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(4.dp)),
                ) {
                    Text(
                        text = "已對焦書頁",
                        color = InkText,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = MatchaPrimary,
                    modifier = Modifier.size(64.dp),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "需要相機權限來拍攝日本漫畫",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "按下快門定格後，畫面會送往你設定的翻譯金鑰進行處理。",
                    color = InkTextMuted,
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatchaPrimary,
                        contentColor = MatchaOnPrimary,
                    ),
                ) {
                    Text("允許使用相機", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text("前往系統設定開啟權限", color = InkText)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = MatchaPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("先從相簿選圖測試", color = MatchaPrimary)
                }
            }
        }

        // Top Overlay Bar (Stitch Screen 1)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val activeLabel = if (uiState.activeBook.id == AppPreferences.DEFAULT_BOOK_ID) {
                    "輸入這次要翻譯的漫畫"
                } else {
                    "正在翻譯：${uiState.activeBook.title}"
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = NightInkContainer.copy(alpha = 0.92f),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(50))
                        .clickable { onOpenBooks() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = "書櫃",
                            tint = MatchaPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = activeLabel,
                            color = InkText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "切換漫畫",
                            tint = InkTextMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasCameraPermission) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (torchEnabled) MatchaPrimary else NightInkContainer.copy(alpha = 0.92f),
                                )
                                .border(
                                    1.dp,
                                    if (torchEnabled) MatchaPrimary else InkOutlineVariant,
                                    RoundedCornerShape(6.dp),
                                )
                                .clickable {
                                    val next = !torchEnabled
                                    camera?.cameraControl?.enableTorch(next)
                                    torchEnabled = next
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = "閃光燈",
                                tint = if (torchEnabled) MatchaOnPrimary else InkText,
                                modifier = Modifier
                                    .size(19.dp)
                                    .rotate(iconRotation),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(NightInkContainer.copy(alpha = 0.92f))
                            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                            .clickable { onOpenSettings() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "設定",
                            tint = InkText,
                            modifier = Modifier
                                .size(19.dp)
                                .rotate(iconRotation),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.preferences.apiKey.isBlank(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = PaperCream,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MatchaPrimary, RoundedCornerShape(6.dp))
                        .clickable { onOpenSettings() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = OnPaperCream,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "首次使用請先貼上免費 API Key（點此前往設定）",
                            color = OnPaperCream,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            captureError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ErrorContainerRed,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        color = OnErrorContainerRose,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }

        // Bottom controls stack: Queue Pill + Mode Toggle + One-Handed Shutter Dock (Stitch Screen 6)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val burstProgress = uiState.burstProgress
            val latestRecord = uiState.latestBurstRecord

            AnimatedVisibility(
                visible = burstProgress.hasPages,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut(),
            ) {
                BurstQueuePill(
                    progress = burstProgress,
                    thumbnailFile = latestRecord?.let(resolveImageFile),
                    onStartReading = onOpenBurstReader,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 10.dp),
                )
            }

            // Compact 單拍 | 連拍 segmented capture-mode pill
            Row(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(NightInkLowest.copy(alpha = 0.92f))
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                CaptureMode.entries.forEach { mode ->
                    val selected = uiState.preferences.captureMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) MatchaPrimary else Color.Transparent)
                            .clickable {
                                if (mode == CaptureMode.BURST) maybeAskNotificationPermission()
                                onSetCaptureMode(mode)
                            }
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.displayName,
                            color = if (selected) MatchaOnPrimary else InkTextMuted,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NightInkBg.copy(alpha = 0.88f))
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left: Gallery button ("選圖", supports multi-select)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .width(64.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(NightInkContainer)
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                        .clickable { galleryLauncher.launch("image/*") },
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "選圖",
                        tint = InkText,
                        modifier = Modifier
                            .size(19.dp)
                            .rotate(iconRotation),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "選圖",
                        color = InkText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                // Center: Tactile Paper-Cream double-ring shutter button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, PaperCream, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(if (isCapturing) MatchaPrimary else PaperCream)
                        .clickable(enabled = hasCameraPermission && !isCapturing) { takePhoto() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .border(1.8.dp, OnPaperCream.copy(alpha = 0.35f), CircleShape),
                    )
                }

                // Right: Vertical stacked 單頁 / 跨頁 pill toggle
                Column(
                    modifier = Modifier
                        .width(64.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(NightInkContainer)
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                        .padding(3.dp)
                        .clickable { onToggleDoublePage() },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val isDouble = uiState.preferences.doublePageMode
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (!isDouble) MatchaPrimary else NightInkContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "單頁",
                            color = if (!isDouble) MatchaOnPrimary else InkTextMuted,
                            fontSize = 12.sp,
                            fontWeight = if (!isDouble) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isDouble) MatchaPrimary else NightInkContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "跨頁",
                            color = if (isDouble) MatchaOnPrimary else InkTextMuted,
                            fontSize = 12.sp,
                            fontWeight = if (isDouble) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BurstQueuePill(
    progress: BurstProgressSummary,
    thumbnailFile: File?,
    onStartReading: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumb by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = thumbnailFile?.absolutePath) {
        value = if (thumbnailFile != null) {
            withContext(Dispatchers.IO) {
                ImageProcessor.decodeThumbnail(thumbnailFile, maxDimension = 180)
            }
        } else {
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = NightInkLow.copy(alpha = 0.94f),
        modifier = modifier.border(1.dp, MatchaPrimary.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Left: mini manga thumbnail with total badge
            Box(modifier = Modifier.size(44.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(5.dp))
                        .background(NightInkLowest)
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(5.dp)),
                ) {
                    thumb?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "最新頁面縮圖",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(PaperCream)
                        .border(1.dp, NightInkBg, CircleShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "${progress.total}",
                        color = OnPaperCream,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Center: progress indicator + title + quiet subtitle
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when {
                        progress.isActive -> {
                            CircularProgressIndicator(
                                color = MatchaPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        progress.failed > 0 -> {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = CoralTertiary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MatchaPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Text(
                        text = "已完成 ${progress.done} / ${progress.total} 頁",
                        color = InkText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Text(
                    text = buildQueuePillSubtitle(progress),
                    color = InkTextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Right: prominent 開始閱讀 button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(MatchaPrimary)
                    .clickable { onStartReading() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "開始閱讀",
                    color = MatchaOnPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MatchaOnPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun PageFramingGuide(
    isDoublePage: Boolean,
    isDeviceLandscape: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val marginH = when {
            isDoublePage && isDeviceLandscape -> size.width * 0.06f
            isDoublePage -> size.width * 0.04f
            else -> size.width * 0.08f
        }
        val top = if (isDoublePage && isDeviceLandscape) size.height * 0.13f else size.height * 0.18f
        val bottom = if (isDoublePage && isDeviceLandscape) size.height * 0.83f else size.height * 0.78f
        val left = marginH
        val right = size.width - marginH
        val cornerLen = 28.dp.toPx()
        val stroke = 2.dp.toPx()
        val guideColor = PaperCream.copy(alpha = 0.72f)

        // Top-left
        drawLine(guideColor, Offset(left, top), Offset(left + cornerLen, top), stroke)
        drawLine(guideColor, Offset(left, top), Offset(left, top + cornerLen), stroke)
        // Top-right
        drawLine(guideColor, Offset(right, top), Offset(right - cornerLen, top), stroke)
        drawLine(guideColor, Offset(right, top), Offset(right, top + cornerLen), stroke)
        // Bottom-left
        drawLine(guideColor, Offset(left, bottom), Offset(left + cornerLen, bottom), stroke)
        drawLine(guideColor, Offset(left, bottom), Offset(left, bottom - cornerLen), stroke)
        // Bottom-right
        drawLine(guideColor, Offset(right, bottom), Offset(right - cornerLen, bottom), stroke)
        drawLine(guideColor, Offset(right, bottom), Offset(right, bottom - cornerLen), stroke)

        if (isDoublePage) {
            if (isDeviceLandscape) {
                // Phone held sideways -> book spine runs horizontally across the preview
                val midY = (top + bottom) / 2f
                drawLine(
                    color = MatchaPrimary.copy(alpha = 0.6f),
                    start = Offset(left + 12.dp.toPx(), midY),
                    end = Offset(right - 12.dp.toPx(), midY),
                    strokeWidth = 1.6.dp.toPx(),
                )
            } else {
                // Phone held upright -> book spine runs vertically down the center
                val midX = size.width / 2f
                drawLine(
                    color = MatchaPrimary.copy(alpha = 0.6f),
                    start = Offset(midX, top + 12.dp.toPx()),
                    end = Offset(midX, bottom - 12.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx(),
                )
            }
        }
    }
}
