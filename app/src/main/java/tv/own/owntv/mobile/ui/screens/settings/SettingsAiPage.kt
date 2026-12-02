package tv.own.owntv.mobile.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import tv.own.owntv.mobile.R
import tv.own.owntv.mobile.ui.components.MobileIcons
import tv.own.owntv.mobile.ui.screens.chatbot.AiProvider
import tv.own.owntv.mobile.ui.screens.chatbot.AiSettings
import tv.own.owntv.mobile.ui.stage.LocalStagePalette
import tv.own.owntv.mobile.ui.stage.StageButton
import tv.own.owntv.mobile.ui.stage.StageButtonStyle
import tv.own.owntv.mobile.ui.stage.StageSettingRow
import tv.own.owntv.mobile.ui.stage.StageSwitch
import tv.own.owntv.mobile.ui.stage.StageTextRow
import tv.own.owntv.mobile.ui.stage.stageText

/** Settings › App › KI-Assistent: the Cockpit provider, API key and model. Live-saved. */
@Composable
fun SettingsAiPage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var provider by remember { mutableStateOf(AiSettings.provider(context)) }
    var apiKey by remember { mutableStateOf(AiSettings.apiKey(context)) }
    var model by remember { mutableStateOf(AiSettings.model(context).ifBlank { provider.defaultModel }) }
    var webSearch by remember { mutableStateOf(AiSettings.webSearch(context)) }

    fun persist(p: AiProvider, k: String, m: String, w: Boolean = webSearch) = AiSettings.save(context, p, k, m, w)

    SettingsStagePage(modifier) {
        item(key = "note") { PageNote(stringResource(R.string.chatbot_body)) }
        item(key = "provider") {
            Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.chatbot_provider), style = stageText(15f, 700), color = LocalStagePalette.current.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProvider.entries.forEach { p ->
                        val selected = p == provider
                        StageButton(
                            onClick = {
                                val m = p.defaultModel
                                provider = p
                                model = m
                                persist(p, apiKey, m)
                            },
                            text = p.displayName,
                            style = if (selected) StageButtonStyle.PRIMARY else StageButtonStyle.SECONDARY,
                            small = true,
                        )
                    }
                }
            }
        }
        item(key = "key") {
            StageTextRow(
                icon = MobileIcons.Lock,
                label = stringResource(R.string.chatbot_api_key),
                value = apiKey,
                onSave = { k -> apiKey = k; persist(provider, k, model) },
                password = true,
            )
        }
        item(key = "model") {
            StageTextRow(
                icon = MobileIcons.Edit,
                label = stringResource(R.string.chatbot_model),
                value = model,
                onSave = { m -> model = m; persist(provider, apiKey, m) },
                placeholder = provider.defaultModel,
            )
        }
        item(key = "websearch") {
            StageSettingRow(
                title = stringResource(R.string.chatbot_web_search),
                icon = MobileIcons.Search,
                subtitle = stringResource(R.string.chatbot_web_search_desc),
                role = Role.Switch,
                onClick = { webSearch = !webSearch; persist(provider, apiKey, model, webSearch) },
            ) { StageSwitch(webSearch) }
        }
    }
}
