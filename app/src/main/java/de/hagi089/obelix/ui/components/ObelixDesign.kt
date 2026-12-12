package de.hagi089.obelix.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.hagi089.obelix.ui.theme.ObelixIcons
import de.hagi089.obelix.ui.theme.ObelixTheme

/*
 * Bausteine nach dem Mockup des Benutzers (Version 33). Werte aus dessen CSS (px → dp/sp):
 * Karte: Ecken 18 (Handy), Innenabstand 16, Schatten 0 12 30 rgba(20,65,100,.13) (in Compose nur angenähert);
 * Kartenkopf: Symbolfeld 38 mit Ecken 12, Symbol 22, Titel 17 (Mockup ≤ 420 px) fett;
 * Knöpfe: Ecken 12, Innenabstand 16 × 11, fett; Zweitknopf mit Rand; Etikett: Ecken rund, 12 fett, 9 × 4;
 * Datumskästchen: Ecken 10, 9 × 5, mindestens 50 breit; Häkchenfeld 22 mit Ecken 6; PDF-Kennzeichen: Ecken 6, 11 fett.
 * Alle Bedienelemente haben mindestens 48 dp Höhe (Barrierefreiheit).
 */

private val CardShadow = Color(0x21144164)
private val ButtonShape = RoundedCornerShape(12.dp)

/** Seitenkopf: Titel, Untertitel und rechts der Hauptknopf („＋ Termin“). Ersetzt den runden Knopf unten rechts. */
@Composable
fun PageHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionDescription: String? = null,
    onAction: (() -> Unit)? = null,
    horizontalPadding: Dp = 14.dp,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = horizontalPadding, end = horizontalPadding, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(text = subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionLabel != null && onAction != null) {
            PrimaryButton(text = "＋ $actionLabel", onClick = onAction, contentDescription = actionDescription)
        }
    }
}

/** Seite mit [PageHeader] oben; der Inhalt füllt den Rest. [showAction] = false blendet den Knopf aus (z. B. beim Laden). */
@Composable
fun PageScaffold(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionDescription: String? = null,
    showAction: Boolean = true,
    onAction: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        PageHeader(
            title = title,
            subtitle = subtitle,
            actionLabel = if (showAction) actionLabel else null,
            actionDescription = actionDescription,
            onAction = onAction,
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String? = null, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(describedAs(contentDescription)),
    ) {
        Text(text = text, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Eigene Beschreibung für TalkBack (z. B. „Alle Termine“ statt „Alle Termine →“); null = sichtbarer Text. */
private fun describedAs(description: String?): Modifier =
    if (description == null) Modifier else Modifier.semantics { contentDescription = description }

/** Zweitknopf aus dem Mockup (`.btn.secondary`): hellblau mit Rand, Text blau. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Button(
        onClick = onClick,
        shape = ButtonShape,
        border = BorderStroke(1.dp, ObelixTheme.extra.secondaryButtonBorder),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(describedAs(contentDescription)),
    ) {
        Text(text = text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Weiße (dunkel: #123d61) Karte mit Schatten. Mit [onClick] ist die ganze Karte antippbar. */
@Composable
fun DesignCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val shadowed = modifier.shadow(elevation = 10.dp, shape = shape, ambientColor = CardShadow, spotColor = CardShadow)
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    val inner: @Composable ColumnScope.() -> Unit = {
        // fillMaxHeight wirkt nur im Raster (feste Zeilenhöhe); dort rückt der Knopf „Alle … →“ nach unten.
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
    if (onClick != null) {
        Card(onClick = onClick, modifier = shadowed, shape = shape, border = border, colors = colors, content = inner)
    } else {
        Card(modifier = shadowed, shape = shape, border = border, colors = colors, content = inner)
    }
}

/** Kartenkopf: Symbolfeld, Titel (für TalkBack eine Überschrift) und rechts ein Zusatz (z. B. „4 offen“ oder „›“). */
@Composable
fun CardHead(icon: ImageVector, title: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBox(icon)
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing?.invoke(this)
    }
}

/** Symbolfeld 38 dp, Ecken 12, hellblau mit blauem Symbol (Mockup `.cardhead .ico`). Nur Schmuck, für TalkBack stumm. */
@Composable
fun IconBox(icon: ImageVector, modifier: Modifier = Modifier, size: Int = 38) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size((size * 0.55f).dp))
    }
}

/** Rechter Zusatz im Kartenkopf (blau, fett). */
@Composable
fun HeadTrailing(text: String) {
    Text(text = text, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
}

/** „›“ im Kartenkopf (Mockup `.right`): nur Hinweis, dass die Karte antippbar ist; für TalkBack stumm. */
@Composable
fun HeadChevron() {
    Icon(ObelixIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
}

/** Etikett (Mockup `.pill`): grün für „Erledigt/Gespeichert“, blau neutral für „Offen“. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, positive: Boolean = true) {
    val extra = ObelixTheme.extra
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = if (positive) extra.pillText else extra.neutralPillText,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (positive) extra.pillBackground else extra.neutralPillBackground)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

/** Datumskästchen (Mockup `.datebox`): Tag groß, Monat klein darunter. */
@Composable
fun DateBox(day: String, month: String, modifier: Modifier = Modifier) {
    val extra = ObelixTheme.extra
    Column(
        modifier = modifier
            .widthIn(min = 50.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(extra.dateBoxBackground)
            .border(1.dp, extra.dateBoxBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = day, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(text = month, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Häkchenfeld (Mockup `.check`): nur Anzeige des Zustands; der Zustand steht zusätzlich als Text daneben. */
@Composable
fun CheckMark(done: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (done) scheme.primary else Color.Transparent)
            .border(2.dp, if (done) scheme.primary else scheme.outline, RoundedCornerShape(6.dp))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (done) Text(text = "✓", color = scheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** Dateikennzeichen (Mockup `.pdf`): weißer Text auf Rot (PDF) bzw. Blau (Bild). */
@Composable
fun FileBadge(text: String, isPdf: Boolean, description: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isPdf) ObelixTheme.extra.pdf else MaterialTheme.colorScheme.secondary)
            .padding(horizontal = 7.dp, vertical = 4.dp)
            .semantics { contentDescription = description },
    )
}

/**
 * Listenzeile als eigene kleine Karte (Ecken 14, Kartenfarbe). Ersetzt in den Listen die Trennlinien, damit die Zeilen
 * wie im Mockup auf weißem Grund stehen. Mit [onClick] ist die Zeile antippbar.
 */
@Composable
fun Tile(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) { content() }
}

/** Zeile „Bezeichnung … Wert“ mit Trennlinie oben (Mockup `.rowline`). */
@Composable
fun RowLine(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Color.Unspecified, bold: Boolean = true) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(ObelixTheme.extra.line))
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(text = label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
            Text(
                text = value,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                color = if (valueColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else valueColor,
                fontSize = 15.sp,
            )
        }
    }
}
