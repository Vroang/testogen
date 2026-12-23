package com.testogen.app.ui.generate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.testogen.app.AppContainer
import com.testogen.app.R
import com.testogen.app.data.db.GenerationJobEntity
import com.testogen.app.data.db.QuestionEntity
import com.testogen.app.data.topicKey
import com.testogen.app.ui.LocalAppContainer
import com.testogen.app.ui.components.BackHeader
import com.testogen.app.ui.components.IconBadge
import com.testogen.app.ui.components.PrimaryButton
import com.testogen.app.ui.components.OwlHeading
import com.testogen.app.ui.components.OwlImage
import com.testogen.app.ui.components.QuestionCard
import com.testogen.app.ui.components.SecondaryButton
import com.testogen.app.ui.components.SectionLabel
import com.testogen.app.ui.components.SkeletonCard
import com.testogen.app.ui.components.SoftCard
import com.testogen.app.ui.components.breathing
import com.testogen.app.ui.theme.LocalDimens
import com.testogen.app.ui.theme.Palette
import com.testogen.app.ui.money
import com.testogen.app.util.plural
import com.testogen.app.work.GenerationJobs
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class JobViewModel(private val c: AppContainer, private val jobId: Long) : ViewModel() {
    val job: StateFlow<GenerationJobEntity?> = c.jobs.observe(jobId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val questions: StateFlow<List<QuestionEntity>> = c.database.questions().observeByJob(jobId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun cancel() = viewModelScope.launch { c.jobs.cancel(jobId) }
    fun retry() = viewModelScope.launch { c.jobs.retry(jobId) }
}

/** Ход генерации: этап, плавный прогресс и появляющиеся вопросы. */
@Composable
fun JobScreen(
    jobId: Long,
    onBack: () -> Unit,
    onOpenTopic: (key: String, title: String) -> Unit,
    onEditQuestion: (Long) -> Unit,
    onSource: (QuestionEntity) -> Unit,
) {
    val container = LocalAppContainer.current
    val vm: JobViewModel = viewModel(key = "job-$jobId") { JobViewModel(container, jobId) }
    val job by vm.job.collectAsStateWithLifecycle()
    val questions by vm.questions.collectAsStateWithLifecycle()
    val pad = LocalDimens.current.screenPadding

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") { BackHeader("Создание вопросов", onBack) }
        item(key = "status") {
            // Темы созданных вопросов: у генерации по нескольким параграфам их несколько
            val topics = questions.map { it.topicKey to it.topic }.distinct().ifEmpty { job?.let { listOf(topicKey(it.title) to it.title) }.orEmpty() }
            job?.let { StatusCard(it, topics, vm::cancel, vm::retry, onBack, onOpenTopic, Modifier.padding(horizontal = pad)) }
        }
        if (questions.isNotEmpty()) {
            item(key = "label") {
                SectionLabel("Новые вопросы", Modifier.padding(horizontal = pad))
            }
        }
        itemsIndexed(questions, key = { _, q -> q.id }, contentType = { _, _ -> "question" }) { i, q ->
            QuestionCard(
                q,
                number = i + 1,
                onEdit = { onEditQuestion(q.id) },
                onSource = { onSource(q) },
                modifier = Modifier
                    .padding(horizontal = pad)
                    .animateItem(fadeInSpec = tween(400), placementSpec = tween(300)),
            )
        }
        val running = job?.status == "running" || job?.status == "queued"
        if (running) {
            if (questions.isEmpty()) item(key = "label-wait") { SectionLabel("Новые вопросы", Modifier.padding(horizontal = pad)) }
            items(2, key = { "skeleton-$it" }, contentType = { "skeleton" }) {
                SkeletonCard(Modifier.padding(horizontal = pad).animateItem(fadeOutSpec = tween(200)))
            }
        }
    }
}

/**
 * Состояние задания: сова пишет, пока оно идёт или ждёт, и радуется, когда готово; ошибка и остановка — значок
 * предупреждения. Место под картинку всегда одно и то же, поэтому при смене высота карточки не скачет.
 */
@Composable
private fun StatusPicture(status: String, working: Boolean) {
    Crossfade(
        targetState = when (status) {
            "done", "failed", "cancelled" -> status
            else -> "running"
        },
        animationSpec = tween(350),
        label = "statusPicture",
    ) { state ->
        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
            when (state) {
                "done" -> OwlImage(R.drawable.owl_done)
                "failed", "cancelled" -> IconBadge(Icons.Filled.Warning, size = 64.dp)
                else -> OwlImage(R.drawable.owl_writes, Modifier.breathing(working))
            }
        }
    }
}

@Composable
private fun StatusCard(
    job: GenerationJobEntity,
    topics: List<Pair<String, String>>,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
    onOpenTopic: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = job.status == "running" || job.status == "queued"
    val target = if (job.total > 0) job.saved.toFloat() / job.total else 0f
    val progress by animateFloatAsState(target, tween(700), label = "jobProgress")

    SoftCard(modifier.fillMaxWidth()) {
        OwlHeading(
            title = job.title,
            owl = { StatusPicture(job.status, working = running && job.stage != GenerationJobs.STAGE_OFFLINE) },
            // При крупном системном шрифте рядом с совой остаётся узкий столбик — текст уходит под неё
            stacked = LocalDensity.current.fontScale > 1.15f,
        ) {
            Column {
                Text(job.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                AnimatedContent(
                    targetState = when (job.status) {
                        "done" -> "Готово!"
                        "failed" -> "Остановилось из-за ошибки"
                        "cancelled" -> "Остановлено"
                        else -> job.stage.ifBlank { "Готовлю задание…" }
                    },
                    transitionSpec = {
                        (fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 2 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 2 })
                    },
                    label = "stage",
                ) { text ->
                    Text(text, style = MaterialTheme.typography.bodyLarge, color = Palette.TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = Palette.Primary,
            trackColor = Palette.SurfaceSunken,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Готово ${job.saved} из ${job.total}" +
                (if (job.dropped > 0) " · отсеяно ${job.dropped}" else "") +
                (if (job.costUsd > 0) " · ${money(job.costUsd)}" else ""),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextSecondary,
        )
        job.error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodyLarge, color = Palette.Error)
        }
        Spacer(Modifier.height(16.dp))
        when {
            running -> {
                Text(
                    "Можно свернуть приложение — работа продолжится.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextHint,
                    textAlign = TextAlign.Start,
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Остановить", onCancel, Modifier.fillMaxWidth())
            }
            job.status == "done" -> {
                if (topics.size == 1) {
                    PrimaryButton("Открыть тему", { onOpenTopic(topics[0].first, topics[0].second) }, Modifier.fillMaxWidth())
                } else {
                    topics.forEach { (key, title) ->
                        PrimaryButton(title, { onOpenTopic(key, title) }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Готово", onDone, Modifier.fillMaxWidth())
            }
            else -> {
                val left = job.total - job.saved
                PrimaryButton(
                    "Продолжить: ещё $left ${plural(left, "вопрос", "вопроса", "вопросов")}",
                    onRetry,
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
