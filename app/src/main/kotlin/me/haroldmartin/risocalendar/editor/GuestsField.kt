package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphs
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.GuestPermissions

private const val MAX_SUGGESTIONS = 4

/**
 * The people invited to the event. Guests are added by email address; addresses from other events are offered
 * as they match what is typed. The calendar's account sends the invitations when it next syncs.
 */
@Composable
internal fun GuestsField(form: EditorForm, modifier: Modifier = Modifier) {
    val draft = form.editor.draft
    val entry = rememberTextFieldState()
    val typed = entry.text.toString().trim()
    val isLocked = form.editor.isSaving
    val add = { address: String ->
        if (!isLocked) {
            form.onChange { it.inviting(address) }
            entry.clearText()
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        Text(stringResource(R.string.guests), style = RisoTheme.typography.label)
        draft.guests.forEach { guest ->
            GuestLine(guest, onRemove = { form.onChange { it.uninviting(guest) } })
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
            verticalAlignment = Alignment.Bottom,
        ) {
            RisoTextField(
                state = entry,
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.guest_email),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                onKeyboardAction = { if (typed.isEmail()) add(typed) },
                inputTransformation = LockedInput.takeIf { isLocked },
            )
            RisoButton(onClick = { add(typed) }, enabled = typed.isEmail()) { Text(stringResource(R.string.add)) }
        }
        Suggestions(typed, form, onPick = add)
        Text(stringResource(R.string.guests_hint), style = RisoTheme.typography.supporting)
        if (draft.guests.isNotEmpty()) Permissions(draft.permissions, form)
    }
}

@Composable
private fun GuestLine(guest: String, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(guest, Modifier.weight(1f))
        RisoIconButton(onClick = onRemove, contentDescription = stringResource(R.string.remove_guest, guest)) {
            RisoGlyph(RisoGlyphs.Close)
        }
    }
}

/**
 * The [known] addresses that contain what has been [typed] so far and are not [invited] yet. Addresses are the
 * same whatever their capitals.
 */
internal fun suggestGuests(typed: String, known: List<String>, invited: List<String>): List<String> = known
    .asSequence()
    .filter { address -> typed.isNotEmpty() && address.contains(typed, ignoreCase = true) }
    .filter { address -> invited.none { it.equals(address, ignoreCase = true) } }
    .take(MAX_SUGGESTIONS)
    .toList()

// Addresses seen on other events that contain what has been typed so far.
@Composable
private fun Suggestions(typed: String, form: EditorForm, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val matches = suggestGuests(typed, known = form.editor.suggestions, invited = form.editor.draft.guests)
    Column(modifier) {
        matches.forEach { address -> RisoLink(text = address, onClick = { onPick(address) }) }
    }
}

@Composable
private fun Permissions(permissions: GuestPermissions, form: EditorForm, modifier: Modifier = Modifier) {
    val set = { edited: GuestPermissions -> form.onChange { it.copy(permissions = edited) } }
    Column(modifier) {
        Text(stringResource(R.string.guests_can), style = RisoTheme.typography.label)
        RisoCheckboxRow(
            checked = permissions.isModifyAllowed,
            onCheckedChange = { set(permissions.copy(isModifyAllowed = it)) },
        ) { Text(stringResource(R.string.guests_modify)) }
        RisoCheckboxRow(
            checked = permissions.isInviteAllowed,
            onCheckedChange = { set(permissions.copy(isInviteAllowed = it)) },
        ) { Text(stringResource(R.string.guests_invite)) }
        RisoCheckboxRow(
            checked = permissions.isGuestListVisible,
            onCheckedChange = { set(permissions.copy(isGuestListVisible = it)) },
        ) { Text(stringResource(R.string.guests_see)) }
    }
}
