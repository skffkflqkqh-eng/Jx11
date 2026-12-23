package com.example.jx11mapper

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme { MapperScreen() }
        }
    }

    @Composable
    private fun MapperScreen() {
        var profiles by remember { mutableStateOf(Jx11Prefs.getProfiles(this)) }
        var activeProfile by remember { mutableStateOf(Jx11Prefs.DEFAULT_PROFILE) }
        var lastPkg by remember { mutableStateOf(Jx11Prefs.getLastForegroundPkg(this)) }

        var distance by remember(activeProfile) {
            mutableFloatStateOf(Jx11Prefs.getScrollProfile(this, activeProfile).distanceRatio)
        }
        var duration by remember(activeProfile) {
            mutableFloatStateOf(Jx11Prefs.getScrollProfile(this, activeProfile).durationMs.toFloat())
        }
        var invert by remember(activeProfile) {
            mutableStateOf(Jx11Prefs.getScrollProfile(this, activeProfile).invertWheel)
        }

        var detectedCode by remember { mutableIntStateOf(Jx11Prefs.getLastKeyCode(this)) }
        var selectedPress by remember { mutableStateOf(PressType.SINGLE) }
        var selectedAction by remember(activeProfile, detectedCode, selectedPress) {
            mutableStateOf(
                if (detectedCode > 0) Jx11Prefs.getMapping(this, activeProfile, detectedCode, selectedPress)
                else ButtonAction.PASS_THROUGH
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("JX-11 프로필 & 키 매핑", style = MaterialTheme.typography.headlineSmall)

            Button(
                onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("접근성 서비스 켜기 (필수)")
            }

            HorizontalDivider()

            Text("편집 중인 프로필: $activeProfile", style = MaterialTheme.typography.titleSmall)
            profiles.forEach { profile ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { activeProfile = profile }, modifier = Modifier.weight(1f)) {
                        Text("${if (profile == activeProfile) "✓ " else ""}$profile")
                    }
                    if (profile != Jx11Prefs.DEFAULT_PROFILE) {
                        TextButton(onClick = {
                            Jx11Prefs.removeProfile(this@MainActivity, profile)
                            profiles = Jx11Prefs.getProfiles(this@MainActivity)
                            if (activeProfile == profile) activeProfile = Jx11Prefs.DEFAULT_PROFILE
                        }) { Text("삭제") }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val latest = Jx11Prefs.getLastForegroundPkg(this@MainActivity)
                    lastPkg = latest
                    if (latest.isNotEmpty()) {
                        Jx11Prefs.addProfile(this@MainActivity, latest)
                        profiles = Jx11Prefs.getProfiles(this@MainActivity)
                        activeProfile = latest
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (lastPkg.isNotEmpty()) "직전 앱 프로필 추가 ($lastPkg)"
                    else "다른 앱을 한 번 열었다 돌아온 뒤 누르기"
                )
            }

            HorizontalDivider()

            Text("스크롤 이동 거리: ${(distance * 100).toInt()}%")
            Slider(
                value = distance,
                onValueChange = {
                    distance = it
                    Jx11Prefs.saveScrollProfile(this@MainActivity, activeProfile, distance, duration.toLong(), invert)
                },
                valueRange = 0.10f..0.85f
            )

            Text("스크롤 시간(작을수록 빠름): ${duration.toInt()} ms")
            Slider(
                value = duration,
                onValueChange = {
                    duration = it
                    Jx11Prefs.saveScrollProfile(this@MainActivity, activeProfile, distance, duration.toLong(), invert)
                },
                valueRange = 60f..800f
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("휠 방향 반전", modifier = Modifier.weight(1f))
                Switch(
                    checked = invert,
                    onCheckedChange = {
                        invert = it
                        Jx11Prefs.saveScrollProfile(this@MainActivity, activeProfile, distance, duration.toLong(), invert)
                    }
                )
            }

            HorizontalDivider()

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (detectedCode > 0) "최근 감지 키코드: $detectedCode" else "JX-11 버튼을 눌러보세요",
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    detectedCode = Jx11Prefs.getLastKeyCode(this@MainActivity)
                    lastPkg = Jx11Prefs.getLastForegroundPkg(this@MainActivity)
                }) { Text("새로고침") }
            }

            if (detectedCode > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PressType.entries.forEach { press ->
                        OutlinedButton(onClick = { selectedPress = press }, modifier = Modifier.weight(1f)) {
                            Text("${if (selectedPress == press) "✓ " else ""}${press.label}")
                        }
                    }
                }
                ButtonAction.entries.forEach { action ->
                    OutlinedButton(
                        onClick = {
                            selectedAction = action
                            Jx11Prefs.setMapping(this@MainActivity, activeProfile, detectedCode, selectedPress, action)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${if (selectedAction == action) "✓ " else ""}${action.label}")
                    }
                }
            }
        }
    }
}
