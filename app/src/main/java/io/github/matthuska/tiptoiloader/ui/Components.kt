package io.github.matthuska.tiptoiloader.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.ArticleRef
import io.github.matthuska.tiptoiloader.core.Confidence
import io.github.matthuska.tiptoiloader.core.Edition
import io.github.matthuska.tiptoiloader.data.Covers

/**
 * A small book-shaped tile in the colour of the edition's cover (orange, white, or neutral when
 * there's only one edition), with the title's first letter. Stands in for the cover picture.
 */
@Composable
fun BookTile(title: String, edition: Edition?, modifier: Modifier = Modifier, scale: Float = 1f) {
    val (container, content, border) = when (edition) {
        Edition.ORANGE -> Triple(EditionColors.Orange, EditionColors.OnOrange, null)
        Edition.WHITE -> Triple(EditionColors.White, EditionColors.OnWhite, BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant))
        else -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, null)
    }
    Surface(
        color = container,
        contentColor = content,
        border = border,
        shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp),
        modifier = modifier.size(width = 40.dp * scale, height = 52.dp * scale).clearAndSetSemantics { },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
                style = if (scale > 1.5f) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** The cover loader, provided by [App]. */
val LocalCovers = staticCompositionLocalOf<Covers?> { null }

/**
 * The book's cover picture if its article number is known and the picture loads; otherwise its
 * [BookTile]. Covers matched with less certainty get a small "?" badge.
 */
@Composable
fun BookCover(title: String, edition: Edition?, article: ArticleRef?, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val covers = LocalCovers.current
    val image by produceState<ImageBitmap?>(null, article?.article, covers) {
        value = article?.let { covers?.load(it.article) }
    }
    val uncertain = stringResource(R.string.cover_uncertain)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val img = image
        if (img == null || article == null) {
            BookTile(title, edition, scale = size / 56.dp)
        } else {
            Image(img, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            if (article.confidence == Confidence.LIKELY) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = CircleShape,
                    shadowElevation = 1.dp,
                    modifier = Modifier.align(Alignment.BottomEnd).size(18.dp).semantics { contentDescription = uncertain },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_help), contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

/** "Orange edition (newer)" with a matching colour dot, or nothing for books with one edition. */
@Composable
fun EditionLabel(edition: Edition, modifier: Modifier = Modifier) {
    val (text, dot) = when (edition) {
        Edition.ONLY -> return
        Edition.ORANGE -> stringResource(R.string.edition_orange) to EditionColors.Orange
        Edition.WHITE -> stringResource(R.string.edition_white) to EditionColors.White
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = dot,
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.size(10.dp),
        ) {}
        Spacer(Modifier.width(6.dp))
        Text(text)
    }
}

/** A centred icon, headline, text and optional action, for empty lists, loading and errors. */
@Composable
fun MessageState(
    @DrawableRes icon: Int?,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    action: (@Composable () -> Unit)? = null,
    top: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        top?.invoke()
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(48.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(24.dp))
            action()
        }
    }
}

/** A section title above a group of list items. */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = if (trailing != null) 0.dp else 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(top = 8.dp)) {
            Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (body != null) {
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}
