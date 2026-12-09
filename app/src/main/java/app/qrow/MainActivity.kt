package app.qrow

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.File
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var db: Db

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        db = Db(applicationContext)
        setContent {
            QrTheme { App(db) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) db.close()
    }
}

// ---------- Тема ----------

private val LightColors = lightColorScheme(
    primary = Color(0xFF3F51B5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001258),
    secondaryContainer = Color(0xFFE0E0F9),
    background = Color(0xFFFBF8FF),
    surface = Color(0xFFFBF8FF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB8C3FF),
    onPrimary = Color(0xFF0B2087),
    primaryContainer = Color(0xFF283598),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondaryContainer = Color(0xFF424659),
    background = Color(0xFF121318),
    surface = Color(0xFF121318),
)

@Composable
private fun QrTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}

// ---------- Вспомогательное ----------

private fun dateFmt() = SimpleDateFormat("dd MMM, HH:mm:ss", Locale.getDefault())
private fun dateFmtFull() = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())

private fun formatName(format: Int): String = when (format) {
    Barcode.FORMAT_QR_CODE -> "QR"
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_CODE_128 -> "Code 128"
    Barcode.FORMAT_CODE_39 -> "Code 39"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
    Barcode.FORMAT_PDF417 -> "PDF417"
    Barcode.FORMAT_AZTEC -> "Aztec"
    else -> FORMAT_OTHER
}

// В базе хранится нейтральное значение, а перевод подставляется при показе и экспорте.
// "Другое" оставлено для записей, сохранённых версиями до 1.0.3.
private const val FORMAT_OTHER = "Other"

private fun displayFormat(context: Context, format: String): String =
    if (format == FORMAT_OTHER || format == "Другое") context.getString(R.string.format_other) else format

// ---------- Корневой экран ----------

