/*
The MIT License (MIT)

Copyright (c) 2015 axxapy
Copyright (c) 2018 Hocuri

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
*/

// Modified for Absolute Zero, 2026.

package nb.absolute.zero.userInterface.mainActivity

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import nb.absolute.zero.AsyncDelegated
import nb.absolute.zero.R
import nb.absolute.zero.backend.ShizukuFreezer
import nb.absolute.zero.backend.forgetRootDenial
import nb.absolute.zero.backend.getApplications
import nb.absolute.zero.database.prefIntroAlreadyShown
import nb.absolute.zero.database.prefListSortMode
import nb.absolute.zero.userInterface.FreezeShortcutActivity
import nb.absolute.zero.userInterface.MyActivityCompanion
import nb.absolute.zero.userInterface.intro.IntroActivity
import nb.absolute.zero.userInterface.requestUsageStatsPermission
import nb.absolute.zero.userInterface.settingsActivity.SettingsActivity
import nb.absolute.zero.userInterface.showSortChooserDialog

class MainActivity : AppCompatActivity() {
	private lateinit var appsListAdapter: AppsListAdapter
	private lateinit var progressBar: View
	private lateinit var fab: ExtendedFloatingActionButton
	internal lateinit var coordinator: View
		private set

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		// Accessing prefListSortMode sometimes took a lot of time -> I am doing it asynchronously
		val listSortMode by AsyncDelegated { prefListSortMode }
		val applications by AsyncDelegated { getApplications(applicationContext) }

		setContentView(R.layout.activity_main)
		coordinator = findViewById(R.id.coordinator)
		progressBar = findViewById(R.id.progress)
		fab = findViewById(R.id.fab)

		val listView = findViewById<RecyclerView>(R.id.list)
		listView.layoutManager = LinearLayoutManager(this)
		appsListAdapter = AppsListAdapter(this, listSortMode)
		listView.adapter = appsListAdapter
		listView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
			override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
				if (dy > 0) fab.shrink() else if (dy < 0) fab.extend()
			}
		})

		findViewById<TextInputEditText>(R.id.search).doAfterTextChanged {
			appsListAdapter.searchPattern = it?.toString().orEmpty()
		}
		findViewById<ChipGroup>(R.id.filters).setOnCheckedStateChangeListener { _, ids ->
			appsListAdapter.filter = when (ids.firstOrNull()) {
				R.id.chipPending -> ListFilter.PENDING
				R.id.chipAlways -> ListFilter.ALWAYS
				R.id.chipSmart -> ListFilter.SMART
				R.id.chipNever -> ListFilter.NEVER
				else -> ListFilter.ALL
			}
		}

		fab.setOnClickListener {
			startActivity(Intent(this, FreezeShortcutActivity::class.java))
		}
		findViewById<MaterialToolbar>(R.id.toolbar).setOnMenuItemClickListener(::onMenuItem)
		findViewById<SwipeRefreshLayout>(R.id.swiperefresh).setOnRefreshListener { recreate() }

		// We want the dialog to be only shown in onResume, not in onCreate as the app intro is supposed to be shown before this dialog:
		doOnResume {
			requestUsageStatsPermission(Companion, this) {
				appsListAdapter.setAndLoadItems(applications)
			}
			false // do not execute again
		}
	}

	override fun onResume() {
		super.onResume()

		// Show the app intro at the first launch:
		if (prefIntroAlreadyShown) {
			startActivity(Intent(this, IntroActivity::class.java))
			return
		}

		Companion.onResume(this)

		// Shizuku freezes in the background, so update the list when it is done
		ShizukuFreezer.onFinished = {
			appsListAdapter.deleteAppInfos()
			appsListAdapter.refresh()
		}

		// Refresh the apps list because it could have changed in the meantime (or Companion.onResume())
		appsListAdapter.refresh()
	}

	override fun onRestart() {
		super.onRestart()
		forgetRootDenial()
	}

	override fun onPause() {
		super.onPause()
		ShizukuFreezer.onFinished = null
		appsListAdapter.deleteAppInfos() // The ApplicationInfos might be outdated when we return
	}

	override fun onStop() {
		super.onStop()
		appsListAdapter.trimMemory()
	}

	fun hideProgressBar() {
		progressBar.visibility = View.GONE
	}

	internal fun showPendingCount(count: Int) {
		fab.text = if (count == 0) getString(R.string.freeze_shortcut_label)
		else getString(R.string.freeze_count, count)
	}

	private fun onMenuItem(item: MenuItem): Boolean = when (item.itemId) {
		R.id.action_create_shortcut -> {
			createShortcut()
			true
		}

		R.id.action_settings -> {
			startActivity(Intent(this, SettingsActivity::class.java))
			// Recreate after the settingsActivity was shown as settings might have changed:
			doOnResume {
				// recreate() should not be called from onResume() directly.
				Handler(Looper.getMainLooper()).post { recreate() }
				false
			}
			true
		}

		R.id.action_sort -> {
			showSortChooserDialog(Companion, this, prefListSortMode) { index ->
				prefListSortMode = index
				appsListAdapter.sortModeIndex = index
				appsListAdapter.sortList(true)
				appsListAdapter.refresh()
			}
			true
		}

		else -> false
	}

	private fun createShortcut() {
		val labels = arrayOf(
			getString(R.string.freeze_shortcut_label),
			getString(R.string.freeze_screen_off_label)
		)
		MaterialAlertDialogBuilder(this)
			.setTitle(R.string.create_freeze_shortcut)
			.setItems(labels) { _, which -> pinShortcut(screenOff = which == 1) }
			.setNegativeButton(android.R.string.cancel, null)
			.show()
	}

	private fun pinShortcut(screenOff: Boolean) {
		val intent = FreezeShortcutActivity.createShortcutIntent(this, screenOff)
			.setAction(Intent.ACTION_MAIN)
		val id = if (screenOff) "pinned_freeze_screen_off" else "pinned_freeze"
		val label = if (screenOff) R.string.freeze_screen_off_short_label else R.string.freeze_shortcut_label
		val shortcut = ShortcutInfoCompat.Builder(this, id)
			.setShortLabel(getString(label))
			.setIcon(IconCompat.createWithResource(this, R.drawable.ic_freeze))
			.setIntent(intent)
			.build()
		ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)
	}

	companion object Companion : MyActivityCompanion()
}
