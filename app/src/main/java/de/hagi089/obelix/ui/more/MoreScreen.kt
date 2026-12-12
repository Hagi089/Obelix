package de.hagi089.obelix.ui.more

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.hagi089.obelix.R
import de.hagi089.obelix.ui.components.PageHeader
import de.hagi089.obelix.ui.theme.ObelixIcons

/** Ein Eintrag der Liste „Mehr“. */
enum class MoreItem(val icon: () -> ImageVector, @param:StringRes val titleRes: Int, @param:StringRes val subtitleRes: Int) {
    TASKS({ ObelixIcons.Tasks }, R.string.nav_tasks, R.string.more_tasks_hint),
    CAMPSITES({ ObelixIcons.Campsites }, R.string.nav_campsites, R.string.more_campsites_hint),
    DOCUMENTS({ ObelixIcons.Documents }, R.string.nav_documents, R.string.more_documents_hint),
    SETTINGS({ ObelixIcons.Settings }, R.string.nav_settings, R.string.more_settings_hint),
}

/**
 * „Mehr“ (Version 32, Design A): öffnet Aufgaben, Stellplätze, Dokumente und Einstellungen. Die Bereiche selbst sind
 * unverändert; sie haben jetzt einen Zurück-Pfeil zu dieser Liste.
 */
@Composable
fun MoreScreen(onOpen: (MoreItem) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Version 33 (Mockup): Seitenkopf wie in den anderen Bereichen.
        PageHeader(title = stringResource(R.string.nav_more), subtitle = stringResource(R.string.page_more_subtitle), horizontalPadding = 0.dp)
        MoreItem.entries.forEach { item -> MoreRow(item, onClick = { onOpen(item) }) }
    }
}

@Composable
private fun MoreRow(item: MoreItem, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(item.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(text = stringResource(item.titleRes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = stringResource(item.subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(ObelixIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}
