package com.rizzai.app

import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.rizzai.app.db.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Profile manager screen showing all saved conversation profiles.
 * Supports tap to edit, swipe to delete, and add new person via FAB.
 */
class ProfileManagerActivity : AppCompatActivity() {

    private lateinit var profileRepository: ProfileRepository
    private lateinit var adapter: ProfileAdapter
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyState: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile_manager)

        profileRepository = ProfileRepository(this)
        recyclerView = findViewById(R.id.profiles_recycler)
        emptyState = findViewById(R.id.empty_state)

        // Back button
        findViewById<ImageView>(R.id.btn_back).setOnClickListener { finish() }

        // Setup RecyclerView
        adapter = ProfileAdapter(
            onItemClick = { profile ->
                ProfileBottomSheet.newInstance(profile.id)
                    .show(supportFragmentManager, "edit_profile")
            },
            onSetActive = { profile ->
                val coordinator = FlowCoordinator(this, CoroutineScope(Dispatchers.Main))
                coordinator.setCurrentProfileId(profile.id)
                Toast.makeText(this, "${profile.name} set as active", Toast.LENGTH_SHORT).show()
            }
        )

        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        // Swipe to delete
        setupSwipeToDelete()

        // FAB
        findViewById<FloatingActionButton>(R.id.fab_add_person).setOnClickListener {
            ProfileBottomSheet.newInstance().show(supportFragmentManager, "new_profile")
        }
    }

    override fun onResume() {
        super.onResume()
        loadProfiles()
    }

    private fun loadProfiles() {
        CoroutineScope(Dispatchers.Main).launch {
            val profiles = profileRepository.getAll()
            adapter.submitList(profiles)

            if (profiles.isEmpty()) {
                emptyState.visibility = View.VISIBLE
                recyclerView.visibility = View.GONE
            } else {
                emptyState.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
            }
        }
    }

    private fun setupSwipeToDelete() {
        val swipeHandler = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            override fun onMove(
                rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val profile = adapter.getProfileAt(position)

                AlertDialog.Builder(this@ProfileManagerActivity)
                    .setTitle(getString(R.string.delete_confirm_title))
                    .setMessage(getString(R.string.delete_confirm_message, profile.name))
                    .setPositiveButton("Delete") { _, _ ->
                        CoroutineScope(Dispatchers.Main).launch {
                            profileRepository.deleteById(profile.id)
                            loadProfiles()
                        }
                    }
                    .setNegativeButton("Cancel") { _, _ ->
                        adapter.notifyItemChanged(position) // Reset swipe
                    }
                    .setOnCancelListener {
                        adapter.notifyItemChanged(position)
                    }
                    .show()
            }

            override fun onChildDraw(
                c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                if (dX < 0) {
                    val itemView = vh.itemView
                    val deleteIcon = ContextCompat.getDrawable(
                        this@ProfileManagerActivity, R.drawable.ic_delete
                    )
                    val iconMargin = 40
                    val iconTop = itemView.top + (itemView.height - (deleteIcon?.intrinsicHeight ?: 0)) / 2
                    val iconBottom = iconTop + (deleteIcon?.intrinsicHeight ?: 0)
                    val iconRight = itemView.right - iconMargin
                    val iconLeft = iconRight - (deleteIcon?.intrinsicWidth ?: 0)

                    deleteIcon?.setBounds(iconLeft, iconTop, iconRight, iconBottom)
                    deleteIcon?.draw(c)
                }
                super.onChildDraw(c, rv, vh, dX, dY, actionState, isCurrentlyActive)
            }
        }

        ItemTouchHelper(swipeHandler).attachToRecyclerView(recyclerView)
    }
}
