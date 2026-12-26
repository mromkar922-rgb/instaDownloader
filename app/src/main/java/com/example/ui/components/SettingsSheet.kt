package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
  preferences: UserPreferences,
  onDismiss: () -> Unit,
  onThemeSelected: (ThemeMode) -> Unit,
  onWifiOnlyChanged: (Boolean) -> Unit,
  onAutoPasteChanged: (Boolean) -> Unit,
  onQualitySelected: (String) -> Unit,
  onClearFailed: () -> Unit,
  onClearHistory: () -> Unit,
  onOpenWebApp: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val qualities = listOf("Best Available", "1080p HD", "720p HD", "480p")

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .navigationBarsPadding()
    ) {
      Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface
      )

      Spacer(Modifier.height(18.dp))

      Text(
        text = stringResource(R.string.settings_appearance),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(Modifier.height(10.dp))

      val modes =
        listOf(
          Triple(ThemeMode.SYSTEM, stringResource(R.string.settings_theme_system), Icons.Outlined.BrightnessAuto),
          Triple(ThemeMode.LIGHT, stringResource(R.string.settings_theme_light), Icons.Outlined.LightMode),
          Triple(ThemeMode.DARK, stringResource(R.string.settings_theme_dark), Icons.Outlined.DarkMode)
        )

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, (mode, label, icon) ->
          SegmentedButton(
            selected = preferences.themeMode == mode,
            onClick = { onThemeSelected(mode) },
            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
            modifier = Modifier.testTag("theme_option_${mode.name.lowercase()}"),
            icon = {
              Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            }
          ) {
            Text(label, maxLines = 1)
          }
        }
      }

      Spacer(Modifier.height(22.dp))
      Text(
        text = stringResource(R.string.settings_downloads),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(Modifier.height(8.dp))

      SettingsToggleRow(
        icon = Icons.Outlined.Wifi,
        title = stringResource(R.string.settings_wifi_only),
        subtitle = stringResource(R.string.settings_wifi_only_desc),
        checked = preferences.wifiOnly,
        onCheckedChange = onWifiOnlyChanged,
        testTag = "toggle_wifi_only"
      )

      SettingsToggleRow(
        icon = Icons.Outlined.ContentPaste,
        title = stringResource(R.string.settings_auto_paste),
        subtitle = stringResource(R.string.settings_auto_paste_desc),
        checked = preferences.autoPasteClipboard,
        onCheckedChange = onAutoPasteChanged,
        testTag = "toggle_auto_paste"
      )

      Spacer(Modifier.height(14.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Outlined.HighQuality,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
          text = stringResource(R.string.settings_default_quality),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        qualities.take(2).forEach { q ->
          FilterChip(
            selected = preferences.defaultQuality == q,
            onClick = { onQualitySelected(q) },
            label = { Text(q) },
            modifier = Modifier.testTag("quality_chip_${q.lowercase().replace(' ', '_')}")
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        qualities.drop(2).forEach { q ->
          FilterChip(
            selected = preferences.defaultQuality == q,
            onClick = { onQualitySelected(q) },
            label = { Text(q) },
            modifier = Modifier.testTag("quality_chip_${q.lowercase().replace(' ', '_')}")
          )
        }
      }

      Spacer(Modifier.height(14.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Spacer(Modifier.height(14.dp))

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = Icons.Outlined.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
          )
          Spacer(Modifier.width(12.dp))
          Column {
            Text(
              text = stringResource(R.string.settings_storage),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = stringResource(R.string.settings_storage_path),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface
            )
          }
        }
      }

      Spacer(Modifier.height(10.dp))

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = onOpenWebApp)
            .padding(vertical = 12.dp)
            .testTag("settings_open_web"),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Outlined.Public,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.settings_website),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = stringResource(R.string.settings_website_url),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp)
        )
      }

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = onClearFailed)
            .padding(vertical = 12.dp)
            .testTag("settings_clear_failed"),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteSweep,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
          text = stringResource(R.string.settings_clear_failed),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface
        )
      }

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = onClearHistory)
            .padding(vertical = 12.dp)
            .testTag("settings_clear_history"),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteSweep,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
          text = stringResource(R.string.settings_clear_history),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.error
        )
      }
    }
  }
}

@Composable
private fun SettingsToggleRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(22.dp)
    )
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    Spacer(Modifier.width(8.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag)
    )
  }
}
