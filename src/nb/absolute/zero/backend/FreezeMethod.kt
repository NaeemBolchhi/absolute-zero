package nb.absolute.zero.backend

import android.content.Context
import nb.absolute.zero.database.getPrefs

private const val KEY_FREEZE_METHOD = "freeze_method"

/** How apps are force-stopped, as chosen in the settings. [value] is what gets stored. */
enum class FreezeMethod(val value: String) {
	ROOT("root"),
	SHIZUKU("shizuku"),

	/** The accessibility service, or manual freezing while it is disabled. */
	ACCESSIBILITY("accessibility")
}

var Context.freezeMethod: FreezeMethod
	get() {
		val prefs = getPrefs(this)
		val stored = prefs.getString(KEY_FREEZE_METHOD, null)
		return FreezeMethod.values().firstOrNull { it.value == stored }
			// Nothing chosen yet: same order as before there was a choice
			?: when {
				isRootAvailable -> FreezeMethod.ROOT
				prefs.getBoolean("use_shizuku", false) -> FreezeMethod.SHIZUKU
				else -> FreezeMethod.ACCESSIBILITY
			}
	}
	set(method) = getPrefs(this).edit().putString(KEY_FREEZE_METHOD, method.value).apply()

/** Whether root was chosen and is there. Only asks for root if it was chosen. */
fun Context.shouldUseRoot() = freezeMethod == FreezeMethod.ROOT && isRootAvailable
