package app.vigor.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.vigor.AppViewModel
import app.vigor.data.AppData
import app.vigor.pose.PoseExercise
import app.vigor.pose.RepCounter
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executors

@Composable
fun CameraRepsScreen(vm: AppViewModel, data: AppData, exercise: PoseExercise, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val counter = remember { RepCounter(exercise) }
    var reps by remember { mutableIntStateOf(0) }
    var cue by remember { mutableStateOf("Mettiti in posizione") }
    var visible by remember { mutableStateOf(false) }
    var useFront by remember { mutableStateOf(true) }
    val best = data.progress["cam_${exercise.name}"]?.bestReps ?: 0
    val pop by animateFloatAsState(if (reps % 2 == 0) 1f else 1.08f, spring(Spring.DampingRatioHighBouncy), label = "pop")

    fun finish() {
        if (reps > 0) vm.saveCameraSet(exercise, reps)
        onClose()
    }
    BackHandler { finish() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraPreview(useFront) { pose ->
                if (counter.onPose(pose)) reps = counter.reps
                cue = counter.cue; visible = counter.visible
            }
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Serve la fotocamera per contare le ripetizioni. Le immagini restano sul telefono.", color = V.text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Pill("Consenti fotocamera") { ask.launch(Manifest.permission.CAMERA) }
            }
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ finish() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                Text(exercise.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Pill(if (useFront) "Frontale" else "Posteriore", color = Color.White, filled = false) { useFront = !useFront }
            }
            Text(exercise.setup, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$reps", color = if (best in 1 until reps) V.gold else Color.White, fontSize = 96.sp, fontWeight = FontWeight.Black, modifier = Modifier.scale(pop))
            Text(if (best > 0) (if (reps > best) "NUOVO RECORD! (era $best)" else "Record da battere: $best") else "Primo set: stabilisci il tuo record",
                color = V.gold, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(cue, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).background((if (visible) V.mint else V.ember).copy(alpha = 0.25f)).padding(horizontal = 16.dp, vertical = 10.dp))
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Azzera", color = Color.White, filled = false) { counter.reset(); reps = 0 }
                Pill("Fine serie · salva", color = V.mint) { finish() }
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraPreview(front: Boolean, onPose: (com.google.mlkit.vision.pose.Pose) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val detector = remember { PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()) }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(front) {
        val providerFuture = ProcessCameraProvider.getInstance(ctx)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                detector.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener { pose -> onPose(pose) }
                    .addOnCompleteListener { proxy.close() }
            }
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(owner, selector, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { runCatching { providerFuture.get().unbindAll() } }
    }
    DisposableEffect(Unit) { onDispose { detector.close(); executor.shutdown() } }
    AndroidView({ previewView }, Modifier.fillMaxSize())
}
