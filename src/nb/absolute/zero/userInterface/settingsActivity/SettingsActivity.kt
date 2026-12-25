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

// Modified for Absolute Zero, 2026.

package nb.absolute.zero.userInterface.settingsActivity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import rikka.shizuku.Shizuku
import nb.absolute.zero.backend.ShizukuFreezer
import nb.absolute.zero.BuildConfig
import nb.absolute.zero.R
import nb.absolute.zero.backend.FreezerService
import nb.absolute.zero.backend.FreezeMethod
import nb.absolute.zero.backend.freezeMethod
import nb.absolute.zero.backend.isRootAvailable
import nb.absolute.zero.backend.forgetRootDenial
import nb.absolute.zero.backend.usageStatsPermissionGranted
import nb.absolute.zero.userInterface.intro.INTRO_SHOW_ACCESSIBILITY_SERVICE_CHOOSER
import nb.absolute.zero.userInterface.intro.IntroActivity
import nb.absolute.zero.userInterface.showUsageStatsSettings
import java.io.IOException

private const val SHIZUKU_REQUEST = 1
private const val MAX_LOG_LENGTH = 100000
private const val TAG = "SF-SettingsActivity"

class SettingsActivity : AppCompatActivity() {

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_settings)
		findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }
		if (savedInstanceState == null) {
			supportFragmentManager.beginTransaction()
				.replace(R.id.settings, SettingsFragment())
				.commit()
		}
	}

	class SettingsFragment : PreferenceFragmentCompat() {

		private val shizukuPermissionListener =
			Shizuku.OnRequestPermissionResultListener { requestCode, result ->
				if (requestCode != SHIZUKU_REQUEST) return@OnRequestPermissionResultListener
				if (result == PackageManager.PERMISSION_GRANTED) {
					requireContext().freezeMethod = FreezeMethod.SHIZUKU
					showFreezeMethod()
				} else {
					Toast.makeText(requireContext(), R.string.shizuku_denied, Toast.LENGTH_LONG).show()
				}
			}

		// Registered for the whole lifetime: the permission dialog may stop this screen.
		override fun onCreate(savedInstanceState: Bundle?) {
			super.onCreate(savedInstanceState)
			Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
		}

		override fun onDestroy() {
			Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
			super.onDestroy()
		}

		override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
			setPreferencesFromResource(R.xml.preferences, rootKey)

			findPreference<RevertibleDropDownPreference>("freeze_method")
				?.setOnPreferenceChangeListener { preference, newValue ->
					val method = FreezeMethod.values().first { it.value == newValue }
					val accepted = selectFreezeMethod(method)
					if (!accepted) {
						// Posted, because the dropdown is still handling the selection
						view?.post { (preference as RevertibleDropDownPreference).revertSelection() }
					}
					accepted
				}

			findPreference<EditTextPreference>("autofreeze_delay")?.setOnBindEditTextListener {
				it.inputType = InputType.TYPE_CLASS_NUMBER
			}

			findPreference<SwitchPreferenceCompat>("use_accessibility_service")
				?.setOnPreferenceChangeListener { _, _ ->
					openAccessibilityPage()
					false // The state is updated in onResume()
				}

			findPreference<SwitchPreferenceCompat>("use_usagestats")
				?.setOnPreferenceChangeListener { _, newValue ->
					showUsageStatsSettings(requireContext(), show_toast = newValue == true)
					false
				}

			findPreference<Preference>("freeze_on_screen_off")?.setOnPreferenceChangeListener { _, newValue ->
				if (newValue == true) showScreenOffWarning()
				true
			}

			findPreference<Preference>("view_intro_again")?.setOnPreferenceClickListener {
				startActivity(Intent(requireContext(), IntroActivity::class.java))
				true
			}

			// Hidden when the build has no repository link
			findPreference<Preference>("source_code")?.apply {
				isVisible = BuildConfig.SOURCE_URL.isNotEmpty()
				intent = Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.SOURCE_URL))
			}

			findPreference<Preference>("send_logs")?.setOnPreferenceClickListener {
				shareLogs()
				true
			}
		}

		override fun onResume() {
			super.onResume()
			showFreezeMethod()
			findPreference<SwitchPreferenceCompat>("use_accessibility_service")?.isChecked =
				FreezerService.isEnabled
			findPreference<SwitchPreferenceCompat>("use_usagestats")?.isChecked =
				usageStatsPermissionGranted(requireContext())
		}

		/** Opens the accessibility settings, scrolled to and highlighting our service where Android supports it. */
		private fun openAccessibilityPage() {
			val service = ComponentName(requireContext(), FreezerService::class.java).flattenToString()
			val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
				.putExtra(":settings:fragment_args_key", service)
				.putExtra(":settings:show_fragment_args", Bundle().apply {
					putString(":settings:fragment_args_key", service)
				})
			startActivity(intent)
		}

		private fun showFreezeMethod() {
			findPreference<RevertibleDropDownPreference>("freeze_method")?.value =
				requireContext().freezeMethod.value
		}

		/** @return false if the method can not be used (yet) */
		private fun selectFreezeMethod(method: FreezeMethod): Boolean {
			val context = requireContext()
			when (method) {
				FreezeMethod.ROOT -> {
					forgetRootDenial()
					if (!isRootAvailable) {
						Toast.makeText(context, R.string.root_not_available, Toast.LENGTH_LONG).show()
						return false
					}
				}
				FreezeMethod.SHIZUKU -> if (!ShizukuFreezer.hasPermission()) {
					if (ShizukuFreezer.isRunning()) {
						Shizuku.requestPermission(SHIZUKU_REQUEST) // The listener selects it once granted
					} else {
						Toast.makeText(context, R.string.shizuku_not_running, Toast.LENGTH_LONG).show()
					}
					return false
				}
				FreezeMethod.ACCESSIBILITY -> if (!FreezerService.isEnabled) {
					val intent = Intent(context, IntroActivity::class.java)
					intent.action = INTRO_SHOW_ACCESSIBILITY_SERVICE_CHOOSER
					startActivity(intent)
				}
			}
			context.freezeMethod = method
			return true
		}

		private fun showScreenOffWarning() {
			val context = requireContext()
			MaterialAlertDialogBuilder(context)
				.setTitle(R.string.warning)
				.setMessage(getString(R.string.warning_long_1) + "\n\n" + getString(R.string.warning_long_2))
				.setCancelable(false)
				.setPositiveButton(android.R.string.ok) { _, _ ->
					if (!Settings.System.canWrite(context)) {
						MaterialAlertDialogBuilder(context)
							.setTitle("Modify settings")
							.setMessage("Absolute Zero needs to modify the settings in order to turn off the screen after freezing.")
							.setCancelable(false)
							.setPositiveButton(android.R.string.ok) { _, _ ->
								val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
								intent.data = Uri.parse("package:${BuildConfig.APPLICATION_ID}")
								startActivity(intent)
							}
							.show()
					}
				}
				.show()
		}

		private fun shareLogs() {
			val logs = getLogs()
			val sharingIntent = Intent(Intent.ACTION_SEND)
			sharingIntent.type = "text/plain"
			sharingIntent.putExtra(Intent.EXTRA_TEXT, logs)
			startActivity(Intent.createChooser(sharingIntent, getString(R.string.share_logs)))

			val clipboard =
				requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
			clipboard.setPrimaryClip(ClipData.newPlainText("logs", logs))
			Toast.makeText(requireContext(), R.string.logs_copied, Toast.LENGTH_LONG).show()
		}

		private fun getLogs(): String {
			val logs = try {
				val process = Runtime.getRuntime().exec("logcat -d")
				"Version " + BuildConfig.VERSION_NAME + "\n" +
						process.inputStream.bufferedReader().use { it.readText() }
			} catch (e: IOException) {
				Log.e(TAG, "Could not get logs", e)
				""
			}
			// An intent must not contain more than 1MB
			return if (logs.length > MAX_LOG_LENGTH) "Truncated\n" + logs.takeLast(MAX_LOG_LENGTH) else logs
		}
	}
}
