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

package nb.absolute.zero

import com.google.android.material.color.DynamicColors
import android.app.Application
import android.content.Intent
import android.content.pm.ShortcutManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import nb.absolute.zero.userInterface.mainActivity.MainActivity
import kotlin.system.exitProcess

const val TAG = "SF-MyApplication"

class MyApplication : Application() {
	override fun onCreate() {
		super.onCreate()
		DynamicColors.applyToActivitiesIfAvailable(this)

		// Earlier versions added a "Screen off" shortcut after a root freeze; it is in shortcuts.xml now
		if (Build.VERSION.SDK_INT >= 25) {
			getSystemService(ShortcutManager::class.java)?.removeDynamicShortcuts(listOf("FreezeShortcutOff"))
		}


		/*//This can be used to delay the app start for debugging purposes (especially the Android Studio Profiler):
		val start = System.currentTimeMillis()
		while (start + 10000 > System.currentTimeMillis()) {
			Thread.sleep(10);
		}*/

		// Setup handler for uncaught exceptions.
		Thread.setDefaultUncaughtExceptionHandler { _, e ->
			e.printStackTrace()

			if (e is java.lang.IndexOutOfBoundsException && e.message?.contains("Inconsistency detected.") != false) {
				startActivity(Intent(this, MainActivity::class.java).apply {
					addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
				})
				exitProcess(0)
			} // Simply restart

			//Share info about the exception so that it can be viewed or sent to someone else

			val message = "Android ${android.os.Build.VERSION.RELEASE}: $e \n\n ${getStackTrace(e)}"
			val subject = "Crash report Absolute Zero v${BuildConfig.VERSION_NAME}"
			Toast.makeText(
				this,
				getString(R.string.sf_crashed),
				Toast.LENGTH_LONG
			).show()
			// The fork does not send reports to the original author; the user chooses where to share it.
			val sharingIntent = Intent(Intent.ACTION_SEND)
			sharingIntent.type = "text/plain"
			sharingIntent.putExtra(Intent.EXTRA_SUBJECT, subject)
			sharingIntent.putExtra(Intent.EXTRA_TEXT, message)

			val chooser =
				Intent.createChooser(sharingIntent, resources.getString(R.string.share_exception))
			chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
			chooser.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)

			startActivity(chooser)
			exitProcess(10)
		}

		/*
		//Set the thread policy so that a lot of bad things happen when the app hangs a little too long.
		StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
				.detectDiskReads()
				.detectDiskWrites()
				.detectNetwork()
				.penaltyLog()
				.penaltyFlashScreen()
				.penaltyDeath()
				.build());

		StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
				.detectLeakedSqlLiteObjects()
				.detectLeakedClosableObjects()
				.penaltyLog()
				.penaltyDeath()
				.build());
		*/
	}

}
