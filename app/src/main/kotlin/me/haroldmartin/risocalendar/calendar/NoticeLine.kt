package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R

/** Says what went wrong. It stays on screen until it is dismissed, because e-ink readers glance away. */
@Composable
internal fun NoticeLine(notice: Notice, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val text = when (notice) {
        Notice.NoCalendar -> R.string.notice_no_calendar
        Notice.SaveFailed -> R.string.notice_save_failed
        Notice.DeleteFailed -> R.string.notice_delete_failed
        Notice.AnswerFailed -> R.string.notice_answer_failed
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(RisoTheme.borders.strong, RisoTheme.colors.outline)
            .padding(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(text), Modifier.weight(1f))
        RisoLink(text = stringResource(R.string.dismiss), onClick = { onAction(Pick.Dismiss) })
    }
}
