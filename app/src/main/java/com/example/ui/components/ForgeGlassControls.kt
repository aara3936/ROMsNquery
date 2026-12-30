package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.forgeSnappySpring

@Composable
fun ForgeButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = ForgeShapeTokens.Small,
  cornerRadius: Dp = ForgeCornerRadius.Small,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  colors: ButtonColors? = null,
  contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
  content: @Composable RowScope.() -> Unit,
) {
  val contentInk = if (glowColor.luminance() > 0.5f) Color(0xFF09090B) else Color.White
  val resolvedColors =
    colors
      ?: ButtonDefaults.buttonColors(
        containerColor = glowColor,
        contentColor = contentInk,
      )
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = shape,
    colors = resolvedColors,
    contentPadding = contentPadding,
    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    interactionSource = interactionSource,
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .glowyInteractive(
          interactionSource = interactionSource,
          shape = shape,
          cornerRadius = cornerRadius,
          enabled = enabled,
          isPrimaryAction = true,
        ),
    content = content,
  )
}

@Composable
fun ForgeOutlinedButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = ForgeShapeTokens.Small,
  cornerRadius: Dp = ForgeCornerRadius.Small,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
  content: @Composable RowScope.() -> Unit,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = shape,
    colors =
      ButtonDefaults.outlinedButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .glowyInteractive(
          interactionSource = interactionSource,
          shape = shape,
          cornerRadius = cornerRadius,
          enabled = enabled,
        ),
    content = content,
  )
}

@Composable
fun ForgeTextButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
  content: @Composable RowScope.() -> Unit,
) {
  TextButton(
    onClick = onClick,
    enabled = enabled,
    shape = ForgeShapeTokens.Small,
    interactionSource = interactionSource,
    modifier =
      modifier
        .heightIn(min = 44.dp)
        .glowyInteractive(
          interactionSource = interactionSource,
          shape = ForgeShapeTokens.Small,
          cornerRadius = ForgeCornerRadius.Small,
          enabled = enabled,
        ),
    content = content,
  )
}

@Composable
fun ForgeIconButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
  content: @Composable () -> Unit,
) {
  IconButton(
    onClick = onClick,
    enabled = enabled,
    colors =
      IconButtonDefaults.iconButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
      ),
    interactionSource = interactionSource,
    modifier =
      modifier
        .size(48.dp)
        .glowyInteractive(
          interactionSource = interactionSource,
          shape = ForgeShapeTokens.ExtraSmall,
          cornerRadius = ForgeCornerRadius.ExtraSmall,
          enabled = enabled,
        ),
    content = content,
  )
}

@Composable
fun ForgeFilterChip(
  selected: Boolean,
  onClick: () -> Unit,
  label: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  leadingIcon: (@Composable () -> Unit)? = null,
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val selectedContentInk = if (glowColor.luminance() > 0.5f) Color(0xFF09090B) else Color.White

  val targetContainer =
    if (selected) glowColor else MaterialTheme.colorScheme.surfaceVariant
  val containerColor by
    animateColorAsState(
      targetValue = targetContainer,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "chip_bg",
    )

  Surface(
    selected = selected,
    onClick = onClick,
    enabled = enabled,
    shape = ForgeShapeTokens.ExtraSmall,
    color = containerColor,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (selected) glowColor else MaterialTheme.colorScheme.outlineVariant,
      ),
    interactionSource = interactionSource,
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .heightIn(min = 40.dp)
        .glowyInteractive(
          interactionSource = interactionSource,
          shape = ForgeShapeTokens.ExtraSmall,
          cornerRadius = ForgeCornerRadius.ExtraSmall,
          isSelected = selected,
          enabled = enabled,
        ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (leadingIcon != null) {
        CompositionLocalProvider(
          LocalContentColor provides if (selected) selectedContentInk else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
          leadingIcon()
        }
      }
      Box(contentAlignment = Alignment.Center) {
        CompositionLocalProvider(
          LocalContentColor provides if (selected) selectedContentInk else MaterialTheme.colorScheme.onSurface,
        ) {
          label()
        }
      }
    }
  }
}

@Composable
fun ForgeAssistChip(
  onClick: () -> Unit,
  label: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  leadingIcon: (@Composable () -> Unit)? = null,
) {
  ForgeFilterChip(
    selected = false,
    onClick = onClick,
    label = label,
    modifier = modifier,
    enabled = enabled,
    glowColor = glowColor,
    leadingIcon = leadingIcon,
  )
}

