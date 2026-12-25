/*
 * Copyright (c) 2019,2020 Hocuri, oF2pks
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

package nb.absolute.zero.backend

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.IOException

private var rootCheckResult: Boolean? = null

/** Asks su the first time, then remembers the answer until [forgetRootDenial] is called. */
val isRootAvailable: Boolean
	get() = rootCheckResult
		?: (runAsRoot(listOf("id"))?.contains("uid=0") == true).also { rootCheckResult = it }

/**
 * Makes the next [isRootAvailable] ask again if root was not available, because it can be granted
 * while we are running. Do not call this from onResume(): the su prompt itself resumes the activity,
 * which could prompt over and over.
 */
fun forgetRootDenial() {
	if (rootCheckResult == false) rootCheckResult = null
}

/**
 * Runs the commands in one su session and waits for it to end.
 * @return the combined output, or null if su could not be started
 */
private fun runAsRoot(commands: List<String>): String? = try {
	val process = ProcessBuilder("su").redirectErrorStream(true).start()
	try {
		process.outputStream.bufferedWriter().use { writer ->
			commands.forEach { writer.appendLine(it) }
			writer.appendLine("exit")
		}
	} catch (e: IOException) {
		Log.w(TAG, "su closed its input early", e) // For example when root access was denied
	}
	val output = process.inputStream.bufferedReader().use { it.readText() }
	process.waitFor()
	output
} catch (e: IOException) {
	null // No su binary
}

fun freezeAppsUsingRoot(
	packages: List<String>, context: Context,
	putScreenOffAfterFreezing: Boolean = false
) {
	// Freezing ourselves kills this process, so that comes last, after the screen was turned off
	val (self, others) = packages.partition { it == context.packageName }
	val commands = mutableListOf<String>()
	fun freeze(packageName: String) {
		if (Build.VERSION.SDK_INT >= 23) commands.add("am set-inactive $packageName true")
		commands.add("am force-stop $packageName")
		commands.add("am kill $packageName")
	}
	others.forEach(::freeze)
	if (putScreenOffAfterFreezing) commands.add("input keyevent 223") // KEYCODE_SLEEP
	self.forEach(::freeze)

	if (runAsRoot(commands) == null) {
		Log.e(TAG, "Could not start su, probably we do not have root access.")
	}
	// The screen-off broadcast is only delivered after this function returns
	if (putScreenOffAfterFreezing) ignoreOwnScreenOff()
}

private const val TAG = "SF-FreezeUsingRoot"
