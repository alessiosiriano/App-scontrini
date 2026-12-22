package io.github.alessiosiriano.scontrini.ui.guide

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.ui.theme.ScontriniTheme
import kotlinx.coroutines.launch

private enum class GuidePage(
    @param:DrawableRes val picture: Int,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
) {
    PHOTO(R.drawable.guide_photo, R.string.guide_photo_title, R.string.guide_photo_text),
    CHECK(R.drawable.guide_check, R.string.guide_check_title, R.string.guide_check_text),
    CORRECT(R.drawable.guide_correct, R.string.guide_correct_title, R.string.guide_correct_text),
    STATISTICS(R.drawable.guide_statistics, R.string.guide_statistics_title, R.string.guide_statistics_text),
    BACKUP(R.drawable.guide_backup, R.string.guide_backup_title, R.string.guide_backup_text),
}

/**
 * How the app works in five pages (scelta F1): shown the first time the app is opened and again from "Guida" in the
 * menu. [onDone] is called when it is finished or skipped.
 */
@Composable
fun GuideScreen(onDone: () -> Unit) {
    val pages = GuidePage.entries
    val pagerState = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pagerState.currentPage == pages.lastIndex
    // Back goes to the page before, and from the first one leaves the guide.
    BackHandler {
        if (pagerState.currentPage == 0) {
            onDone()
        } else {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        }
    }
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index -> PageContent(pages[index]) }
            Text(
                text = stringResource(R.string.guide_position, pagerState.currentPage + 1, pages.size),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            ) {
                if (!last) {
                    TextButton(onClick = onDone, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.guide_skip))
                    }
                }
                Button(
                    onClick = {
                        if (last) {
                            onDone()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(if (last) R.string.guide_start else R.string.guide_next)) }
            }
        }
    }
}

@Composable
private fun PageContent(page: GuidePage) {
    // Scrolls when the text does not fit (large font, phone on its side).
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(200.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        ) {
            // Decorative: the title says the same.
            Icon(
                painter = painterResource(page.picture),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(112.dp),
            )
        }
        Text(
            text = stringResource(page.title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(page.text),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GuideScreenPreview() {
    ScontriniTheme { GuideScreen(onDone = {}) }
}
