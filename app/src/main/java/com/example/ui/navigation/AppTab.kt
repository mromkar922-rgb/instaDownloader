package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

enum class AppTab(
  val route: String,
  @StringRes val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String
) {
  DOWNLOADER(
    route = "downloader",
    labelRes = R.string.nav_downloader,
    selectedIcon = Icons.Filled.Download,
    unselectedIcon = Icons.Outlined.Download,
    testTag = "nav_tab_downloader"
  ),
  VAULT(
    route = "vault",
    labelRes = R.string.nav_vault,
    selectedIcon = Icons.Filled.VideoLibrary,
    unselectedIcon = Icons.Outlined.VideoLibrary,
    testTag = "nav_tab_vault"
  ),
  WEB(
    route = "web_mode",
    labelRes = R.string.nav_web,
    selectedIcon = Icons.Filled.Public,
    unselectedIcon = Icons.Outlined.Public,
    testTag = "nav_tab_web"
  )
}
