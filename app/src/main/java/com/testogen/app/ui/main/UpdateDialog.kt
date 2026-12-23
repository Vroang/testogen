package com.testogen.app.ui.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.testogen.app.R
import com.testogen.app.ui.LocalAppContainer
import com.testogen.app.ui.components.ShrinkingPicture
import com.testogen.app.ui.components.breathing
import com.testogen.app.ui.theme.Palette
import com.testogen.app.update.ReleaseInfo
import com.testogen.app.update.UpdateState

/** Предложение установить новую версию и прогресс её скачивания. */
@Composable
fun UpdateDialog() {
    val updater = LocalAppContainer.current.updater
    val state by updater.state.collectAsStateWithLifecycle()

    // Предложение и скачивание — одно и то же окно (один вызов): сова в нём стоит на месте, меняется только текст
    val download = state as? UpdateState.Downloading
    val release = download?.release ?: (state as? UpdateState.Available)?.release
    if (release != null) OwlUpdateDialog(release, download, updater::install, updater::dismiss)

    (state as? UpdateState.Failed)?.let { s ->
        AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Не получилось обновить") },
            text = { Text(s.message) },
            confirmButton = { TextButton(onClick = { updater.install(s.release) }) { Text("Ещё раз") } },
            dismissButton = { TextButton(onClick = updater::dismiss) { Text("Закрыть") } },
            containerColor = Palette.Surface,
        )
    }
}

/** Окно с совой: предложение обновиться, а когда [download] не null — ход скачивания. */
@Composable
private fun OwlUpdateDialog(
    release: ReleaseInfo,
    download: UpdateState.Downloading?,
    onInstall: (ReleaseInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val downloading = download != null
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        text = {
            ShrinkingPicture(R.drawable.owl_codes, height = 136.dp, pictureModifier = Modifier.breathing(downloading)) {
                // Оба текста занимают место всегда, виден один: размер окна не меняется, и сова не сдвигается
                Box(contentAlignment = Alignment.TopCenter) {
                    UpdateText("Есть новая версия", visible = !downloading) {
                        Text("Установить ${release.versionName}? Вопросы и тесты сохранятся.", textAlign = TextAlign.Center)
                    }
                    UpdateText("Скачиваю обновление", visible = downloading) {
                        DownloadProgress(if (downloading) download.progress else 0f)
                    }
                }
            }
        },
        confirmButton = {
            if (downloading) {
                TextButton(onClick = onDismiss) { Text("Отмена") }
            } else {
                TextButton(onClick = { onInstall(release) }) { Text("Обновить") }
            }
        },
        dismissButton = if (downloading) null else ({ TextButton(onClick = onDismiss) { Text("Позже") } }),
        containerColor = Palette.Surface,
    )
}

@Composable
private fun UpdateText(title: String, visible: Boolean, body: @Composable () -> Unit) {
    Column(
        if (visible) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = AlertDialogDefaults.titleContentColor,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        body()
    }
}

/** Полоса и проценты; [target] — 0..1 или null, если размер файла ещё неизвестен. */
@Composable
private fun DownloadProgress(target: Float?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (target == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), strokeCap = StrokeCap.Round)
        } else {
            val progress by animateFloatAsState(target, tween(300), label = "download")
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), strokeCap = StrokeCap.Round)
        }
        Spacer(Modifier.height(10.dp))
        Text(target?.let { "${(it * 100).toInt()} %" }.orEmpty(), style = MaterialTheme.typography.bodyMedium)
    }
}
