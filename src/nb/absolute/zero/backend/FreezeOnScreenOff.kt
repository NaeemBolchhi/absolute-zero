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

/**
 * This file is responsible to initiate "freeze on screen off", if this feature is enabled.
 */

package nb.absolute.zero.backend

import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Context.KEYGUARD_SERVICE
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.provider.Settings.System.*
import android.util.Log
import nb.absolute.zero.R
import nb.absolute.zero.database.getPrefs
import nb.absolute.zero.database.prefUseAccessibilityService
import nb.absolute.zero.userInterface.FreezeShortcutActivity
import kotlin.math.min


/**
 * Registers a BroadcastReceiver for freezing apps "on screen off".
 * @param screenLockerFunction
 * A function that locks the screen on newer Android versions
 * (performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)). This is needed to lock the screen
 * after freezing the apps.
 */
@Suppress("FunctionName")
internal fun freezeOnScreenOff_init(
	context: Context,
	screenLockerFunction: () -> Unit
): BroadcastReceiver {
	val filter = IntentFilter().apply {
		addAction(Intent.ACTION_SCREEN_OFF)
	}
	context.registerReceiver(screenReceiver, filter)
	return screenReceiver
}

private const val OWN_SCREEN_OFF_WINDOW_MS = 5000L

@Volatile
private var ignoreScreenOffUntil = 0L

/** Call when we turn off the screen after freezing, so that "freeze on screen off" does not run again. */
internal fun ignoreOwnScreenOff() {
	ignoreScreenOffUntil = SystemClock.elapsedRealtime() + OWN_SCREEN_OFF_WINDOW_MS
}

/**
 * Receives and handles a broadcast when the screen turns off.
 */
private val screenReceiver by lazy {
	object : BroadcastReceiver() {
		// TODO Do also use the screenLockerFunction in newer versions of Android
		private var lastTime = 0L

		private var originalBrightness = -1
		private var originalBrightnessMode: Int? = null
		private var originalTimeout = -1

		override fun onReceive(context: Context, intent: Intent) {
			if (intent.action == Intent.ACTION_SCREEN_OFF) {

				Log.i(TAG, "Screen off.")
				resetScreenIfNecessary(context)

				// If the power button is pressed during freezing, freezing should be aborted:
				if (FreezeShortcutActivity.activity?.isWorking == true) {
					FreezeShortcutActivity.activity?.finish()
					FreezerService.stopAnyCurrentFreezing()
					return
				}

				FreezerService.stopAnyCurrentFreezing() // If a freeze was already running, stop it

				if (SystemClock.elapsedRealtime() < ignoreScreenOffUntil) {
					ignoreScreenOffUntil = 0L
					return
				}

				if (getPrefs(context).getBoolean("freeze_on_screen_off", false)
					&& (context.prefUseAccessibilityService || ShizukuFreezer.isReady(context))
				) {

					if (getAppsPendingFreeze(context).isEmpty()) {
						return
					}

					// Throttle to once a minute:
					if (lastTime + 60 * 1000 > System.currentTimeMillis()) {
						lastTime = min(System.currentTimeMillis(), lastTime)
						return
					}

					lastTime = System.currentTimeMillis()
					if (ShizukuFreezer.isReady(context)) {
						// Shizuku works with the screen off, no need to wake it
						ShizukuFreezer.freeze(context, getAppsPendingFreeze(context))
						return
					}

					enableScreenUntilFrozen(context)

					FreezeShortcutActivity.freezeAppsPendingFreeze(context)
				}
			}
		}

		// TODO Actually use screenLockerFunction on newer versions of Android
		private fun enableScreenUntilFrozen(context: Context) {
			Log.i(TAG, "turning screen on for freeze...")

			val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager?
			@Suppress("DEPRECATION")
			val wl = pm?.newWakeLock(
				PowerManager.FULL_WAKE_LOCK
						or PowerManager.ACQUIRE_CAUSES_WAKEUP, "keepawake_until_frozen:"
			)
			wl?.acquire(3 * 60 * 1000L /*3 minutes*/) ?: Log.w(TAG, "wl was null")

			val km = context.getSystemService(KEYGUARD_SERVICE) as KeyguardManager?
			@Suppress("DEPRECATION")
			val kl = km!!.newKeyguardLock("AbsoluteZero")
			kl.disableKeyguard()

			try {
				originalBrightness = getInt(context.contentResolver, SCREEN_BRIGHTNESS, 120)
				putInt(context.contentResolver, SCREEN_BRIGHTNESS, 0)

				originalBrightnessMode = getInt(context.contentResolver, SCREEN_BRIGHTNESS_MODE, SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
				putInt(context.contentResolver, SCREEN_BRIGHTNESS_MODE, SCREEN_BRIGHTNESS_MODE_MANUAL)
			} catch (e: SecurityException) {
				Log.w(TAG, "Could not change screen brightness")
			}

			FreezeShortcutActivity.onFreezeFinishedListener = {
				turnScreenOffAfterFreeze(wl, kl, this)
			}
		}

		private fun turnScreenOffAfterFreeze(
			wl: PowerManager.WakeLock?,
			@Suppress("DEPRECATION") kl: KeyguardManager.KeyguardLock,
			context: Context
		) {
			Log.i(TAG, "turning screen off after freeze...")

			try {
				wl?.release()
			} catch (e: RuntimeException) { // See https://stackoverflow.com/a/24057982
				Log.w(TAG, "release failed: ${e.message}")
			}

			kl.reenableKeyguard()

			// Turn screen off:
			try {
				originalTimeout = getInt(context.contentResolver, SCREEN_OFF_TIMEOUT, 1 * 60 * 1000)
				putInt(context.contentResolver, SCREEN_OFF_TIMEOUT, 0)
			} catch (e: SecurityException) {
				Log.w(TAG, "Could not change screen timeout")
			}

			// We do not have to take care about calling resetScreenIfNecessary here;
			// onReceive will call it when the screen goes off
		}

		/**
		 * Resets the settings that were changed
		 */
		private fun resetScreenIfNecessary(context: Context) {
			try {

				if (originalBrightness >= 0) {
					Log.i(TAG, "Reset brightness")
					putInt(context.contentResolver, SCREEN_BRIGHTNESS, originalBrightness)
					originalBrightness = -1
				}

				if (originalBrightnessMode != null) {
					Log.i(TAG, "Reset brightness mode")
					putInt(context.contentResolver, SCREEN_BRIGHTNESS_MODE, originalBrightnessMode!!)
					originalBrightnessMode = null
				}

				if (originalTimeout >= 0) {
					Log.i(TAG, "Reset timeout")
					putInt(context.contentResolver, SCREEN_OFF_TIMEOUT, originalTimeout)
					originalTimeout = -1
				}

			} catch (e: SecurityException) {
				Log.e(TAG, "Could not change screen brightness and timeout")
			}
		}
	}
}

private const val TAG = "SF-FreezeOnScreenOff"