package ru.kafpin.eventplanner.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.FriendSummaryDto
import ru.kafpin.eventplanner.data.remote.dto.UserSearchDto
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.ProfileRepository
import ru.kafpin.eventplanner.data.repository.eventRequest

internal enum class FriendsSection(val label: Int, val emptyMessage: Int) {
    FRIENDS(R.string.friends_title, R.string.friends_none),
    INCOMING(R.string.friends_incoming, R.string.friends_no_incoming),
    OUTGOING(R.string.friends_outgoing, R.string.friends_no_outgoing),
    SEARCH(R.string.friends_search, R.string.friends_no_results)
}

internal enum class FriendRelation {
    FRIEND, INCOMING, OUTGOING, CANDIDATE
}

internal data class FriendRow(
    val userId: Long,
    val name: String,
    val email: String,
    val relation: FriendRelation,
    val actionsEnabled: Boolean = true,
    val avatarUrl: String? = null
)

internal data class Contacts(
    val friends: List<FriendSummaryDto>,
    val requests: List<FriendSummaryDto>
) {
    private val relations = buildMap {
        requests.forEach {
            put(it.userId, if (it.incomingRequest) FriendRelation.INCOMING else FriendRelation.OUTGOING)
        }
        friends.forEach { put(it.userId, FriendRelation.FRIEND) }
    }

    fun relation(userId: Long) = relations[userId] ?: FriendRelation.CANDIDATE
}

internal data class FriendsState(
    val section: FriendsSection = FriendsSection.FRIENDS,
    val contacts: Contacts? = null,
    val query: String = "",
    val results: List<UserSearchDto>? = null,
    val loadingContacts: Boolean = false,
    val searching: Boolean = false,
    val updating: Boolean = false,
    val contactsError: EventRequestException? = null,
    val searchError: EventRequestException? = null,
    val actionError: EventRequestException? = null,
    val notice: Int? = null
) {
    val contactsBusy get() = loadingContacts || updating

    fun rows(): List<FriendRow> {
        val actionsEnabled = contacts != null && !contactsBusy
        val rows = when (section) {
            FriendsSection.FRIENDS -> contacts?.friends.orEmpty().map { it.toRow(FriendRelation.FRIEND) }
            FriendsSection.INCOMING -> contacts?.requests.orEmpty()
                .filter { it.incomingRequest }.map { it.toRow(FriendRelation.INCOMING, actionsEnabled) }
            FriendsSection.OUTGOING -> contacts?.requests.orEmpty()
                .filterNot { it.incomingRequest }.map { it.toRow(FriendRelation.OUTGOING) }
            FriendsSection.SEARCH -> results.orEmpty().map { user ->
                val relation = contacts?.relation(user.userId) ?: FriendRelation.CANDIDATE
                FriendRow(user.userId, "${user.firstName} ${user.lastName}", user.email, relation, actionsEnabled, user.avatarUrl)
            }
        }
        return rows.sortedBy { it.name.lowercase() }
    }

    private fun FriendSummaryDto.toRow(relation: FriendRelation, enabled: Boolean = true) =
        FriendRow(userId, fullName, email, relation, enabled, avatarUrl)
}

internal class FriendsViewModel(private val repository: ProfileRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(FriendsState())
    val state = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun select(section: FriendsSection) {
        mutableState.update { it.copy(section = section, actionError = null, notice = null) }
    }

    fun refresh() {
        if (state.value.contactsBusy) return
        mutableState.update { it.copy(loadingContacts = true, contactsError = null) }
        viewModelScope.launch { loadContacts() }
    }

    fun updateQuery(query: String) {
        mutableState.update {
            if (it.query == query) it else it.copy(query = query, results = null, searchError = null)
        }
    }

    fun search() {
        val current = state.value
        val query = current.query
        if (query.isBlank() || current.searching) return
        mutableState.update { it.copy(searching = true, searchError = null, results = null) }
        viewModelScope.launch {
            val error = eventRequest {
                val results = repository.searchUsers(query.trim())
                mutableState.update { if (it.query == query) it.copy(results = results) else it }
            }
            mutableState.update { it.copy(searching = false, searchError = if (it.query == query) error else null) }
        }
    }

    fun send(row: FriendRow) {
        if (state.value.contacts?.relation(row.userId) != FriendRelation.CANDIDATE) return
        mutate(R.string.friends_sent, { repository.sendRequest(row.userId) }) { contacts ->
            contacts.copy(requests = contacts.requests + FriendSummaryDto(row.userId, row.name, row.email))
        }
    }

    fun remove(row: FriendRow) {
        if (state.value.contacts?.relation(row.userId) != FriendRelation.FRIEND) return
        mutate(R.string.friends_removed, { repository.removeFriend(row.userId) }) { contacts ->
            contacts.copy(friends = contacts.friends.filterNot { it.userId == row.userId })
        }
    }

    fun respond(row: FriendRow, accept: Boolean) {
        if (state.value.contacts?.relation(row.userId) != FriendRelation.INCOMING) return
        val notice = if (accept) R.string.friends_accepted else R.string.friends_declined
        mutate(notice, { repository.respond(row.userId, accept) }) { contacts ->
            val requests = contacts.requests.filterNot { it.userId == row.userId }
            val friends = if (accept) contacts.friends + FriendSummaryDto(row.userId, row.name, row.email)
                else contacts.friends
            Contacts(friends, requests)
        }
    }

    private fun mutate(notice: Int, action: suspend () -> Unit, updateContacts: (Contacts) -> Contacts) {
        val current = state.value
        val contacts = current.contacts ?: return
        if (current.contactsBusy) return
        mutableState.update { it.copy(updating = true, actionError = null, notice = null) }
        viewModelScope.launch {
            val error = eventRequest { action() }
            mutableState.update {
                it.copy(
                    contacts = if (error == null) updateContacts(contacts) else contacts,
                    actionError = error,
                    notice = notice.takeIf { _ -> error == null },
                    loadingContacts = true,
                    contactsError = null,
                    updating = false
                )
            }
            loadContacts()
        }
    }

    private suspend fun loadContacts() {
        val error = eventRequest {
            val contacts = Contacts(repository.getFriends(), repository.getRequests())
            mutableState.update { it.copy(contacts = contacts) }
        }
        mutableState.update { it.copy(loadingContacts = false, contactsError = error) }
    }
}
