package dev.androidstorage.explorer.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.androidstorage.explorer.R
import dev.androidstorage.explorer.data.Fmt
import dev.androidstorage.explorer.data.StorageBreakdown
import dev.androidstorage.explorer.data.StorageCat
import java.io.File
import kotlin.math.roundToInt

/*
 * Category colors: the eight categorical hues in their fixed, CVD-validated order
 * (one step per theme), plus two neutrals for "other files" and "apps & system".
 * A category always keeps its color, whatever is shown.
 */
private val LIGHT = mapOf(
    StorageCat.CAMERA to 0xFF2A78D6, StorageCat.DOWNLOADS to 0xFFEB6834,
    StorageCat.WHATSAPP to 0xFF1BAF7A, StorageCat.DOCUMENTS to 0xFFEDA100,
    StorageCat.PICTURES to 0xFFE87BA4, StorageCat.ANDROID to 0xFF008300,
    StorageCat.MUSIC to 0xFF6250D6, StorageCat.MOVIES to 0xFFE34948,
    StorageCat.OTHER to 0xFF898781, StorageCat.SYSTEM to 0xFF52514E,
)
private val DARK = mapOf(
    StorageCat.CAMERA to 0xFF3987E5, StorageCat.DOWNLOADS to 0xFFD95926,
    StorageCat.WHATSAPP to 0xFF199E70, StorageCat.DOCUMENTS to 0xFFC98500,
    StorageCat.PICTURES to 0xFFD55181, StorageCat.ANDROID to 0xFF008300,
    StorageCat.MUSIC to 0xFF9085E9, StorageCat.MOVIES to 0xFFE66767,
    StorageCat.OTHER to 0xFF898781, StorageCat.SYSTEM to 0xFFC3C2B7,
)

@Composable
fun catColor(cat: StorageCat): Color = Color((if (isSystemInDarkTheme()) DARK else LIGHT).getValue(cat))

@StringRes
fun catLabel(cat: StorageCat): Int = when (cat) {
    StorageCat.CAMERA -> R.string.q_camera
    StorageCat.DOWNLOADS -> R.string.q_downloads
    StorageCat.WHATSAPP -> R.string.q_whatsapp
    StorageCat.DOCUMENTS -> R.string.q_documents
    StorageCat.PICTURES -> R.string.q_pictures
    StorageCat.ANDROID -> R.string.q_android
    StorageCat.MUSIC -> R.string.q_music
    StorageCat.MOVIES -> R.string.q_movies
    StorageCat.OTHER -> R.string.cat_other
    StorageCat.SYSTEM -> R.string.cat_system
}

/** Unused space: a neutral wash that stays visible on any surface. */
@Composable
fun freeSpaceColor(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)

private fun percent(part: Long, total: Long): String =
    if (total <= 0) "0%" else "${(part * 100.0 / total).roundToInt()}%"

/**
 * One whole split into parts: segments proportional to their size, a 2dp gap in the
 * surface color between them, and the unused part shown as the track.
 */
@Composable
fun SegmentedBar(
    parts: List<Pair<Color, Long>>,
    total: Long,
    gapColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
    description: String = "",
) {
    val track = freeSpaceColor()
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val r = size.height / 2
        val clip = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
        }
        clipPath(clip) {
            drawRect(track)
            if (total <= 0) return@clipPath
            val gap = 2.dp.toPx()
            var x = 0f
            for ((color, value) in parts) {
                if (value <= 0) continue
                val w = (value.toFloat() / total * size.width).coerceAtLeast(gap)
                drawRect(color, Offset(x, 0f), Size(w, size.height))
                x += w
                drawRect(gapColor, Offset(x, 0f), Size(gap, size.height))
                x += gap
            }
        }
    }
}

/** Parts of the storage bar for a breakdown, in the fixed category order. */
@Composable
fun breakdownParts(b: StorageBreakdown): List<Pair<Color, Long>> =
    StorageCat.entries.map { catColor(it) to b.size(it) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreakdownSheet(
    title: String,
    breakdown: StorageBreakdown,
    onOpenFolder: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = surface,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.storage_usage,
                    Fmt.size(breakdown.used), Fmt.size(breakdown.total), Fmt.size(breakdown.free),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            SegmentedBar(breakdownParts(breakdown), breakdown.total, gapColor = surface, height = 16.dp)
            Spacer(Modifier.height(12.dp))

            StorageCat.entries.forEach { cat ->
                val bytes = breakdown.size(cat)
                if (bytes <= 0) return@forEach
                val folder = cat.folders
                    .map { "${breakdown.root}/$it" }
                    .firstOrNull { File(it).isDirectory }
                BreakdownRow(
                    swatch = catColor(cat),
                    label = stringResource(catLabel(cat)),
                    size = Fmt.size(bytes),
                    share = percent(bytes, breakdown.total),
                    onClick = folder?.let { { onOpenFolder(it) } },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            BreakdownRow(
                swatch = freeSpaceColor(),
                label = stringResource(R.string.free_space),
                size = Fmt.size(breakdown.free),
                share = percent(breakdown.free, breakdown.total),
                onClick = null,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.system_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BreakdownRow(swatch: Color, label: String, size: String, share: String, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.size(12.dp).clip(CircleShape).background(swatch))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Column(horizontalAlignment = Alignment.End) {
            Text(size, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(share, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Spacer(Modifier.width(24.dp))
        }
    }
}