@Composable
private fun App(db: Db) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var scans by remember { mutableStateOf(db.all()) }
    var lastScanned by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(value = false) }
    var showSettings by remember { mutableStateOf(value = false) }
    var soundOn by remember { mutableStateOf(AppSettings.sound(context)) }
    var vibrationOn by remember { mutableStateOf(AppSettings.vibration(context)) }
    var skipDuplicates by remember { mutableStateOf(AppSettings.skipDuplicates(context)) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Показывает сообщение с кнопкой «Отменить»; предыдущее сообщение закрывается
    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = context.getString(R.string.undo),
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    // Защита от повторной записи одного и того же кода подряд
    val lastValue = remember { arrayOf<String?>(null) }
    val lastTime = remember { longArrayOf(0L) }
    val tone = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }
    DisposableEffect(Unit) { onDispose { tone.release() } }

    fun onScan(content: String, format: String) {
        val now = System.currentTimeMillis()
        if ((content == lastValue[0]) && ((now - lastTime[0]) < 3000)) {
            lastTime[0] = now
            return
        }
        lastValue[0] = content
        lastTime[0] = now
        if (skipDuplicates && scans.any { it.content == content }) {
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(context.getString(R.string.already_in_table))
            }
            return
        }
        db.insert(content, format)
        scans = db.all()
        lastScanned = content
        if (soundOn) tone.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        if (vibrationOn) AppSettings.vibrate(context)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Rounded.QrCodeScanner, null) },
                    label = { Text(stringResource(R.string.tab_scanner)) },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (scans.isNotEmpty()) Badge { Text(scans.size.toString()) }
                            },
                        ) { Icon(Icons.Rounded.TableChart, null) }
                    },
                    label = { Text(stringResource(R.string.tab_table)) },
                )
            }
        },
        floatingActionButton = {
            if ((tab == 1) && scans.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallFloatingActionButton(
                        onClick = { exportXlsx(context, scans, open = true) },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.open_in_sheets)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    ExtendedFloatingActionButton(
                        onClick = { exportXlsx(context, scans) },
                        icon = { Icon(Icons.Rounded.FileDownload, null) },
                        text = { Text(stringResource(R.string.export_excel)) },
                    )
                }
            }
        }
    ) { padding ->
        // Камера заходит под статус-бар, поэтому сверху отступ не применяем
        Box(Modifier.padding(bottom = padding.calculateBottomPadding()).fillMaxSize()) {
            if (tab == 0) {
                ScannerScreen(lastScanned, ::onScan, onLanguage = { showSettings = true })
            } else {
                TableScreen(
                    scans = scans,
                    onDelete = { id ->
                        val removed = scans.firstOrNull { it.id == id }
                        db.delete(id)
                        scans = db.all()
                        if (removed != null) {
                            showUndo(context.getString(R.string.record_deleted)) {
                                db.restore(listOf(removed))
                                scans = db.all()
                            }
                        }
                    },
                    onLanguage = { showSettings = true },
                ) { confirmClear = true }
            }
        }
    }

    if (showSettings) {
        val current = AppLanguage.get(context)
        SettingsDialog(
            currentLanguage = current,
            sound = soundOn,
            vibration = vibrationOn,
            skipDuplicates = skipDuplicates,
            onSkipDuplicates = { skipDuplicates = it; AppSettings.setSkipDuplicates(context, it) },
            onSound = { soundOn = it; AppSettings.setSound(context, it) },
            onVibration = {
                vibrationOn = it
                AppSettings.setVibration(context, it)
                if (it) AppSettings.vibrate(context)
            },
            onSelect = { lang ->
                showSettings = false
                if (lang != current) {
                    AppLanguage.set(context, lang)
                    (context as? Activity)?.recreate()
                }
            },
            onDismiss = { showSettings = false }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = { Icon(Icons.Rounded.DeleteSweep, null) },
            title = { Text(stringResource(R.string.clear_title)) },
            text = { Text(stringResource(R.string.clear_message, scans.size)) },
            confirmButton = {
                TextButton(onClick = {
                    val backup = scans
                    db.clear()
                    scans = emptyList()
                    lastValue[0] = null
                    lastScanned = null
                    confirmClear = false
                    showUndo(context.getString(R.string.table_cleared)) {
                        db.restore(backup)
                        scans = db.all()
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

// ---------- Настройки ----------

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsDialog(
    currentLanguage: String,
    sound: Boolean,
    vibration: Boolean,
    skipDuplicates: Boolean,
    onSound: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onSkipDuplicates: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        AppLanguage.SYSTEM to stringResource(R.string.language_system),
        AppLanguage.EN to stringResource(R.string.language_en),
        AppLanguage.RU to stringResource(R.string.language_ru),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Settings, null) },
        title = { Text(stringResource(R.string.settings)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SwitchRow(stringResource(R.string.scan_sound), sound, onSound)
                SwitchRow(stringResource(R.string.scan_vibration), vibration, onVibration)
                SwitchRow(stringResource(R.string.skip_duplicates), skipDuplicates, onSkipDuplicates)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Language, null,
                        Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.language),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                options.forEach { (code, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(code) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = code == currentLanguage, onClick = { onSelect(code) })
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
                val context = LocalContext.current
                ActionRow(Icons.Rounded.Star, stringResource(R.string.rate_app)) { openRatePage(context) }
                ActionRow(Icons.Rounded.Mail, stringResource(R.string.send_feedback)) { sendFeedback(context) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew, null,
            Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Страница приложения в Google Play (для отладочной сборки открываем ту же, что и у релиза)
private const val PLAY_APP_ID = "app.qrow"
private const val FEEDBACK_EMAIL = "zakharov.studio.official@gmail.com"

private fun openRatePage(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PLAY_APP_ID")))
    } catch (e: ActivityNotFoundException) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PLAY_APP_ID"))
            )
        } catch (e2: ActivityNotFoundException) {
            Toast.makeText(context, context.getString(R.string.no_browser), Toast.LENGTH_LONG).show()
        }
    }
}

private fun sendFeedback(context: Context) {
    val version = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (e: Exception) {
        ""
    }
    val body = "\n\n---\nQRow $version, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
    val mail = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:")
        putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.feedback_subject))
        putExtra(Intent.EXTRA_TEXT, body)
    }
    try {
        context.startActivity(mail)
    } catch (e: ActivityNotFoundException) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("email", FEEDBACK_EMAIL))
        Toast.makeText(context, context.getString(R.string.no_mail_app, FEEDBACK_EMAIL), Toast.LENGTH_LONG).show()
    }
}

