package nb.absolute.zero.backend

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.Toast
import rikka.shizuku.Shizuku
import nb.absolute.zero.BuildConfig
import nb.absolute.zero.R
import java.util.concurrent.Executors

private const val TAG = "SF-FreezeShizuku"
private const val BIND_TIMEOUT_MS = 8000L

/**
 * Freezes apps through a Shizuku user service. All public functions must be called on the main thread.
 */
object ShizukuFreezer {

	private class Job(val context: Context, val packages: List<String>, val sleepAfter: Boolean)

	private val mainHandler = Handler(Looper.getMainLooper())
	private val worker = Executors.newSingleThreadExecutor()
	private val waiting = mutableListOf<Job>()
	private var service: IShellService? = null

	/** Called on the main thread after a batch was frozen, so that the UI can refresh. */
	var onFinished: (() -> Unit)? = null

	fun isRunning(): Boolean = Shizuku.pingBinder() && !Shizuku.isPreV11()

	fun hasPermission(): Boolean =
		isRunning() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

	fun isEnabledByUser(context: Context) = context.freezeMethod == FreezeMethod.SHIZUKU

	// Permission first: reading the chosen method can ask for root when nothing was chosen yet
	fun isReady(context: Context) = hasPermission() && isEnabledByUser(context)

	private val serviceArgs by lazy {
		Shizuku.UserServiceArgs(
			ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name)
		)
			.daemon(false)
			.processNameSuffix("shell")
			.version(BuildConfig.VERSION_CODE)
	}

	private val connection = object : ServiceConnection {
		override fun onServiceConnected(name: ComponentName, binder: IBinder) {
			mainHandler.removeCallbacks(bindTimeout)
			val connected = IShellService.Stub.asInterface(binder)
			service = connected
			waiting.forEach { execute(connected, it) }
			waiting.clear()
		}

		override fun onServiceDisconnected(name: ComponentName) {
			service = null
		}
	}

	private val bindTimeout = Runnable { failWaiting() }

	fun freeze(context: Context, packages: List<String>, sleepAfter: Boolean = false) {
		val job = Job(context.applicationContext, packages, sleepAfter)
		val current = service
		if (current != null && current.asBinder().pingBinder()) {
			execute(current, job)
			return
		}

		service = null
		waiting.add(job)
		if (waiting.size > 1) return // Already binding

		try {
			mainHandler.postDelayed(bindTimeout, BIND_TIMEOUT_MS)
			Shizuku.bindUserService(serviceArgs, connection)
		} catch (e: RuntimeException) {
			Log.e(TAG, "Could not bind the Shizuku service", e)
			mainHandler.removeCallbacks(bindTimeout)
			failWaiting()
		}
	}

	private fun failWaiting() {
		val context = waiting.firstOrNull()?.context ?: return
		waiting.clear()
		Toast.makeText(context, R.string.shizuku_failed, Toast.LENGTH_LONG).show()
	}

	private fun execute(shell: IShellService, job: Job) {
		worker.execute {
			var failed = 0
			try {
				// Freezing ourselves kills this process, so that comes last.
				val (self, others) = job.packages.partition { it == BuildConfig.APPLICATION_ID }
				others.forEach { if (!shell.forceStop(it)) failed++ }
				if (job.sleepAfter) {
					ignoreOwnScreenOff()
					shell.sleepScreen()
				}
				self.forEach { shell.forceStop(it) }
			} catch (e: Exception) { // RemoteException if Shizuku was stopped meanwhile
				Log.e(TAG, "Freezing failed", e)
				failed = job.packages.size
			}
			mainHandler.post {
				if (failed > 0) {
					Toast.makeText(job.context, R.string.shizuku_failed, Toast.LENGTH_LONG).show()
				}
				onFinished?.invoke()
			}
		}
	}
}
