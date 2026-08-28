package pl.scanprice.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as CanvasSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import pl.scanprice.RateState
import pl.scanprice.ScanViewModel
import pl.scanprice.currency.MoneyFormatter
import pl.scanprice.ui.theme.Gold
import pl.scanprice.ui.theme.Mint
import pl.scanprice.ui.theme.Muted
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val TAG = "ScanPrice"

@Composable
fun ScanScreen(viewModel: ScanViewModel) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (hasPermission) {
        CameraScanContent(viewModel)
    } else {
        PermissionRationale(
            onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
        )
    }
}

@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraScanContent(viewModel: ScanViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val textRecognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            runCatching { cameraProviderFuture.get().unbindAll() }
            textRecognizer.close()
            analysisExecutor.shutdown()
        }
    }

    BackHandler(enabled = uiState.product != null) {
        viewModel.dismissProduct()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PreviewView(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    cameraProviderFuture.addListener(
                        {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also { useCase ->
                                useCase.surfaceProvider = this.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .setTargetResolution(Size(1280, 720))
                                .build()
                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val mediaImage = imageProxy.image
                                if (mediaImage == null) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                val input = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees,
                                )
                                textRecognizer.process(input)
                                    .addOnSuccessListener { visionText ->
                                        val lines = visionText.text
                                            .split('\n', '\r')
                                            .map { it.trim() }
                                            .filter { it.isNotEmpty() }
                                        if (lines.isNotEmpty()) {
                                            viewModel.onOcrLines(lines)
                                        }
                                    }
                                    .addOnFailureListener { error ->
                                        Log.w(TAG, "OCR failed", error)
                                    }
                                    .addOnCompleteListener {
                                        imageProxy.close()
                                    }
                            }
                            runCatching {
                                cameraProvider.unbindAll()
                                val camera = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis,
                                )
                                post {
                                    val center = meteringPointFactory.createPoint(
                                        width / 2f,
                                        height / 2f,
                                    )
                                    camera.cameraControl.startFocusAndMetering(
                                        FocusMeteringAction.Builder(center)
                                            .setAutoCancelDuration(2, TimeUnit.SECONDS)
                                            .build(),
                                    )
                                }
                            }.onFailure { error ->
                                Log.e(TAG, "Camera bind failed", error)
                            }
                        },
                        ContextCompat.getMainExecutor(viewContext),
                    )
                }
            },
        )

        ScanOverlay()

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 16.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RateChip(uiState.rate, onRetry = viewModel::refreshRate)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
                .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = uiState.ocrStatus,
                color = Gold,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (uiState.liveText.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = uiState.liveText,
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Przyłóż aparat blisko ceny, aż tutaj pojawi się tekst z etykiety.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }

        uiState.product?.let { product ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                ProductResultCard(
                    product = product,
                    rateState = uiState.rate,
                    onDismiss = viewModel::dismissProduct,
                )
            }
        }
    }
}

@Composable
private fun RateChip(rateState: RateState, onRetry: () -> Unit) {
    val text = when (rateState) {
        RateState.Loading -> "Pobieranie kursu NBP…"
        is RateState.Ready -> MoneyFormatter.rate(rateState.rate.plnPerEur)
        is RateState.Error -> "Brak kursu NBP"
    }
    Column(
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            color = if (rateState is RateState.Error) Color(0xFFFF8A8A) else Mint,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (rateState is RateState.Error) {
            TextButton(onClick = onRetry) {
                Text("Spróbuj ponownie", color = Gold)
            }
        }
    }
}

@Composable
private fun ScanOverlay() {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val holeWidth = size.width * 0.78f
        val holeHeight = size.height * 0.28f
        val left = (size.width - holeWidth) / 2f
        val top = (size.height - holeHeight) / 2.4f
        drawRect(Color.Black.copy(alpha = 0.45f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = CanvasSize(holeWidth, holeHeight),
            cornerRadius = CornerRadius(48f, 48f),
            blendMode = BlendMode.Clear,
        )
        drawRoundRect(
            color = Gold.copy(alpha = 0.92f),
            topLeft = Offset(left, top),
            size = CanvasSize(holeWidth, holeHeight),
            cornerRadius = CornerRadius(48f, 48f),
            style = Stroke(width = 6f),
        )
    }
}

@Composable
private fun PermissionRationale(
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0D))
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Potrzebuję tylnego aparatu",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Aplikacja od razu skanuje etykietę z ceną. Bez dostępu do aparatu nie odczyta euro z metki.",
                style = MaterialTheme.typography.bodyLarge,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRequest) {
                Text("Włącz aparat")
            }
            TextButton(onClick = onOpenSettings) {
                Text("Otwórz ustawienia")
            }
        }
    }
}
