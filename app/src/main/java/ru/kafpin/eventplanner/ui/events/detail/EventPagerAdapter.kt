package ru.kafpin.eventplanner.ui.events.detail

import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter

class EventPagerAdapter(
    fragment: Fragment,
    private val eventId: Long,
    private val staff: Boolean,
    private val archived: Boolean
) : FragmentStateAdapter(fragment) {

    override fun getItemCount(): Int = 5

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> EventTasksFragment.newInstance(eventId, staff, archived)
            1 -> EventTasksFragment.newInstance(eventId, staff, archived, bookingsOnly = true)
            2 -> EventVotingFragment()
            3 -> EventFinanceFragment.newInstance(eventId)
            4 -> EventChatFragment.newInstance(eventId)
            else -> throw IllegalArgumentException()
        }
    }
}
