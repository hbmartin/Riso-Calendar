package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoChipField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.GuestPermissions

private const val MAX_SUGGESTIONS = 4

/**
 * The people invited to the event. Guests are added by email address: with Enter, or by picking the typed address or
 * a matching one from another event. The calendar's account sends the invitations when it next syncs.
 */
@Composable
internal fun GuestsField(form: EditorForm, modifier: Modifier = Modifier) {
    val draft = form.editor.draft
    val entry = rememberTextFieldState()
    val typed = entry.text.toString().trim()
    // Only an address someone tried to add is called wrong, and only until it changes.
    var rejected by rememberSaveable { mutableStateOf("") }
    val isRejected = typed.isNotEmpty() && typed == rejected
    val add = { address: String ->
        if (!address.isEmail()) {
            rejected = address
        } else if (!form.editor.isSaving) {
            form.onChange { it.inviting(address) }
            entry.clearText()
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoChipField(
            entries = draft.guests,
            onAdd = { add(it.trim()) },
            onRemove = { guest -> form.onChange { it.uninviting(guest) } },
            state = entry,
            label = stringResource(R.string.guests),
            suggestions = suggestGuests(
                typed = typed,
                known = listOf(typed).filter { it.isEmail() } + form.editor.suggestions,
                invited = draft.guests,
            ),
            onSuggestionClick = add,
            isError = isRejected,
            supportingText = stringResource(if (isRejected) R.string.not_an_email else R.string.guests_hint),
            placeholder = stringResource(R.string.guest_email),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        ) { it }
        if (draft.guests.isNotEmpty()) Permissions(draft.permissions, form)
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
    .distinctBy { it.lowercase() }
    .take(MAX_SUGGESTIONS)
    .toList()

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
