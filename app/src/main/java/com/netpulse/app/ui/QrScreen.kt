package com.netpulse.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.netpulse.app.AppViewModel
import com.netpulse.app.R
import com.netpulse.app.net.QrWifi
import com.netpulse.app.net.WifiQr
import java.io.File

@Composable
fun QrScreen(vm: AppViewModel) {
    var mode by remember { mutableStateOf(0) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BackHeader(R.string.wifi_qr) { vm.wifiPage = 0 }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text(stringResource(R.string.qr_scan)) })
            FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text(stringResource(R.string.qr_make)) })
        }
        if (mode == 0) QrScanPane() else QrMakePane(vm)
    }
}

@Composable
private fun ColumnScope.QrScanPane() {
    val ctx = LocalContext.current
    var hasCam by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCam = it }
    var found by remember { mutableStateOf<WifiQr?>(null) }
    val addLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    if (found == null) {
        if (!hasCam) {
            Text(stringResource(R.string.qr_cam_needed))
            Button(onClick = { camLauncher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.grant))
            }
        } else {
            QrScanner(Modifier.fillMaxWidth().height(300.dp)) { raw -> QrWifi.parse(raw)?.let { found = it } }
            Text(stringResource(R.string.qr_hint), style = MaterialTheme.typography.bodySmall)
        }
    } else {
        val q = found!!
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(stringResource(R.string.qr_found, q.ssid), fontWeight = FontWeight.Bold)
                Text(
                    if (q.type.equals("nopass", true)) stringResource(R.string.qr_sec_open) else q.type.uppercase(),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Button(onClick = { connectWifi(ctx, q) { addLauncher.launch(it) } }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.qr_connect))
        }
        OutlinedButton(onClick = { found = null }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.qr_scan_again))
        }
    }
}

private fun connectWifi(ctx: Context, q: WifiQr, launch: (Intent) -> Unit) {
    val open = q.type.equals("nopass", true) || q.pass.isEmpty()
    if (Build.VERSION.SDK_INT >= 30 && !q.type.equals("WEP", true)) {
        val b = WifiNetworkSuggestion.Builder().setSsid(q.ssid)
        if (!open) {
            if (q.type.equals("SAE", true)) b.setWpa3Passphrase(q.pass) else b.setWpa2Passphrase(q.pass)
        }
        val intent = Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
            .putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(b.build()))
        launch(intent)
    } else {
        // Android cũ: chép mật khẩu rồi mở cài đặt Wi-Fi để người dùng dán
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("wifi", q.pass))
        Toast.makeText(ctx, ctx.getString(R.string.qr_copied), Toast.LENGTH_LONG).show()
        launch(Intent(Settings.ACTION_WIFI_SETTINGS))
    }
}

@Composable
private fun ColumnScope.QrMakePane(vm: AppViewModel) {
    val ctx = LocalContext.current
    var ssid by remember { mutableStateOf(vm.wifi?.ssid ?: "") }
    var pass by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = ssid, onValueChange = { ssid = it }, singleLine = true,
        label = { Text(stringResource(R.string.qr_ssid)) }, modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !open, onClick = { open = false }, label = { Text(stringResource(R.string.qr_sec_wpa)) })
        FilterChip(selected = open, onClick = { open = true }, label = { Text(stringResource(R.string.qr_sec_open)) })
    }
    if (!open) {
        OutlinedTextField(
            value = pass, onValueChange = { pass = it }, singleLine = true,
            label = { Text(stringResource(R.string.qr_pass)) }, modifier = Modifier.fillMaxWidth(),
        )
    }
    if (ssid.isNotBlank()) {
        val bmp = remember(ssid, pass, open) { QrWifi.bitmap(QrWifi.build(ssid, pass, open)) }
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(260.dp).align(Alignment.CenterHorizontally),
        )
        Button(
            onClick = {
                try {
                    val dir = File(ctx.cacheDir, "qr").apply { mkdirs() }
                    val f = File(dir, "wifi_qr.png")
                    f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("image/png")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.qr_share)) }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun QrScanner(modifier: Modifier, onResult: (String) -> Unit) {
    val owner = LocalLifecycleOwner.current
    AndroidView(
        modifier = modifier,
        factory = { c ->
            val pv = PreviewView(c)
            val future = ProcessCameraProvider.getInstance(c)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                val scanner = BarcodeScanning.getClient(
                    BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
                )
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(ContextCompat.getMainExecutor(c)) { proxy ->
                    val img = proxy.image
                    if (img == null) {
                        proxy.close()
                    } else {
                        scanner.process(InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees))
                            .addOnSuccessListener { list -> list.firstOrNull()?.rawValue?.let(onResult) }
                            .addOnCompleteListener { proxy.close() }
                    }
                }
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(c))
            pv
        },
    )
}