// ---------- Сканер ----------

@Composable
private fun ScannerScreen(
    lastScanned: String?,
    onScan: (String, String) -> Unit,
    onLanguage: () -> Unit
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    if (!granted) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    Icons.Rounded.CameraAlt, null,
                    Modifier.padding(24.dp).size(40.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.camera_needed), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.camera_explain),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                Text(stringResource(R.string.allow))
            }
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        var camera by remember { mutableStateOf<Camera?>(null) }
        var torchOn by remember { mutableStateOf(value = false) }
        var zoom by remember { mutableFloatStateOf(1f) }

        CameraPreview(onScan, onCamera = {
            camera = it
            torchOn = false
            zoom = 1f
        })
        ScanOverlay()

        val cam = camera
        val hasFlash = cam?.cameraInfo?.hasFlashUnit() == true
        var maxZoomRatio by remember { mutableFloatStateOf(1f) }
        DisposableEffect(cam) {
            val liveData = cam?.cameraInfo?.zoomState
            val observer = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> {
                maxZoomRatio = it.maxZoomRatio
            }
            liveData?.observeForever(observer)
            onDispose { liveData?.removeObserver(observer) }
        }
        val maxZoom = minOf(maxZoomRatio, 8f)
        val overlayButtons = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.4f),
            contentColor = Color.White
        )

        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = {
                    torchOn = !torchOn
                    cam?.cameraControl?.enableTorch(torchOn)
                },
                enabled = hasFlash,
                colors = if (torchOn) IconButtonDefaults.filledIconButtonColors() else overlayButtons
            ) {
                Icon(
                    if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    contentDescription = stringResource(R.string.flashlight)
                )
            }
            Text(
                stringResource(R.string.point_camera),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium
            )
            // Справа кнопка языка; её ширина равна ширине кнопки фонарика, подсказка остаётся по центру
            FilledTonalIconButton(onClick = onLanguage, colors = overlayButtons) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings))
            }
        }

        if (maxZoom > 1.05f) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = if (lastScanned != null) 112.dp else 24.dp),
                shape = RoundedCornerShape(28.dp),
                color = Color.Black.copy(alpha = 0.4f)
            ) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("1×", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = zoom,
                        onValueChange = {
                            zoom = it
                            cam?.cameraControl?.setZoomRatio(it)
                        },
                        valueRange = 1f..maxZoom,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                        )
                    )
                    Text(
                        String.format(Locale.US, "%.1f×", zoom),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.width(40.dp),
                        textAlign = TextAlign.End
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = lastScanned != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut()
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle, null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            stringResource(R.string.added_to_table),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            lastScanned.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** Затемнение с «окном» видоискателя и бегущей линией. */
@Composable
private fun ScanOverlay() {
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "scan")
    val progress by transition.animateFloat(
        initialValue = 0.05f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "line"
    )
    Canvas(
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val side = minOf(size.width, size.height) * 0.68f
        val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f - size.height * 0.04f)
        val radius = CornerRadius(28.dp.toPx())

        drawRect(Color.Black.copy(alpha = 0.55f))
        drawRoundRect(Color.Black, topLeft, Size(side, side), radius, blendMode = BlendMode.Clear)
        drawRoundRect(
            Color.White.copy(alpha = 0.9f), topLeft, Size(side, side), radius,
            style = Stroke(width = 3.dp.toPx())
        )
        val y = topLeft.y + side * progress
        val inset = 20.dp.toPx()
        drawLine(
            accent, Offset(topLeft.x + inset, y), Offset(topLeft.x + side - inset, y),
            strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round
        )
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraPreview(onScan: (String, String) -> Unit, onCamera: (Camera) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScan by rememberUpdatedState(onScan)
    val currentOnCamera by rememberUpdatedState(onCamera)
    val scanner = remember { BarcodeScanning.getClient() }
    val providerHolder = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    DisposableEffect(Unit) {
        onDispose {
            // Отпускаем камеру (и фонарик) при уходе с вкладки «Сканер»
            providerHolder[0]?.unbindAll()
            scanner.close()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(ContextCompat.getMainExecutor(ctx)) { proxy ->
                    @OptIn(ExperimentalGetImage::class)
                    val media = proxy.image
                    if (media == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    val image = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                    scanner.process(image)
                        .addOnSuccessListener { codes ->
                            codes.firstOrNull { !it.rawValue.isNullOrEmpty() }?.let {
                                currentOnScan(it.rawValue!!, formatName(it.format))
                            }
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                providerHolder[0] = provider
                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis
                )
                currentOnCamera(camera)
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

// ---------- Таблица ----------

@Composable
private fun TableScreen(
    scans: List<Scan>,
    onDelete: (Long) -> Unit,
    onLanguage: () -> Unit,
    onClear: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val visible = if (q.isEmpty()) scans else scans.filter {
        it.content.contains(q, ignoreCase = true) ||
            displayFormat(context, it.format).contains(q, ignoreCase = true)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.records),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    when {
                        scans.isEmpty() -> stringResource(R.string.nothing_scanned)
                        q.isNotEmpty() -> stringResource(R.string.found, visible.size, scans.size)
                        else -> stringResource(R.string.total, scans.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onLanguage) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings))
            }
            if (scans.isNotEmpty()) {
                FilledTonalIconButton(onClick = onClear) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.clear_table_cd))
                }
            }
        }

        if (scans.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(
                        Icons.Rounded.QrCodeScanner, null,
                        Modifier.padding(28.dp).size(48.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.empty_hint),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear_search))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp)
        )

        if (visible.isEmpty()) {
            Text(
                stringResource(R.string.nothing_found),
                Modifier.fillMaxWidth().padding(32.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(visible, key = { it.id }) { scan ->
                // Номер берём из полного списка, чтобы при поиске он не менялся
                val number = scans.size - scans.indexOf(scan)
                ScanCard(
                    number = number,
                    scan = scan,
                    onCopy = {
                        clipboard.setText(AnnotatedString(scan.content))
                        Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                    },
                    onDelete = { onDelete(scan.id) }
                )
            }
        }
    }
}

