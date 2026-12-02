package tv.own.owntv.mobile.ui.screens.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import tv.own.owntv.core.live.LiveKey
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.core.live.serialize
import tv.own.owntv.core.settings.SettingsRepository
import tv.own.owntv.mobile.R
import tv.own.owntv.mobile.ui.components.MobileIcons
import tv.own.owntv.mobile.ui.screens.live.LiveCategory
import tv.own.owntv.mobile.ui.screens.live.LiveViewModel
import tv.own.owntv.mobile.ui.stage.StageSearchField

/**
 * The phone's category browser: the live provider's channel categories, favourites pinned to the top.
 * A search bar filters the list by name. Picking one selects it on the shared [LiveViewModel] and
 * hands control to Live TV, which opens on it.
 */
@Composable
fun CategoriesScreen(
    onOpenLive: (LiveKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: LiveViewModel = koinViewModel()
    val settings: SettingsRepository = koinInject()
    val scope = rememberCoroutineScope()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val favorites by settings.favoriteCategories.collectAsStateWithLifecycle(initialValue = emptySet())
    var query by remember { mutableStateOf("") }

    val provider = categories.filter { it.builtIn == null }
    val sorted = remember(provider, favorites) {
        provider.sortedByDescending { it.key.serialize() in favorites }
    }
    val filtered = remember(sorted, query) {
        if (query.isBlank()) sorted
        else sorted.filter { ProviderTags.parse(it.title.orEmpty()).name.contains(query.trim(), ignoreCase = true) }
    }

    fun toggle(key: LiveKey) {
        val serialized = key.serialize()
        val next = if (serialized in favorites) favorites - serialized else favorites + serialized
        scope.launch { settings.setFavoriteCategories(next) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "search") {
            StageSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.categories_search_hint),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
        items(filtered) { category ->
            val fav = category.key.serialize() in favorites
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        vm.select(category.key)
                        onOpenLive(category.key)
                    }
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = ProviderTags.parse(category.title.orEmpty()).name,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                )
                IconButton(onClick = { toggle(category.key) }) {
                    Icon(
                        imageVector = if (fav) MobileIcons.Star else MobileIcons.StarBorder,
                        contentDescription = null,
                        tint = if (fav) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
