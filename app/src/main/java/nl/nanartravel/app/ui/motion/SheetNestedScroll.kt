package nl.nanartravel.app.ui.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/**
 * Lets a sheet's scrolling content and the sheet itself share one gesture. Scrolling down with the content at its top
 * drags the sheet down; scrolling up while the sheet is pulled down first lifts the sheet back. Letting go hands the
 * finger's velocity to the sheet ([SheetMotion.release]) whenever the sheet has moved.
 */
fun SheetMotion.nestedScroll(onClosed: () -> Unit): NestedScrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val dy = available.y
        // Moving up while the sheet hangs low: the sheet goes up first, the content keeps its place.
        if (dy < 0f && position > 0f && source == NestedScrollSource.UserInput) {
            val taken = maxOf(dy, -position)
            dragBy(taken)
            return Offset(0f, taken)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // The content is at its top and the finger keeps pulling down: that pull moves the sheet.
        if (available.y > 0f && source == NestedScrollSource.UserInput) {
            dragBy(available.y)
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (position != 0f && opened && !closing) {
            release(available.y, onClosed)
            return available
        }
        return Velocity.Zero
    }
}
