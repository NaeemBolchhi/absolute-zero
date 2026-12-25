/*
Copyright (c) 2018 Hocuri

This file is part of SuperFreezZ.

SuperFreezZ is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

SuperFreezZ is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with SuperFreezZ.  If not, see <http://www.gnu.org/licenses/>.
*/

package nb.absolute.zero.userInterface

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import nb.absolute.zero.backend.ShizukuFreezer
import nb.absolute.zero.R
import nb.absolute.zero.backend.FreezerService
import nb.absolute.zero.backend.freezeAppsUsingRoot
import nb.absolute.zero.backend.getAppsPendingFreeze
import nb.absolute.zero.backend.FreezeMethod
import nb.absolute.zero.backend.freezeMethod
import nb.absolute.zero.backend.forgetRootDenial
import nb.absolute.zero.backend.shouldUseRoot
import nb.absolute.zero.database.getPrefs
import nb.absolute.zero.database.prefUseAccessibilityService
import nb.absolute.zero.database.prefShowExplainingDialog
import nb.absolute.zero.database.prefShowFreezeWarning

/**
 * This activity
 *  - creates a shortcut some launcher can use
 *  - performs the freeze when the "Freeze" shortcut (or Floating Action Button) is clicked.
 *  It is invisible to the user but in the background while freezing.
 */
class FreezeShortcutActivity : Activity() {

	private var isBeingNewlyCreated: Boolean = true
	private var appsToBeFrozenIter: ListIterator<String>? = null
	var isWorking = false
	private var screenOff = false

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		activity = this
		isBeingNewlyCreated = true
		if (savedInstanceState == null) forgetRootDenial()

		screenOff = (intent.getStringExtra(EXTRA_ID) == EXTRA_SCREEN_OFF)

