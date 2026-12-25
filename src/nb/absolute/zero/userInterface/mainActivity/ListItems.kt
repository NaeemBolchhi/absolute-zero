/*
 * Copyright (c) 2019 Hocuri
 *
 * This file is part of SuperFreezZ.
 *
 * SuperFreezZ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SuperFreezZ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with SuperFreezZ.  If not, see <http://www.gnu.org/licenses/>.
 *
 */

package nb.absolute.zero.userInterface.mainActivity

/**
 * This file contains classes for different kind of items that are shown in the apps list adapter.
 * AppsListAdapter contains a list of the items shown in the list.
 */

import android.content.Context
import android.content.pm.ApplicationInfo
import com.google.android.material.snackbar.Snackbar
import nb.absolute.zero.R
import nb.absolute.zero.backend.FreezerService

import nb.absolute.zero.backend.ShizukuFreezer
import nb.absolute.zero.backend.isRunning
import nb.absolute.zero.backend.isSystemApp
import nb.absolute.zero.database.FreezeMode
import nb.absolute.zero.database.getFreezeMode
import nb.absolute.zero.database.setFreezeMode
import nb.absolute.zero.userInterface.FreezeShortcutActivity

abstract class AbstractListItem {
	abstract fun loadNameAndIcon(viewHolder: ViewHolderApp)
	abstract fun freeze(context: Context)
	abstract fun isMatchingSearchPattern(): Boolean

	abstract val applicationInfo: ApplicationInfo?
	abstract val packageName: String?
	abstract val text: String
	abstract val type: Int
}

class ListItemApp(override val packageName: String,
                           private val appsListAdapter: AppsListAdapter
) : AbstractListItem() {
	fun deleteAppInfo() {
		_applicationInfo = null
	}

	override val type = 0
	override val applicationInfo: ApplicationInfo
		get() {
			val info = _applicationInfo
				?: appsListAdapter.packageManager.getApplicationInfo(packageName, 0)
			_applicationInfo = info
			return info
		}
	private var _applicationInfo: ApplicationInfo? = null

	override fun loadNameAndIcon(viewHolder: ViewHolderApp) {
		var first = true
		do {
			try {
				if (appsListAdapter.cacheAppName[packageName] == null) {
					appsListAdapter.cacheAppName[packageName] = applicationInfo.loadLabel(
						appsListAdapter.packageManager
					).toString()
				}

				if (appsListAdapter.cacheAppIcon[packageName] == null) {
					appsListAdapter.cacheAppIcon[packageName] = applicationInfo.loadIcon(
						appsListAdapter.packageManager
					)
				}

				appsListAdapter.mainActivity.runOnUiThread {
					viewHolder.refresh()
				}


			} catch (ex: OutOfMemoryError) {
				appsListAdapter.cacheAppIcon.clear()
				//cacheAppName.clear()
				if (first) {
					first = false
					continue
				}
			}

			break
		} while (true)
	}

	override fun freeze(context: Context) {
		// If the app is already frozen and the freezer service is not enabled, we can just show
		// the settings page to the user, as if we were freezing it.
		if ((FreezerService.isEnabled || ShizukuFreezer.isReady(context)) && !isRunning(applicationInfo)) {
			Snackbar.make(
				appsListAdapter.mainActivity.coordinator,
				R.string.already_frozen,
				Snackbar.LENGTH_SHORT
			).setAnchorView(R.id.fab).show()
		} else {
			FreezeShortcutActivity.freezeApp(packageName, context)
		}
	}

	override val text: String
		get() = appsListAdapter.cacheAppName[packageName] ?: packageName

	var freezeMode: FreezeMode
		get() = getFreezeMode(
			appsListAdapter.mainActivity,
			packageName,
			isSystemApp(applicationInfo)
		)
		set(value) = setFreezeMode(
			appsListAdapter.mainActivity,
			packageName,
			value
		)

	override fun isMatchingSearchPattern(): Boolean {
		if (appsListAdapter.searchPattern.isEmpty()) {
			return true// empty search pattern: Show all apps
		} else if (text.lowercase().contains(appsListAdapter.searchPattern)) {
			return true// search in application name
		}

		return false
	}

	fun isPendingFreeze(): Boolean {
		return nb.absolute.zero.backend.isPendingFreeze(
			freezeMode,
			applicationInfo,
			appsListAdapter.usageStatsMap?.get(packageName),
			appsListAdapter.mainActivity
		)
	}

	internal fun setFreezeModeTo(freezeMode: FreezeMode, showSnackbar: Boolean) {
		val oldFreezeMode = this.freezeMode
		if (freezeMode == oldFreezeMode) return

		this.freezeMode = freezeMode
		appsListAdapter.refreshBothLists()
		appsListAdapter.notifyDataSetChanged()

		if (showSnackbar) {
			val activity = appsListAdapter.mainActivity
			Snackbar.make(activity.coordinator, R.string.changed_freeze_mode, Snackbar.LENGTH_LONG)
				.setAnchorView(R.id.fab)
				.setAction(R.string.undo) { setFreezeModeTo(oldFreezeMode, showSnackbar = false) }
				.show()
		}
	}
}

internal class ListItemSectionHeader(override val text: String) : AbstractListItem() {

	override val type = 1

	//These functions here do nothing:
	override fun loadNameAndIcon(viewHolder: ViewHolderApp) {
	}

	override fun freeze(context: Context) {
	}

	override fun isMatchingSearchPattern() = true

	override val packageName: String? get() = null
	override val applicationInfo: ApplicationInfo? get() = null

}