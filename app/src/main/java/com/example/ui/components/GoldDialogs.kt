package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalGoldSemanticColors

@Composable
fun SaveRecordDialog(
  initialTitle: String,
  onConfirmSave: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var titleText by remember(initialTitle) { mutableStateOf(initialTitle) }
  val semanticColors = LocalGoldSemanticColors.current

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = stringResource(R.string.dialog_save_title),
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = titleText,
          onValueChange = { titleText = it },
          modifier = Modifier.fillMaxWidth().testTag("save_record_title_input"),
          label = { Text(stringResource(R.string.dialog_save_name_label)) },
          placeholder = {
            Text(
              text = stringResource(R.string.dialog_save_name_hint),
              style = MaterialTheme.typography.bodyMedium,
              color = semanticColors.mutedText,
            )
          },
          singleLine = true,
          trailingIcon = {
            if (titleText.isNotEmpty()) {
              IconButton(onClick = { titleText = "" }) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = stringResource(R.string.action_clear_field),
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          },
          shape = MaterialTheme.shapes.medium,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmSave(titleText) },
        modifier = Modifier.testTag("confirm_save_record_button"),
      ) {
        Text(stringResource(R.string.dialog_save_confirm))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_save_record_button"),
      ) {
        Text(stringResource(R.string.dialog_cancel))
      }
    },
  )
}

@Composable
fun DirtyGuardDialog(
  onSaveAndProceed: () -> Unit,
  onDiscardAndProceed: () -> Unit,
  onCancel: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onCancel,
    title = {
      Text(
        text = stringResource(R.string.dialog_dirty_title),
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Text(
        text = stringResource(R.string.dialog_dirty_message),
        style = MaterialTheme.typography.bodyLarge,
      )
    },
    confirmButton = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onSaveAndProceed,
          modifier = Modifier.fillMaxWidth().testTag("guard_save_and_open_button"),
        ) {
          Text(stringResource(R.string.dialog_dirty_save_and_open))
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onDiscardAndProceed,
            modifier = Modifier.weight(1f).testTag("guard_discard_button"),
          ) {
            Text(stringResource(R.string.dialog_dirty_discard))
          }
          TextButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f).testTag("guard_cancel_button"),
          ) {
            Text(stringResource(R.string.dialog_cancel))
          }
        }
      }
    },
  )
}
