package me.haroldmartin.risocalendar.calendar

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoBanner
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.risocalendar.R

/** Says what went wrong. It stays on screen until it is dismissed, because e-ink readers glance away. */
@Composable
internal fun NoticeBanner(notice: Notice, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val message = when (notice) {
        Notice.NoCalendar -> R.string.notice_no_calendar
        Notice.SaveFailed -> R.string.notice_save_failed
        Notice.DeleteFailed -> R.string.notice_delete_failed
        Notice.AnswerFailed -> R.string.notice_answer_failed
    }
    RisoBanner(message = stringResource(message), modifier = modifier, glyph = RisoGlyphKind.Error) {
        RisoButton(onClick = { onAction(Pick.Dismiss) }) { Text(stringResource(R.string.dismiss)) }
    }
}
