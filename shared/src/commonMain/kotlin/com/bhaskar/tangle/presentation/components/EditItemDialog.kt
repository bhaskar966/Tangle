package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.Res
import tangle.shared.generated.resources.btn_cancel
import tangle.shared.generated.resources.inbox_save_and_sort
import tangle.shared.generated.resources.item_edit_description_label
import tangle.shared.generated.resources.item_edit_description_placeholder
import tangle.shared.generated.resources.item_edit_title
import tangle.shared.generated.resources.item_edit_title_label
import tangle.shared.generated.resources.item_edit_title_placeholder

@Composable
fun EditItemDialog(
    title: String,
    description: String,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TangleTheme.colors.surface,
        shape = TangleTheme.shapes.card,
        title = {
            Text(
                text = stringResource(Res.string.item_edit_title),
                style = TangleTheme.typography.headline,
                color = TangleTheme.colors.ink
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text(stringResource(Res.string.item_edit_title_label)) },
                    placeholder = { Text(stringResource(Res.string.item_edit_title_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    label = { Text(stringResource(Res.string.item_edit_description_label)) },
                    placeholder = { Text(stringResource(Res.string.item_edit_description_placeholder)) },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 108.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = title.isNotBlank() || description.isNotBlank(),
                shape = CircleShape
            ) {
                Text(stringResource(Res.string.inbox_save_and_sort), style = TangleTheme.typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(Res.string.btn_cancel),
                    style = TangleTheme.typography.label,
                    color = TangleTheme.colors.ink2
                )
            }
        }
    )
}
