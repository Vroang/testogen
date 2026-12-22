package com.testogen.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.testogen.app.BuildConfig
import com.testogen.app.ai.AiClient
import com.testogen.app.ai.AiException
import com.testogen.app.ai.Provider
import com.testogen.app.data.prefs.AppPrefs
import com.testogen.app.data.prefs.KeysRepository
import com.testogen.app.ui.money
import com.testogen.app.ui.LocalAppContainer
import com.testogen.app.ui.components.BackHeader
import com.testogen.app.ui.components.IconBadge
import com.testogen.app.ui.components.SectionLabel
import com.testogen.app.ui.components.SoftCard
import com.testogen.app.ui.theme.AppIcons
import com.testogen.app.ui.theme.LocalDimens
import com.testogen.app.ui.theme.Palette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SettingsViewModel(private val keys: KeysRepository, private val ai: AiClient, private val prefs: AppPrefs) : ViewModel() {
    var deepSeek by mutableStateOf("")
        private set
    var openRouter by mutableStateOf("")
        private set
    var loaded by mutableStateOf(false)
        private set
    /** Курс доллара в поле ввода (как набрано). */
    var rateText by mutableStateOf("")
        private set

    init {
        viewModelScope.launch {
            deepSeek = keys.deepSeekKey.first()
            openRouter = keys.openRouterKey.first()
            rateText = formatRate(prefs.usdRate.first())
            loaded = true
        }
    }

    fun onRateChange(raw: String) {
        rateText = raw.filter { it.isDigit() || it == ',' || it == '.' }.take(7)
        val value = rateText.replace(',', '.').toDoubleOrNull()
        if (value != null && value in 1.0..10_000.0) viewModelScope.launch { prefs.setUsdRate(value) }
    }

    private fun formatRate(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString().replace('.', ',')

    /** Итог проверки ключа: текст и успех. */
    var checks by mutableStateOf<Map<Provider, CheckResult>>(emptyMap())
        private set
    var checking by mutableStateOf<Provider?>(null)
        private set

    fun onDeepSeekChange(raw: String) {
        deepSeek = KeysRepository.cleanKey(raw)
        checks = checks - Provider.DEEPSEEK
        viewModelScope.launch { keys.setDeepSeekKey(deepSeek) }
    }

    fun onOpenRouterChange(raw: String) {
        openRouter = KeysRepository.cleanKey(raw)
        checks = checks - Provider.OPENROUTER
        viewModelScope.launch { keys.setOpenRouterKey(openRouter) }
    }

    fun check(provider: Provider) {
        if (checking != null) return
        checking = provider
        viewModelScope.launch {
            // Дождаться, пока свежевставленный ключ сохранится
            if (provider == Provider.DEEPSEEK) keys.setDeepSeekKey(deepSeek) else keys.setOpenRouterKey(openRouter)
            val result = try {
                val balance = ai.balance(provider)
                if (balance == null) CheckResult("Ключ не задан", null, false) else CheckResult("Ключ работает", balance.usd, true)
            } catch (e: AiException) {
                CheckResult(e.message ?: "Ошибка", null, false)
            }
            checks = checks + (provider to result)
            checking = null
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenAiLog: () -> Unit, onOpenRules: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: SettingsViewModel = viewModel { SettingsViewModel(container.keys, container.ai, container.prefs) }
    val pad = LocalDimens.current.screenPadding
    val videoAvailable by container.tutorial.available.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { container.tutorial.lookUp() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(LocalDimens.current.gap),
    ) {
        item(key = "header") { BackHeader("Настройки", onBack) }
        item(key = "ai-label") { SectionLabel("Нейросеть", Modifier.padding(horizontal = pad)) }
        item(key = "keys") {
            SoftCard(Modifier.fillMaxWidth().padding(horizontal = pad)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(AppIcons.Key, size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Text("Ключи доступа", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(16.dp))
                KeyField(
                    label = "DeepSeek — основной",
                    hint = "Ключ с сайта platform.deepseek.com, раздел API keys",
                    value = vm.deepSeek,
                    enabled = vm.loaded,
                    onChange = vm::onDeepSeekChange,
                    checking = vm.checking == Provider.DEEPSEEK,
                    check = vm.checks[Provider.DEEPSEEK],
                    onCheck = { vm.check(Provider.DEEPSEEK) },
                )
                Spacer(Modifier.height(18.dp))
                KeyField(
                    label = "OpenRouter — запасной",
                    hint = "Используется, если DeepSeek недоступен. Ключ с openrouter.ai/keys",
                    value = vm.openRouter,
                    enabled = vm.loaded,
                    onChange = vm::onOpenRouterChange,
                    checking = vm.checking == Provider.OPENROUTER,
                    check = vm.checks[Provider.OPENROUTER],
                    onCheck = { vm.check(Provider.OPENROUTER) },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ключи хранятся только на этом телефоне и не попадают в резервные копии.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "rate") {
            SoftCard(Modifier.fillMaxWidth().padding(horizontal = pad)) {
                Text("Курс доллара", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Цены нейросети приходят в долларах; по этому курсу приложение показывает и рубли.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = vm.rateText,
                    onValueChange = vm::onRateChange,
                    enabled = vm.loaded,
                    singleLine = true,
                    suffix = { Text("₽ за 1 $") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Palette.Background,
                        focusedContainerColor = Palette.Surface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item(key = "rules") {
            NavRow(AppIcons.Quiz, "Правила для нейросети", "Чего не делать при создании вопросов", onOpenRules, Modifier.padding(horizontal = pad))
        }
        item(key = "log") {
            NavRow(AppIcons.Receipt, "Журнал запросов", "Сколько потрачено на нейросеть", onOpenAiLog, Modifier.padding(horizontal = pad))
        }
        // Пока ролик не выложен к релизу (и не скачан), строки нет
        if (videoAvailable) item(key = "tutorial") {
            val saved = remember { container.tutorial.saved() != null }
            NavRow(
                Icons.Filled.PlayArrow,
                "Как пользоваться",
                if (saved) "Обучающий ролик — уже на телефоне" else "Обучающий ролик (скачается один раз)",
                container.tutorial::watch,
                Modifier.padding(horizontal = pad),
            )
        }
        item(key = "version") {
            Text(
                "ТестоГен ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextHint,
                modifier = Modifier.padding(horizontal = pad, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SoftCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, size = 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Palette.TextSecondary)
        }
    }
}

@Composable
private fun KeyField(
    label: String,
    hint: String,
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    checking: Boolean,
    check: CheckResult?,
    onCheck: () -> Unit,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    Text(label, style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        singleLine = true,
        placeholder = { Text("Вставьте ключ") },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        trailingIcon = {
            if (value.isNotEmpty()) {
                TextButton(onClick = { visible = !visible }) { Text(if (visible) "Скрыть" else "Показать") }
            }
        },
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = Palette.Background,
            focusedContainerColor = Palette.Surface,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(4.dp))
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (value.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCheck, enabled = !checking) { Text(if (checking) "Проверяю…" else "Проверить ключ") }
            check?.let { c ->
                val text = if (c.usd != null) "${c.text}, на счёте ${money(c.usd)}" else c.text
                Text(text, style = MaterialTheme.typography.bodyMedium, color = if (c.ok) Palette.Primary else Palette.Error, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Итог проверки ключа. */
data class CheckResult(val text: String, val usd: Double?, val ok: Boolean)
