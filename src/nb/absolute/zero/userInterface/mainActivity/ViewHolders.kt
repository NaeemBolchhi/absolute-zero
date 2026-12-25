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

package nb.absolute.zero.userInterface.mainActivity

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import nb.absolute.zero.R
import nb.absolute.zero.backend.FreezerService
import nb.absolute.zero.backend.ShizukuFreezer
import nb.absolute.zero.backend.getPendingFreezeExplanation
import nb.absolute.zero.backend.shouldUseRoot
import nb.absolute.zero.database.FreezeMode
import nb.absolute.zero.database.usageStatsAvailable
import java.util.Locale

abstract class AbstractViewHolder(v: View) : RecyclerView.ViewHolder(v) {
	abstract fun setName(name: String, highlight: String?)
	abstract fun bindTo(item: AbstractListItem)
}

class ViewHolderApp(
	v: View, private val context: Context,
	private val appsListAdapter: AppsListAdapter
) : AbstractViewHolder(v) {

	private val imgIcon: ImageView = v.findViewById(R.id.imgIcon)
	private val txtAppName: TextView = v.findViewById(R.id.txtAppName)
	private val txtStatus: TextView = v.findViewById(R.id.txtStatus)
	private val modeGroup: MaterialButtonToggleGroup = v.findViewById(R.id.modeGroup)

	private val modeButtons = mapOf(
		FreezeMode.ALWAYS to R.id.btnAlways,
		FreezeMode.WHEN_INACTIVE to R.id.btnSmart,
		FreezeMode.NEVER to R.id.btnNever
	)

	private lateinit var listItem: ListItemApp

	init {
		v.setOnLongClickListener {
			val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
			infoIntent.data = Uri.parse("package:${listItem.packageName}")
			context.startActivity(infoIntent)
			true
		}

		v.setOnClickListener {
			// If the freeze mode is NEVER and the freezer (=accessibility) service is enabled, ask first
			val automatic = FreezerService.isEnabled || ShizukuFreezer.isReady(context)
			if (listItem.freezeMode == FreezeMode.NEVER && automatic) {
				MaterialAlertDialogBuilder(context)
					.setTitle(listItem.text)
					.setMessage(R.string.freeze_question)
					.setPositiveButton(android.R.string.ok) { _, _ -> listItem.freeze(context) }
					.setNegativeButton(android.R.string.cancel, null)
					.show()
			} else {
				listItem.freeze(context)
			}
			if (context.shouldUseRoot()) {
				// With root, this screen is not left while freezing, so refresh here.
				appsListAdapter.refresh()
			}
		}

		// Without usage stats we can not know whether an app is 'inactive'
		if (!usageStatsAvailable) {
			v.findViewById<View>(R.id.btnSmart).visibility = View.GONE
		}

		modeButtons.forEach { (mode, id) ->
			v.findViewById<View>(id).setOnClickListener {
				listItem.setFreezeModeTo(mode, showSnackbar = true)
			}
		}
	}

	override fun setName(name: String, highlight: String?) {
		val text = SpannableString(name)
		if (!highlight.isNullOrEmpty()) {
			val color = MaterialColors.getColor(itemView, androidx.appcompat.R.attr.colorPrimary)
			val lower = name.lowercase(Locale.ROOT)
			var index = lower.indexOf(highlight)
			while (index >= 0 && index + highlight.length <= text.length) {
				text.setSpan(
					ForegroundColorSpan(color), index, index + highlight.length,
					Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
				)
				index = lower.indexOf(highlight, index + highlight.length)
			}
		}
		txtAppName.text = text
	}

	override fun bindTo(item: AbstractListItem) {
		listItem = item as ListItemApp
		refresh()
	}

	internal fun refresh() {
		setName(listItem.text, appsListAdapter.searchPattern)
		modeGroup.check(modeButtons.getValue(listItem.freezeMode))

		var status = getPendingFreezeExplanation(
			listItem.freezeMode,
			listItem.applicationInfo,
			appsListAdapter.usageStatsMap?.get(listItem.packageName),
			context
		)
		val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
		if (usm.isAppInactive(listItem.packageName)) {
			status += " " + context.getString(R.string.currently_inactive_in_brackets)
		}
		txtStatus.text = status

		imgIcon.setImageDrawable(appsListAdapter.cacheAppIcon[listItem.packageName])
		if (appsListAdapter.cacheAppIcon[listItem.packageName] == null) {
			val item = listItem
			GlobalScope.launch { item.loadNameAndIcon(this@ViewHolderApp) }
		}
	}
}

internal class ViewHolderSectionHeader(v: View) : AbstractViewHolder(v) {
	private val textView = v.findViewById<TextView>(R.id.textView)

	override fun bindTo(item: AbstractListItem) {
		setName(item.text, "")
	}

	override fun setName(name: String, highlight: String?) {
		textView.text = name
	}
}
