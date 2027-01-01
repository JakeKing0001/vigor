package app.vigor

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vigor.pose.PoseExercise
import app.vigor.science.Training
import app.vigor.ui.CameraRepsScreen
import app.vigor.ui.CoachScreen
import app.vigor.ui.DiaryScreen
import app.vigor.ui.Onboarding
import app.vigor.ui.ProfileScreen
import app.vigor.ui.ToastHost
import app.vigor.ui.TodayScreen
import app.vigor.ui.TrainScreen
import app.vigor.ui.V
import app.vigor.ui.PixelSky
import app.vigor.ui.PixelIcon
import app.vigor.ui.PixelSprite
import app.vigor.ui.Px
import app.vigor.ui.SmallShape
import app.vigor.ui.PanelShape
import app.vigor.ui.darken
import app.vigor.ui.VigorTheme
import app.vigor.ui.WorkoutRun

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openTab(intent)
        setContent { VigorTheme { App(vm) } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openTab(intent)
    }

    /** A tap on a coach message opens the screen it talks about. */
    private fun openTab(intent: android.content.Intent?) {
        val tab = intent?.getIntExtra(Reminders.EXTRA_TAB, -1) ?: -1
        if (tab in 0..4) vm.requestedTab.value = tab
    }

    override fun onResume() {
        super.onResume()
        vm.refreshOnOpen()
    }
}

private sealed interface Overlay {
    data object Workout : Overlay
    data class Camera(val ex: PoseExercise) : Overlay
    data object EditProfile : Overlay
}

@Composable
private fun App(vm: AppViewModel) {
    val data by vm.data.collectAsState()
    val toast by vm.toast.collectAsState()
    val params by vm.params.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    val requestedTab by vm.requestedTab.collectAsState()
    LaunchedEffect(requestedTab) { requestedTab?.let { tab = it; vm.requestedTab.value = null } }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshOnOpen() }

    Box(Modifier.fillMaxSize()) {
        PixelSky()
        if (!data.profile.onboarded) {
            Onboarding(data.profile) { p ->
                vm.finishOnboarding(p)
                val list = mutableListOf(Manifest.permission.ACTIVITY_RECOGNITION)
                if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.POST_NOTIFICATIONS
                perms.launch(list.toTypedArray())
            }
        } else {
            val t = remember(data, params) { vm.targets(data) }
            when (val o = overlay) {
                Overlay.Workout -> WorkoutRun(vm, remember { Training.nextWorkout(data, params) }) { overlay = null }
                is Overlay.Camera -> CameraRepsScreen(vm, data, o.ex) { overlay = null }
                Overlay.EditProfile -> Onboarding(data.profile, editing = true) { vm.updateProfile(it); overlay = null }
                null -> {
                    BackHandler(tab != 0) { tab = 0 }
                    AnimatedContent(tab, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.98f)) togetherWith fadeOut() }, label = "tab") { tb ->
                        when (tb) {
                            0 -> TodayScreen(vm, data, t, onOpenTrain = { tab = 2 }, onOpenDiary = { tab = 1 })
                            1 -> DiaryScreen(vm, data, t)
                            2 -> TrainScreen(vm, data, onStart = { overlay = Overlay.Workout }, onCamera = { overlay = Overlay.Camera(it) })
                            3 -> CoachScreen(vm, data, t)
                            else -> ProfileScreen(vm, data) { overlay = Overlay.EditProfile }
                        }
                    }
                    // fade the content out under the floating bar
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, V.bg.copy(alpha = 0.92f)))))
                    BottomBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
                }
            }
        }
        ToastHost(toast) { vm.toast.value = null }
    }
}

@Composable
private fun BottomBar(selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    val items = listOf(
        Triple(PixelIcon.SUN, "Oggi", V.gold), Triple(PixelIcon.SCROLL, "Diario", V.ember), Triple(PixelIcon.SWORD, "Allena", V.mint),
        Triple(PixelIcon.CRYSTAL, "Coach", V.purple), Triple(PixelIcon.HELMET, "Eroe", V.blue)
    )
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth()
            .clip(PanelShape).background(androidx.compose.ui.graphics.Color(0xFA121730)).border(2.dp, V.edge, PanelShape).padding(6.dp)
    ) {
        items.forEachIndexed { i, (icon, label, tint) ->
            val sel = i == selected
            val s by animateFloatAsState(if (sel) 1.15f else 1f, spring(Spring.DampingRatioHighBouncy), label = "nav")
            Column(
                Modifier.weight(1f).clip(SmallShape)
                    .background(if (sel) darken(tint, 0.7f) else androidx.compose.ui.graphics.Color.Transparent)
                    .then(if (sel) Modifier.border(2.dp, darken(tint, 0.3f), SmallShape) else Modifier)
                    .clickable(remember { MutableInteractionSource() }, null) { onSelect(i) }.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PixelSprite(icon, if (sel) tint else V.faint, 26.dp, Modifier.scale(s))
                Spacer(Modifier.height(3.dp))
                Text(label.uppercase(), color = if (sel) V.text else V.sub, fontSize = 9.sp, fontFamily = Px)
            }
        }
    }
}
