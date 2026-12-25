package nb.absolute.zero.backend

import android.os.Build
import kotlin.system.exitProcess

/**
 * Runs in a separate process started by Shizuku, with the rights of the adb shell user.
 * Shizuku creates it through the no-argument constructor.
 */
class ShellService : IShellService.Stub() {

	override fun destroy() {
		exitProcess(0)
	}

	override fun forceStop(packageName: String): Boolean {
		if (Build.VERSION.SDK_INT >= 23) run("am", "set-inactive", packageName, "true")
		val stopped = run("am", "force-stop", packageName)
		run("am", "kill", packageName)
		return stopped
	}

	override fun sleepScreen() {
		run("input", "keyevent", "223") // KEYCODE_SLEEP, never wakes the screen
	}

	// Arguments are passed directly, without a shell, so nothing is interpreted.
	private fun run(vararg command: String): Boolean = try {
		ProcessBuilder(*command)
			.redirectErrorStream(true)
			.start()
			.run {
				inputStream.use { it.readBytes() }
				waitFor() == 0
			}
	} catch (e: Exception) {
		false
	}
}
