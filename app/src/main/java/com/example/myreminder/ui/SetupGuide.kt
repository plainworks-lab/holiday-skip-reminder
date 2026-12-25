package com.example.myreminder.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.myreminder.R

internal enum class SetupGuidePage {
    HOME,
    HOLIDAYS,
    CATEGORIES,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SetupGuide(
    page: SetupGuidePage,
    open: (SetupGuidePage) -> Unit,
    close: () -> Unit,
    calendar: @Composable () -> Unit,
    categories: @Composable () -> Unit,
) {
    BackHandler {
        when (page) {
            SetupGuidePage.HOME -> close()
            SetupGuidePage.HOLIDAYS,
            SetupGuidePage.CATEGORIES,
            -> open(SetupGuidePage.HOME)
        }
    }

    val title = when (page) {
        SetupGuidePage.HOME -> "はじめての設定"
        SetupGuidePage.HOLIDAYS -> "休日設定"
        SetupGuidePage.CATEGORIES -> "カテゴリー設定"
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(text = title) },
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
                navigationIcon = {
                    if (page != SetupGuidePage.HOME) {
                        IconButton(onClick = { open(SetupGuidePage.HOME) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "戻る",
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        key(page) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (page) {
                    SetupGuidePage.HOME -> SetupGuideHome(
                        open = open,
                        close = close,
                    )
                    SetupGuidePage.HOLIDAYS -> calendar()
                    SetupGuidePage.CATEGORIES -> categories()
                }
            }
        }
    }
}

@Composable
private fun SetupGuideHome(
    open: (SetupGuidePage) -> Unit,
    close: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "使い始める前に、必要に応じて休日やカテゴリーを設定できます。",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = "今はスキップして使い始めることもできます。これらの設定は、あとから設定画面でいつでも見直したり変更したりできます。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(8.dp))

        FilledTonalButton(
            onClick = { open(SetupGuidePage.HOLIDAYS) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(text = "休日を設定する")
        }

        FilledTonalButton(
            onClick = { open(SetupGuidePage.CATEGORIES) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(text = "カテゴリーを設定する")
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(onClick = close, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(text = "使い始める")
        }
        OutlinedButton(onClick = close, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(text = "あとで設定する")
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.setup_motivation_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.setup_motivation_reason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.setup_motivation_goal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
