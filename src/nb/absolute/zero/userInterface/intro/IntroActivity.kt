/*
Copyright (c) 2018,2019 Hocuri
Copyright (c) 2019 Robin Naumann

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

// Modified for Absolute Zero, 2026.

package nb.absolute.zero.userInterface.intro

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ViewFlipper
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import nb.absolute.zero.BuildConfig
import nb.absolute.zero.R
import nb.absolute.zero.backend.FreezerService
import nb.absolute.zero.database.prefIntroAlreadyShown
import nb.absolute.zero.userInterface.showAccessibilityDialog

class IntroActivity : AppCompatActivity() {

	private lateinit var pages: ViewFlipper
	private lateinit var next: View

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_intro)
		pages = findViewById(R.id.pages)
		next = findViewById(R.id.next)

		val start = if (intent.action == INTRO_SHOW_ACCESSIBILITY_SERVICE_CHOOSER) {
			pages.childCount - 1
		} else {
			savedInstanceState?.getInt(KEY_PAGE) ?: 0
		}
		showPage(start)

		next.setOnClickListener { showPage(pages.displayedChild + 1) }
		findViewById<View>(R.id.accessibilityYes).setOnClickListener { showAccessibilityDialog(this) }
		findViewById<View>(R.id.accessibilityNo).setOnClickListener { done() }

		// Back goes to the previous page; on the first page it does nothing.
		onBackPressedDispatcher.addCallback(this) {
			if (intent.action == INTRO_SHOW_ACCESSIBILITY_SERVICE_CHOOSER) finish()
			else if (pages.displayedChild > 0) showPage(pages.displayedChild - 1)
		}
	}

	private fun showPage(index: Int) {
		pages.displayedChild = index
		val last = index == pages.childCount - 1
		next.visibility = if (last) View.GONE else View.VISIBLE
		if (last && FreezerService.isEnabled) done()
	}

	override fun onResume() {
		super.onResume()
		if (pages.displayedChild == pages.childCount - 1 && FreezerService.isEnabled) {
			Log.i(TAG, "Done on resume activity")
			done()
		}
	}

	override fun onSaveInstanceState(outState: Bundle) {
		super.onSaveInstanceState(outState)
		outState.putInt(KEY_PAGE, pages.displayedChild)
	}

	private fun done() {
		prefIntroAlreadyShown = false
		finish()
	}
}

private const val TAG = "SF-IntroActivity"
private const val KEY_PAGE = "page"

const val INTRO_SHOW_ACCESSIBILITY_SERVICE_CHOOSER =
	BuildConfig.APPLICATION_ID + "SHOW_ACCESSIBILITY_SERVICE_CHOOSER"
