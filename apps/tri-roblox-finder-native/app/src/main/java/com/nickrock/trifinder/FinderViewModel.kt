package com.nickrock.trifinder

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nickrock.trifinder.data.FinderDatabase
import com.nickrock.trifinder.data.FinderRepository
import com.nickrock.trifinder.data.UsernameCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FinderUiState(
    val currentUsername: String = "",
    val status: String = "READY",
    val isSearching: Boolean = false,
    val cursor: Int = 0,
    val checkedCount: Int = 0,
    val possibleCount: Int = 0,
    val selectedUsername: String = "",
    val message: String = "",
    val error: String = ""
) {
    val progress: Float get() = cursor.toFloat() / FinderRepository.TOTAL_COMBINATIONS
    val remaining: Int get() = FinderRepository.TOTAL_COMBINATIONS - cursor
}

class FinderViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = FinderDatabase.get(application).checks()
    private val repository = FinderRepository(application)
    private var searchJob: Job? = null

    private val _state = MutableStateFlow(FinderUiState())
    val state: StateFlow<FinderUiState> = _state.asStateFlow()

    val history: StateFlow<List<UsernameCheck>> =
        dao.observeHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val candidates: StateFlow<List<UsernameCheck>> =
        dao.observePossibleMatches().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { refreshCounts(repository.getCursor()) }
        viewModelScope.launch {
            repository.cursorFlow.collect { cursor -> _state.update { it.copy(cursor = cursor) } }
        }
        viewModelScope.launch {
            history.collect { _ ->
                _state.update { it.copy(checkedCount = dao.countChecked()) }
            }
        }
        viewModelScope.launch {
            candidates.collect { rows -> _state.update { it.copy(possibleCount = rows.size) } }
        }
    }

    private suspend fun refreshCounts(cursor: Int) {
        _state.update {
            it.copy(cursor = cursor, checkedCount = dao.countChecked(), possibleCount = dao.countPossible())
        }
    }

    fun startSearch() {
        if (searchJob?.isActive == true) return
        searchJob = viewModelScope.launch {
            _state.update { it.copy(isSearching = true, status = "SEARCHING", error = "", message = "") }
            var cursor = repository.getCursor()
            var requestsThisRun = 0
            try {
                while (cursor < FinderRepository.TOTAL_COMBINATIONS) {
                    val username = FinderRepository.usernameAt(cursor)
                    if (dao.wasChecked(username)) {
                        cursor++
                        repository.saveCursor(cursor)
                        continue
                    }
                    _state.update { it.copy(currentUsername = username.uppercase(), status = "CHECKING") }
                    val result = repository.lookup(username)
                    dao.insert(UsernameCheck(result.username, result.accountExists, result.checkedAt, result.userId))
                    cursor++
                    repository.saveCursor(cursor)
                    requestsThisRun++
                    refreshCounts(cursor)

                    if (!result.accountExists) {
                        _state.update {
                            it.copy(
                                currentUsername = username.uppercase(),
                                status = "POSSIBLE MATCH",
                                isSearching = false,
                                message = "Roblox hat keinen exakten Account zurückgegeben. Das ist keine Garantie für die Registrierbarkeit."
                            )
                        }
                        return@launch
                    }
                    _state.update { it.copy(status = "TAKEN") }
                    if (requestsThisRun >= FinderRepository.MAX_REQUESTS_PER_RUN) {
                        _state.update {
                            it.copy(
                                status = "SESSION PAUSED",
                                isSearching = false,
                                message = "100 Abfragen in diesem Suchlauf erreicht. Du kannst später fortsetzen."
                            )
                        }
                        return@launch
                    }
                    delay(FinderRepository.MIN_INTERVAL_MS)
                }
                _state.update {
                    it.copy(status = "COMPLETE", isSearching = false, message = "Alle 17.576 Kombinationen wurden geprüft.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        status = "PAUSED — ERROR",
                        isSearching = false,
                        error = error.message ?: "Unbekannter Fehler. Suche pausiert."
                    )
                }
            } finally {
                _state.update { if (it.isSearching) it.copy(isSearching = false) else it }
            }
        }
    }

    fun stopSearch() {
        searchJob?.cancel()
        searchJob = null
        _state.update {
            it.copy(isSearching = false, status = "PAUSED", message = "Suche angehalten. Dein Fortschritt ist gespeichert.")
        }
    }

    fun nextUsername() {
        if (searchJob?.isActive != true) startSearch()
    }

    fun selectUsername(username: String) {
        _state.update { it.copy(selectedUsername = username, message = "$username ausgewählt. Jetzt kopieren oder Roblox öffnen.") }
    }

    fun clearError() { _state.update { it.copy(error = "") } }
}
