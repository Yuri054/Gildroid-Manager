@file:OptIn(ExperimentalMaterial3Api::class)

package com.ordelees.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.oned.MultiFormatUPCEANReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Scans a product barcode (EAN-13, EAN-8, UPC-A, UPC-E) with the camera, or takes one typed in. */
@Composable
fun ScanScreen(onBack: () -> Unit, onBarcode: (String) -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted && !asked) permission.launch(Manifest.permission.CAMERA) }
    var typed by rememberSaveable { mutableStateOf("") }
    val view = LocalView.current
    val done = remember { AtomicBoolean(false) }
    fun found(code: String) {
        if (done.compareAndSet(false, true)) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            onBarcode(code)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan a barcode") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            Box(
                Modifier.weight(1f).fillMaxWidth().background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (granted) {
                    CameraPreview(onCode = { view.post { found(it) } })
                    Box(
                        Modifier
                            .fillMaxWidth(0.8f)
                            .height(140.dp)
                            .border(BorderStroke(3.dp, Color.White.copy(alpha = 0.85f)), RoundedCornerShape(16.dp)),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text(
                            "Ordelees needs the camera to read barcodes. You can also type the number below.",
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        TextButton(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val valid = typed.length in 8..14
                OutlinedTextField(
                    typed,
                    { v -> typed = v.filter(Char::isDigit).take(14) },
                    label = { Text("Barcode number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (valid) found(typed) }),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { found(typed) }, enabled = valid) { Text("Look up") }
            }
            Text(
                "Point the camera at the barcode on the package.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun CameraPreview(onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            val reader = BarcodeReader()
            analysis.setAnalyzer(executor) { image -> reader.read(image)?.let(onCode); image.close() }
            runCatching {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            provider?.unbindAll()
            executor.shutdown()
        }
    }
    AndroidView({ previewView }, Modifier.fillMaxSize())
}

/** Reads retail barcodes from camera frames with ZXing, checking both orientations. */
private class BarcodeReader {
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    private val reader = MultiFormatUPCEANReader(hints)
    private var last: String? = null

    fun read(image: ImageProxy): String? {
        val plane = image.planes[0]
        val w = image.width
        val h = image.height
        val buf = plane.buffer
        val stride = plane.rowStride
        val data = ByteArray(w * h)
        buf.rewind()
        if (stride == w) {
            buf.get(data, 0, minOf(data.size, buf.remaining()))
        } else {
            val row = ByteArray(stride)
            for (y in 0 until h) {
                buf.position(y * stride)
                buf.get(row, 0, minOf(stride, buf.remaining()))
                System.arraycopy(row, 0, data, y * w, w)
            }
        }
        val code = decode(data, w, h) ?: decode(rotate(data, w, h), h, w) ?: return null
        // Take a code once it's read the same twice in a row, to avoid misreads.
        val confirmed = code == last
        last = code
        return if (confirmed) code else null
    }

    private fun decode(data: ByteArray, w: Int, h: Int): String? = try {
        val source = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
        reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    } catch (_: NotFoundException) {
        null
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }

    private fun rotate(data: ByteArray, w: Int, h: Int): ByteArray {
        val out = ByteArray(data.size)
        for (y in 0 until h) for (x in 0 until w) out[x * h + (h - 1 - y)] = data[y * w + x]
        return out
    }
}
