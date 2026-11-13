package nl.nanartravel.app.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.ui.graphics.vector.ImageVector
import nl.nanartravel.app.ui.i18n.AppStrings

/** Public tab identifier used by [nl.nanartravel.app.MainActivity] shortcuts and widgets. */
enum class AppTab(
    val titleNl: String,
    val titleEn: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    PLANNER("Reisplanner", "Planner", Icons.Outlined.Explore, Icons.Rounded.Explore),
    DEPARTURES("Vertrektijden", "Departures", Icons.Outlined.Schedule, Icons.Rounded.WatchLater),
    SAVED("Opgeslagen", "Saved", Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark),
    SETTINGS("Instellingen", "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings);

    fun title(strings: AppStrings): String = when (this) {
        PLANNER -> strings.tabPlanner
        DEPARTURES -> strings.tabDepartures
        SAVED -> strings.tabSaved
        SETTINGS -> strings.tabSettings
    }
}
