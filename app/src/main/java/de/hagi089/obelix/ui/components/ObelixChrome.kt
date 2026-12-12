package de.hagi089.obelix.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.hagi089.obelix.R
import de.hagi089.obelix.ui.theme.ObelixIcons
import de.hagi089.obelix.ui.theme.ObelixTheme

/*
 * Kopf und Leiste nach dem Mockup des Benutzers (Version 33).
 * Kopf: dunkelblau (#09243b → #123d61), Marke mit Alkoven-Wohnmobil in Gelb #ffd54b (bis Version 33 Zelt), Profilkreis 40 dp mit 3 dp gelbem Rand
 * (Grund #c9d9e6, Buchstabe #15304a) – Antippen öffnet die Einstellungen.
 * Leiste: Verlauf #071d30 → #123c5d, oben runde Ecken (16 dp Handy, 22 dp ab 850 dp), aktiver Eintrag gelb mit
 * hellgelbem Grund (rgba(255,213,75,.12)), Ecken 15 und 3 dp Strich unten. Beschriftung 11/12/13 sp statt 9 px im
 * Mockup (zu klein für gute Lesbarkeit).
 */

/** Kopfleiste. Ohne [title] erscheint die Marke; [onBack] zeigt den Zurück-Pfeil; [onAvatar] den Profilkreis. */
@Composable
fun ObelixTopBar(
    title: String?,
    onBack: (() -> Unit)?,
    initial: String?,
    onAvatar: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val extra = ObelixTheme.extra
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(extra.headerStart, extra.headerEnd)))
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
                }
            } else {
                Box(modifier = Modifier.size(8.dp))
            }
            if (title == null) {
                Brand(modifier = Modifier.weight(1f))
            } else {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (onAvatar != null) Avatar(initial = initial, onClick = onAvatar)
        }
    }
}

@Composable
private fun Brand(modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(ObelixIcons.Motorhome, contentDescription = null, tint = ObelixTheme.extra.yellow, modifier = Modifier.size(32.dp))
        Text(
            text = stringResource(R.string.app_name),
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.7).sp,
            maxLines = 1,
        )
    }
}

/** Profilkreis mit Anfangsbuchstaben; 48 dp Berührfläche, öffnet die Einstellungen. */
@Composable
private fun Avatar(initial: String?, onClick: () -> Unit) {
    val extra = ObelixTheme.extra
    val description = stringResource(R.string.action_open_settings)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(extra.avatarBackground)
                .border(3.dp, extra.yellow, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = initial ?: "", color = extra.avatarText, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
    }
}

/** Begrüßung auf „Start“: eigenes Foto (Anmeldebild) mit dunklem Verlauf von links, wie der Kopf im Mockup. */
@Composable
fun HeroWelcome(name: String?, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth()) {
        Image(
            painter = painterResource(R.drawable.login_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // Ausschnitt mit Bergen und Wohnmobil (Bild hochkant, die Berge liegen bei etwa drei Vierteln der Höhe).
            alignment = BiasAlignment(0f, 0.55f),
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.horizontalGradient(listOf(Color(0xD9051C30), Color(0x47082640)))),
        )
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 22.dp)) {
            Text(
                text = if (name.isNullOrBlank()) stringResource(R.string.hero_greeting_plain) else stringResource(R.string.hero_greeting, name),
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1).sp,
            )
            Text(text = stringResource(R.string.hero_subtitle), color = ObelixTheme.extra.heroText, fontSize = 13.sp)
        }
    }
}

/** Ein Eintrag der unteren Leiste. */
class BottomNavEntry(val icon: ImageVector, val label: String, val selected: Boolean, val onClick: () -> Unit)

@Composable
fun ObelixBottomBar(entries: List<BottomNavEntry>, modifier: Modifier = Modifier) {
    val extra = ObelixTheme.extra
    val width = LocalConfiguration.current.screenWidthDp
    val corner = if (width < 850) 16.dp else 22.dp
    val labelSize = when {
        width < 600 -> 11.sp
        width < 1100 -> 12.sp
        else -> 13.sp
    }
    val iconSize = when {
        width < 850 -> 20.dp
        width < 1100 -> 23.dp
        else -> 25.dp
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
            .background(Brush.linearGradient(listOf(extra.navStart, extra.navEnd)))
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 5.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        entries.forEach { entry ->
            val tint = if (entry.selected) extra.yellow else extra.navInactive
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (entry.selected) extra.yellow.copy(alpha = 0.12f) else Color.Transparent)
                    .drawBehind {
                        if (entry.selected) {
                            val stroke = 3.dp.toPx()
                            drawRect(color = extra.yellow, topLeft = Offset(0f, size.height - stroke), size = Size(size.width, stroke))
                        }
                    }
                    .selectable(selected = entry.selected, role = Role.Tab, onClick = entry.onClick)
                    .padding(vertical = 7.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                // Das Symbol ist Schmuck; TalkBack liest die Beschriftung und „ausgewählt“.
                Icon(entry.icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
                Text(text = entry.label, color = tint, fontSize = labelSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