@Composable
private fun ScanCard(number: Int, scan: Scan, onCopy: () -> Unit, onDelete: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onCopy),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Text(
                    scan.content,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            displayFormat(LocalContext.current, scan.format),
                            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        dateFmt().format(Date(scan.ts)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Close, contentDescription = stringResource(R.string.delete_record),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------- Экспорт ----------

private fun exportXlsx(context: Context, scans: List<Scan>, open: Boolean = false) {
    try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "qrow_$stamp.xlsx")
        // В файле — по порядку сканирования (старые сверху)
        val rows = scans.reversed().mapIndexed { i, s ->
            listOf(
                (i + 1).toString(), dateFmtFull().format(Date(s.ts)), s.content,
                displayFormat(context, s.format)
            )
        }
        val header = listOf(
            context.getString(R.string.col_number),
            context.getString(R.string.col_datetime),
            context.getString(R.string.col_data),
            context.getString(R.string.col_type)
        )
        file.outputStream().use { XlsxWriter.write(it, header, rows) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        if (open) {
            // Открыть файл прямо в приложении для таблиц (Google Таблицы, Excel и т. п.)
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(view, context.getString(R.string.open_in_sheets)))
        } else {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, context.getString(R.string.export_excel)))
        }
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.no_sheets_app), Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        Toast.makeText(
            context, context.getString(R.string.export_failed, e.message.orEmpty()), Toast.LENGTH_LONG
        ).show()
    }
}