		if (Intent.ACTION_CREATE_SHORTCUT == intent.action) {
			setResult(RESULT_OK, createShortcutResultIntent(this))
			finish()
		} else {
			FreezerService.stopAnyCurrentFreezing() // Might be that there still was a previous (failed) freeze process, in this case stop it
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN &&
				(getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked &&
				getPrefs(this).getBoolean("freeze_on_screen_off", false)
			) {
				onFreezeFinishedListener?.invoke(this)
				onFreezeFinishedListener = null
				freezeOnScreenOffFailedDialog()
				Log.e(TAG, "Screen not unlocked.")
				return
			}
			Log.i(TAG, "Performing Freeze.")
			isWorking = true
			FreezerService.doOnAppCouldNotBeFrozen = ::onAppCouldNotBeFrozen
			performFreeze()
		}
	}

	override fun onDestroy() {
		super.onDestroy()

		// If activity != this, another instance of FreezeShortcutActivity might already have been started
		// and we must not clean the "static" things up here!
		if (activity == this) {
			Log.i(TAG, "Destroying, cleaning up")
			activity = null
			FreezerService.doOnAppCouldNotBeFrozen = null
			FreezerService.finishedFreezing()
		} else {
			Log.i(TAG, "Destroying, but not cleaning up because activity != this")
		}
		isWorking = false
	}

	private fun performFreeze() {

		if (shouldUseRoot()) {
			freezeAppsUsingRoot(getAppsPendingFreeze(this), this, screenOff)
			finish()
			return
		}

		if (ShizukuFreezer.isReady(this)) {
			val pending = getAppsPendingFreeze(applicationContext)
			if (pending.isEmpty()) toast(getString(R.string.NothingToFreeze), Toast.LENGTH_SHORT)
			if (pending.isNotEmpty() || screenOff) ShizukuFreezer.freeze(this, pending, screenOff)
			finish()
			return
		}
		if (ShizukuFreezer.isEnabledByUser(this)) {
			// Fall back to the accessibility service or manual freezing
			toast(getString(R.string.shizuku_not_running), Toast.LENGTH_LONG)
		} else if (freezeMethod == FreezeMethod.ROOT) {
			toast(getString(R.string.root_not_available), Toast.LENGTH_LONG)
		}

		val appsPendingFreeze = getAppsPendingFreeze(applicationContext)
		if (appsPendingFreeze.isEmpty()) {
			toast(getString(R.string.NothingToFreeze), Toast.LENGTH_SHORT)
			turnOffScreenIfRequested()
			finish()
			return
		}

		if (FreezerService.isEnabled) {
			toast(getString(R.string.power_button_hint), Toast.LENGTH_LONG)
		}

		// The actual freezing work will be done in onResume(). Here we just create this iterator.
		appsToBeFrozenIter = appsPendingFreeze.listIterator()
	}


	override fun onResume() {
		super.onResume()

		Companion.onResume(this)

		doNextFreezingStep()
	}

	private fun doNextFreezingStep() {
		if (!FreezerService.isEnabled) {
			// Sometimes the accessibility service is disabled for some reason.
			// In this case, tell the user to re-enable it:
			if (freezeMethod == FreezeMethod.ACCESSIBILITY && prefUseAccessibilityService) {
				promptForAccessibility()
				return
			}

			if (prefShowExplainingDialog) {
				MaterialAlertDialogBuilder(this)
					.setTitle(R.string.freeze_manually)
					.setMessage(R.string.Press_forcestop_ok_back)
					.setCancelable(false)
					.setPositiveButton(android.R.string.ok) { _, _ ->
						prefShowExplainingDialog = false
						doNextFreezingStep()
					}
					.setNegativeButton(R.string.freeze_manually_no) { _, _ ->
						prefUseAccessibilityService =
							true // apparently the user wants to use the accessibility service
						freezeMethod = FreezeMethod.ACCESSIBILITY
						recreate()
					}
					.show()
				return
			}
		}

		if (appsToBeFrozenIter != null) {
			if (appsToBeFrozenIter!!.hasNext()) {
				val settingsScreenLaunched = freezeApp(appsToBeFrozenIter!!.next(), this)
				if (!settingsScreenLaunched) doNextFreezingStep() // Freezing already failed or succeeded, just go on in either case
			} else {
				onFreezeFinishedListener?.invoke(this)
				onFreezeFinishedListener = null
				turnOffScreenIfRequested()
				finish()
				Log.i(TAG, "Finished freezing")
			}
		}
	}

	/** For freezing with the accessibility service or manually; root and Shizuku do this themselves. */
	private fun turnOffScreenIfRequested() {
		if (!screenOff) return
		isWorking = false // Otherwise the screen turning off counts as the user aborting
		if (!FreezerService.lockScreen()) {
			toast(getString(R.string.screen_off_unavailable), Toast.LENGTH_LONG)
		}
	}

	private fun promptForAccessibility() {
		showAccessibilityDialog(this, Companion) {
			// The accessibility service is now in exactly the state where the user wants it to be.
			// So, set prefUseAccessibilityService to whether the freezer (=accessibility) service is currently enabled.
			prefUseAccessibilityService = FreezerService.isEnabled
			recreate()
		}
	}

	@Suppress("unused")
	fun getRandomNumber(): Int {
		return 5
		// chosen by fair dice roll,
		// guaranteed to be random.

		// Greetings to anyone reviewing this code!
	}

	private fun freezeOnScreenOffFailedDialog() {
		MaterialAlertDialogBuilder(this)
			.setTitle("'Freeze when the screen turns off' failed")
			.setMessage("You have to disable 'Power button instantly locks' in the system settings for this to work.")
			.setPositiveButton("Settings") { _, _ ->
				startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
					addFlags(
						Intent.FLAG_ACTIVITY_NEW_TASK
					)
				})
				finish()
			}
			.setNegativeButton("Do not use 'Freeze when the screen turns off'") { _, _ ->
				prefShowFreezeWarning = false
				getPrefs(this).edit().putBoolean("freeze_on_screen_off", false).apply()
				finish()
			}
			.setNeutralButton(android.R.string.cancel) { _, _ ->
				finish()
			}
			.setIcon(R.mipmap.ic_launcher)
			.setCancelable(false)
			.show()
	}

	companion object Companion : MyActivityCompanion() {

		/**
		 * Returns an intent containing information for a launcher how to create a shortcut.
		 * See e.g https://developer.android.com/reference/android/content/pm/ShortcutManager.html#createShortcutResultIntent(android.content.pm.ShortcutInfo)
		 */
		@Suppress("DEPRECATION")
		fun createShortcutResultIntent(activity: Activity): Intent {
			/*if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
				// There is a nice new api for shortcuts from Android O on, which we use here:
				val shortcutManager = activity.getSystemService(ShortcutManager::class.java)
				return shortcutManager.createShortcutResultIntent(
						ShortcutInfo.Builder(activity.applicationContext, "FreezeShortcut").build()
				)
			}*/

			// ...but for older versions we need to do everything manually :-(,
			// so actually using the new api does not have any benefits:
			val shortcutIntent = createShortcutIntent(activity)

			val intent = Intent()
			intent.putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcutIntent)
			intent.putExtra(
				Intent.EXTRA_SHORTCUT_NAME,
				activity.getString(R.string.freeze_shortcut_label)
			)
			val iconResource = Intent.ShortcutIconResource.fromContext(
				activity, R.drawable.ic_freeze
			)
			intent.putExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE, iconResource)
			return intent
		}

		fun createShortcutIntent(context: Context, screenOff: Boolean = false): Intent {
			val shortcutIntent =
				Intent(context.applicationContext, FreezeShortcutActivity::class.java)
			shortcutIntent.addFlags(
				Intent.FLAG_ACTIVITY_CLEAR_TASK or
						Intent.FLAG_ACTIVITY_NEW_TASK or
						Intent.FLAG_ACTIVITY_NO_ANIMATION
			)
			if (screenOff) shortcutIntent.putExtra(EXTRA_ID, EXTRA_SCREEN_OFF)
			return shortcutIntent
		}

		fun freezeAppsPendingFreeze(context: Context) {
			if (context.shouldUseRoot())
				freezeAppsUsingRoot(getAppsPendingFreeze(context), context)
			else if (ShizukuFreezer.isReady(context))
				ShizukuFreezer.freeze(context, getAppsPendingFreeze(context))
			else
				context.startActivity(createShortcutIntent(context))
		}

		/**
		 * Freeze a package.
		 * @param packageName The name of the package to freeze
		 * @return true if the settings intent ths been launched and you have to wait with freezing the next app.
		 */
		fun freezeApp(packageName: String, context: Context): Boolean {
			if (context.shouldUseRoot()) {
				freezeAppsUsingRoot(listOf(packageName), context)
				return false
			}

			if (ShizukuFreezer.isReady(context)) {
				ShizukuFreezer.freeze(context, listOf(packageName))
				return false
			}

			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN && FreezerService.isEnabled) {
				// clickFreezeButtons will wait for the Force stop button to appear and then click Force stop, Ok, Back.
				try {
					FreezerService.clickFreezeButtons(context)
				} catch (e: IllegalStateException) {
					Log.e(TAG, e.toString())
					e.printStackTrace()
					return false
				}
			}

			val intent = Intent()
			intent.action = "android.settings.APPLICATION_DETAILS_SETTINGS"
			intent.data = Uri.fromParts("package", packageName, null)
			return try {
				context.startActivity(intent)
				true
			} catch (e: SecurityException) {
				context.toast(context.getString(R.string.cant_freeze), Toast.LENGTH_SHORT)
				false
			}
		}


		var activity: FreezeShortcutActivity? = null
			private set

		var onFreezeFinishedListener: (Context.() -> Unit)? = null

		/**
		 * Called after one app could not be frozen
		 */
		private fun onAppCouldNotBeFrozen(context: Context) {
			Log.w(TAG, "AppCouldNotBeFrozen, restarting FreezeShortcutActivity")
			context.startActivity(createShortcutIntent(context, activity?.screenOff == true))
		}
	}
}


private const val TAG = "SF-FreezeShortcutAct"

// Also used in res/xml/shortcuts.xml
private const val EXTRA_ID = "extraID"
private const val EXTRA_SCREEN_OFF = "dyn_screenOff"
