package io.github.matthuska.tiptoiloader.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.ArticleTable
import io.github.matthuska.tiptoiloader.core.Books
import io.github.matthuska.tiptoiloader.core.Fixtures
import io.github.matthuska.tiptoiloader.core.GmeHeader
import io.github.matthuska.tiptoiloader.core.PenFile
import io.github.matthuska.tiptoiloader.core.PenMatcher
import io.github.matthuska.tiptoiloader.pen.PenState
import io.github.matthuska.tiptoiloader.transfer.Transfer
import io.github.matthuska.tiptoiloader.transfer.TransferState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.UUID

/**
 * Renders the main screens with sample data. Images are only written when recording:
 * `pixi run ./gradlew recordRoborazziDebug` saves them to docs/screenshots (see docs/DEVELOPMENT.md).
 * In a normal test run these tests just check that the screens render.
 *
 * The top and navigation bars are drawn here to match App.kt. Colours are the app's own palette;
 * on Android 12+ phones the real app follows the wallpaper instead. There are no cover pictures:
 * they're Ravensburger's, and the repo doesn't keep any.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val books = Books.fromCatalogue(Fixtures.catalogue)
    private val articles = ArticleTable.parse(File("src/main/assets/articles.tsv").readText())
    private val now = System.currentTimeMillis()

    private fun book(fileName: String) = books.single { it.item.fileName == fileName }

    /** A file on the pen for [fileName], copied [daysAgo] days ago; [outdated] gives it an older date. */
    private fun onPen(fileName: String, mb: Int, daysAgo: Int, outdated: Boolean = false) = book(fileName).item.let {
        PenFile(
            name = it.penFileName,
            size = mb * 1_000_000L,
            header = GmeHeader(it.productId, "CHOMPTECH DATA FORMAT", if (outdated) "20180101" else it.version),
            modified = now - daysAgo * DAY,
        )
    }

    private val penBooks = PenMatcher(Fixtures.catalogue).let { m ->
        listOf(
            onPen("WWW_Unser_Wald", 41, 0),
            onPen("Die_Welt_des_Fussballs", 63, 2),
            onPen("Meine_schoensten_Englischen_Kinderlieder_RL", 40, 5),
            onPen("WWW_Bei_der_Feuerwehr", 52, 9, outdated = true),
            onPen("Die_Erde", 74, 14),
            onPen("LSW_Englisch", 88, 30),
            onPen("Erste Zahlen", 37, 45),
            onPen("WWW Flughafen", 58, 60),
        ).map(m::match)
    }
    private val pen = PenContents(penBooks, freeBytes = 1_420_000_000, totalBytes = 3_400_000_000)

    private fun transfer(fileName: String, state: TransferState, progress: Float) =
        Transfer(UUID.randomUUID(), book(fileName).title, fileName, 60_000_000, state, progress, null, null)

    @Test
    fun connect() = shot("connect") {
        Frame(stringResource(R.string.app_name), tab = null) { ConnectScreen(PenState.NoDevice, onChoosePen = {}, modifier = it) }
    }

    @Test
    fun add() {
        val onPenNames = penBooks.mapNotNull { it.match?.fileName }.toSet()
        val transfers = mapOf(
            "Meine_schoensten_Maerchen_RL" to transfer("Meine_schoensten_Maerchen_RL", TransferState.DOWNLOADING, 0.42f),
            "Meine_schoensten_Weihnachtslieder_RL" to transfer("Meine_schoensten_Weihnachtslieder_RL", TransferState.WAITING, 0f),
        )
        val results = books.filter { Books.matches(it, "meine") }
            .sortedWith(compareBy({ it.title.lowercase() }, { it.edition }))
            .map { SearchResult(it, it.item.fileName in onPenNames, transfers[it.item.fileName], false, articles.articleFor(it.item.fileName)) }
        val catalogue = CatalogueUi(books, fetchedAt = now - 3 * HOUR)
        shot("add") {
            Frame(stringResource(R.string.nav_add), tab = 0) {
                AddScreenContent(
                    query = "meine", onQueryChange = {}, onScan = {}, learning = false, onStopLearning = {},
                    freeBytes = pen.freeBytes, catalogue = catalogue, results = results,
                    onRefresh = {}, onOpen = {}, onAdd = {}, modifier = it,
                )
            }
        }
    }

    @Test
    fun pen() = shot("pen") {
        Frame(stringResource(R.string.nav_pen), tab = 1) {
            PenScreenContent(
                pen = pen, selection = null, articles = articles, catalogue = books,
                onRefresh = {}, onToggle = {}, onStartSelection = {}, onUpdate = {}, onUpdateAll = {}, onOpen = {}, modifier = it,
            )
        }
    }

    @Test
    fun detail() {
        val book = book("WWW_Unser_Wald")
        val pb = penBooks.first { it.match?.fileName == book.item.fileName }
        val status = SearchResult(book, true, null, false, articles.articleFor(book.item.fileName))
        shot("detail") {
            DetailFrame { DetailScreen(BookDetail(book.title, book, pb, status), onAdd = {}, onUpdate = {}, onDelete = {}, modifier = it) }
        }
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dynamicColor = false) { content() } }
        compose.onRoot().captureRoboImage(File(SCREENSHOTS, "$name.png").path)
    }

    private fun stringResource(id: Int): String =
        org.robolectric.RuntimeEnvironment.getApplication().getString(id)

    private companion object {
        const val HOUR = 60 * 60 * 1000L
        const val DAY = 24 * HOUR

        /** docs/screenshots; tests run in the app module's folder. */
        val SCREENSHOTS = File("../docs/screenshots")
    }
}

/** The app's top bar and navigation bar around a screen, as in App.kt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Frame(title: String, tab: Int?, content: @Composable (Modifier) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                actions = {
                    if (tab != null) {
                        IconButton(onClick = {}) { Icon(painterResource(R.drawable.ic_eject), contentDescription = null) }
                    }
                },
            )
        },
        bottomBar = {
            if (tab != null) {
                ShortNavigationBar {
                    ShortNavigationBarItem(
                        selected = tab == 0,
                        onClick = {},
                        icon = { Icon(painterResource(if (tab == 0) R.drawable.ic_library_add_fill1 else R.drawable.ic_library_add), null) },
                        label = { Text(androidx.compose.ui.res.stringResource(R.string.nav_add)) },
                    )
                    ShortNavigationBarItem(
                        selected = tab == 1,
                        onClick = {},
                        icon = { Icon(painterResource(if (tab == 1) R.drawable.ic_stylus_fill1 else R.drawable.ic_stylus), null) },
                        label = { Text(androidx.compose.ui.res.stringResource(R.string.nav_pen)) },
                    )
                }
            }
        },
    ) { padding -> content(Modifier.padding(padding).consumeWindowInsets(padding)) }
}

/** The detail page's top bar, as in App.kt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailFrame(content: @Composable (Modifier) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = {}) { Icon(painterResource(R.drawable.ic_arrow_back), null) } },
            )
        },
    ) { padding -> content(Modifier.padding(padding).consumeWindowInsets(padding)) }
}

