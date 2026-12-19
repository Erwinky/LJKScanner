@file:OptIn(ExperimentalMaterial3Api::class)
package com.example.ljk

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider

data class Cfg(val title: String, val n: Int, val opts: Int, val key: String)

object Store {
    fun load(c: Context): Cfg {
        val p = c.getSharedPreferences("ljk", 0); val n = p.getInt("n", 20)
        return Cfg(p.getString("title", "Ulangan Harian")!!, n, p.getInt("opts", 4), p.getString("key", "")!!.padEnd(n, '-').take(n))
    }
    fun save(c: Context, f: Cfg) = c.getSharedPreferences("ljk", 0).edit()
        .putString("title", f.title).putInt("n", f.n).putInt("opts", f.opts).putString("key", f.key).apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var cfg by remember { mutableStateOf(Store.load(ctx)) }
    var tab by remember { mutableIntStateOf(0) }
    val update = { c: Cfg -> cfg = c; Store.save(ctx, c) }
    Scaffold(bottomBar = {
        NavigationBar {
            listOf("Buat LJK", "Kunci", "Pindai").forEachIndexed { i, t ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(t) })
            }
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) { 0 -> SheetScreen(cfg, update); 1 -> KeyScreen(cfg, update); else -> ScanScreen(cfg) }
        }
    }
}

@Composable
fun SheetScreen(cfg: Cfg, update: (Cfg) -> Unit) {
    val ctx = LocalContext.current
    var nText by remember { mutableStateOf(cfg.n.toString()) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Buat LJK", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(cfg.title, { update(cfg.copy(title = it)) }, label = { Text("Judul ujian") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(nText, {
            nText = it.filter(Char::isDigit).take(3)
            nText.toIntOrNull()?.takeIf { v -> v in 1..100 }?.let { v -> update(cfg.copy(n = v, key = cfg.key.padEnd(v, '-').take(v))) }
        }, label = { Text("Jumlah soal (1-100)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Pilihan:")
            listOf(3, 4, 5).forEach { FilterChip(cfg.opts == it, { update(cfg.copy(opts = it)) }, label = { Text("A-${'A' + it - 1}") }) }
        }
        Button(onClick = {
            val f = createSheetPdf(ctx, cfg.title, cfg.n, cfg.opts)
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "Cetak / bagikan LJK"))
        }, modifier = Modifier.fillMaxWidth()) { Text("Buat PDF & cetak/bagikan") }
        Text("Cetak di kertas A4 dengan skala 100% (jangan 'fit to page') agar pemindaian akurat.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun KeyScreen(cfg: Cfg, update: (Cfg) -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text("Kunci Jawaban", style = MaterialTheme.typography.headlineSmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(List(cfg.n) { it }) { _, q ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${q + 1}.", Modifier.width(36.dp))
                    for (o in 0 until cfg.opts) {
                        val ch = 'A' + o
                        FilterChip(cfg.key[q] == ch, {
                            val k = cfg.key.toCharArray(); k[q] = ch; update(cfg.copy(key = String(k)))
                        }, label = { Text(ch.toString()) })
                    }
                }
            }
        }
    }
}

@Composable
fun ScanScreen(cfg: Cfg) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    var answers by remember { mutableStateOf<IntArray?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val res = answers
    if (res != null) { Result(cfg, res) { answers = null; message = null }; return }

    if (!granted) {
        Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Button({ launcher.launch(Manifest.permission.CAMERA) }) { Text("Izinkan kamera") }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        AndroidView(factory = { c ->
            PreviewView(c).also { pv ->
                val fut = ProcessCameraProvider.getInstance(c)
                fut.addListener({
                    val p = fut.get()
                    val prev = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                    p.unbindAll(); p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, prev, capture)
                }, ContextCompat.getMainExecutor(c))
            }
        }, modifier = Modifier.weight(1f).fillMaxWidth())
        message?.let { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth().padding(12.dp), onClick = {
            busy = true; message = null
            capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rot = image.imageInfo.rotationDegrees
                    var bmp: Bitmap = image.toBitmap(); image.close()
                    if (rot != 0) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
                    val b = bmp
                    Thread {
                        val o = Scanner.scan(b, cfg.n, cfg.opts)
                        answers = o.answers; message = o.error; busy = false
                    }.start()
                }
                override fun onError(e: ImageCaptureException) { message = e.message; busy = false }
            })
        }) { Text(if (busy) "Memproses..." else "Pindai LJK") }
    }
}

@Composable
fun Result(cfg: Cfg, ans: IntArray, again: () -> Unit) {
    fun ok(q: Int) = ans[q] >= 0 && cfg.key[q] == 'A' + ans[q]
    val correct = (0 until cfg.n).count { ok(it) }
    Column(Modifier.padding(16.dp)) {
        Text("Skor: ${"%.1f".format(correct * 100f / cfg.n)}", style = MaterialTheme.typography.headlineMedium)
        Text("Benar $correct dari ${cfg.n}")
        if (cfg.key.contains('-')) Text("Perhatian: kunci jawaban belum lengkap.", color = MaterialTheme.colorScheme.error)
        Button(again, Modifier.padding(vertical = 8.dp)) { Text("Pindai lagi") }
        LazyColumn {
            itemsIndexed(List(cfg.n) { it }) { _, q ->
                val a = when (ans[q]) { -1 -> "kosong"; -2 -> "ganda"; else -> ('A' + ans[q]).toString() }
                Text("${q + 1}.  Jawab: $a   Kunci: ${cfg.key[q]}   ${if (ok(q)) "✓" else "✗"}", Modifier.padding(vertical = 2.dp))
            }
        }
    }
}
