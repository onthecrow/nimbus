package com.onthecrow.cmp_animation_playground

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.onthecrow.cmp_animation_playground.playground.PlaygroundScreen
import com.onthecrow.cmp_animation_playground.spiky.SpikePlaygroundScreen
import com.onthecrow.cmp_animation_playground.spiky.SpikyButtonsScreen

private val AppBackground = Color(0xFF07070C)

@Composable
@Preview
fun App() {
    MaterialTheme {
        // The sandbox screen is opened by default (tab 0).
        var tab by remember { mutableIntStateOf(0) }
        Column(
            Modifier
                .fillMaxSize()
                .background(AppBackground)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            PrimaryTabRow(selectedTabIndex = tab, containerColor = AppBackground, contentColor = Color(0xFFEDEDF5)) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Песочница") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Орбы") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Кнопки") })
            }
            Column(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> SpikePlaygroundScreen()
                    1 -> PlaygroundScreen()
                    else -> SpikyButtonsScreen()
                }
            }
        }
    }
}