@Composable
fun ForgeTextField(
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  label: (@Composable () -> Unit)? = null,
  placeholder: (@Composable () -> Unit)? = null,
  supportingText: (@Composable () -> Unit)? = null,
  leadingIcon: (@Composable () -> Unit)? = null,
  trailingIcon: (@Composable () -> Unit)? = null,
  singleLine: Boolean = false,
  minLines: Int = 1,
  maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
  isError: Boolean = false,
  enabled: Boolean = true,
  readOnly: Boolean = false,
  textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  glowColor: Color = MaterialTheme.colorScheme.primary,
) {
  val interactionSource = remember { MutableInteractionSource() }
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    enabled = enabled,
    readOnly = readOnly,
    textStyle = textStyle,
    label = label,
    placeholder = placeholder,
    supportingText = supportingText,
    leadingIcon = leadingIcon,
    trailingIcon = trailingIcon,
    isError = isError,
    visualTransformation = visualTransformation,
    keyboardOptions = keyboardOptions,
    keyboardActions = keyboardActions,
    singleLine = singleLine,
    minLines = minLines,
    maxLines = maxLines,
    shape = ForgeShapeTokens.Small,
    interactionSource = interactionSource,
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        errorContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
        focusedBorderColor = glowColor,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        errorBorderColor = MaterialTheme.colorScheme.error,
      ),
  )
}

@Composable
fun ForgeSwitch(
  checked: Boolean,
  onCheckedChange: ((Boolean) -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  glowColor: Color = MaterialTheme.colorScheme.primary,
) {
  val checkedThumb = if (glowColor.luminance() > 0.5f) Color(0xFF09090B) else Color.White
  Switch(
    checked = checked,
    onCheckedChange = onCheckedChange,
    enabled = enabled,
    colors =
      SwitchDefaults.colors(
        checkedThumbColor = checkedThumb,
        checkedTrackColor = glowColor,
        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        uncheckedBorderColor = MaterialTheme.colorScheme.outline,
      ),
    modifier = modifier,
  )
}

@Composable
fun ForgeGlassBanner(
  accentColor: Color,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = ForgeShapeTokens.Medium,
    color = accentColor.copy(alpha = 0.08f),
    contentColor = MaterialTheme.colorScheme.onSurface,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
  ) {
    Box(modifier = Modifier.padding(14.dp)) {
      content()
    }
  }
}

@Composable
fun ForgeGlassAlertDialog(
  onDismissRequest: () -> Unit,
  title: String,
  message: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  dismissLabel: String = "Cancel",
  accentColor: Color = MaterialTheme.colorScheme.primary,
  confirmTestTag: String? = null,
  dismissTestTag: String? = null,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val entered = remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { entered.value = true }
  val dialogScale by
    animateFloatAsState(
      targetValue = if (entered.value || reducedMotion) 1f else 0.96f,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "dialog_scale_in",
    )
  val dialogAlpha by
    animateFloatAsState(
      targetValue = if (entered.value || reducedMotion) 1f else 0f,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "dialog_alpha_in",
    )
  Dialog(
    onDismissRequest = onDismissRequest,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = ForgeShapeTokens.Large,
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      shadowElevation = 8.dp,
      modifier =
        Modifier
          .fillMaxWidth(0.92f)
          .widthIn(max = 460.dp)
          .graphicsLayer {
            scaleX = dialogScale
            scaleY = dialogScale
            alpha = dialogAlpha
          },
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ForgeOutlinedButton(
            onClick = onDismissRequest,
            modifier =
              Modifier
                .weight(1f)
                .then(
                  if (dismissTestTag != null) Modifier.testTag(dismissTestTag) else Modifier,
                ),
          ) {
            Text(dismissLabel, maxLines = 1)
          }
          ForgeButton(
            onClick = onConfirm,
            glowColor = accentColor,
            modifier =
              Modifier
                .weight(1f)
                .then(
                  if (confirmTestTag != null) Modifier.testTag(confirmTestTag) else Modifier,
                ),
          ) {
            Text(confirmLabel, maxLines = 1)
          }
        }
      }
    }
  }
}
