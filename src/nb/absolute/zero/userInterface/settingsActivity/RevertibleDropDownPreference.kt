package nb.absolute.zero.userInterface.settingsActivity

import android.content.Context
import android.util.AttributeSet
import androidx.preference.DropDownPreference

/** A [DropDownPreference] that can show its stored value again after a selection was rejected. */
class RevertibleDropDownPreference(context: Context, attrs: AttributeSet) : DropDownPreference(context, attrs) {
	fun revertSelection() = notifyChanged()
}
