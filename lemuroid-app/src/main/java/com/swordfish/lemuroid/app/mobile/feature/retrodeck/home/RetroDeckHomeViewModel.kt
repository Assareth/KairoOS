/*
 * RetroDeckHomeViewModel.kt
 *
 * ViewModel for RetroDeck OS Universal Game Library:
 * - Single universal game stream across all imported platforms (no forced console selector)
 * - Sorting (Last Played, Name, Import Date, Most Played)
 * - Favorites filter & instant FTS search
 * - Continue Playing strip
 * - Asynchronous save-availability cache (off main thread, zero scroll jank)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.swordfish.lemuroid.common.paging.buildFlowPaging
import com.swordfish.lemuroid.lib.achievements.RetroAchievementsConsoleMap
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.dao.GameListQuery
import com.swordfish.lemuroid.lib.library.db.dao.GameSearchDao
import com.swordfish.lemuroid.lib.library.db.dao.GameSortOrder
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.SavesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class RetroDeckHomeViewModel(
    private val appContext: Context,
    private val retrogradeDb: RetrogradeDatabase,
    private val savesManager: SavesManager,
) : ViewModel() {
    class Factory(
        private val appContext: Context,
        private val retrogradeDb: RetrogradeDatabase,
        private val savesManager: SavesManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            RetroDeckHomeViewModel(appContext, retrogradeDb, savesManager) as T
    }

    private val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)

    val sortOrder =
        MutableStateFlow(
            GameSortOrder.parse(prefs.getString(PREF_SORT_ORDER, GameSortOrder.RECENTLY_PLAYED.name)),
        )

    val favoritesOnly = MutableStateFlow(false)
    val searchQuery = MutableStateFlow("")
    val selectedGame = MutableStateFlow<Game?>(null)

    val totalGamesCount: StateFlow<Int> =
        retrogradeDb.gameDao().countGames()
            .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val favoritesCount: StateFlow<Int> =
        retrogradeDb.gameDao().countFavorites()
            .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val continuePlaying: StateFlow<List<Game>> =
        retrogradeDb.gameDao().selectFirstFavoritesRecents(5)
            .combine(retrogradeDb.gameDao().selectFirstUnfavoriteRecents(8)) { favs, others ->
                (favs.filter { it.lastPlayedAt != null } + others)
                    .distinctBy { it.id }
                    .sortedByDescending { it.lastPlayedAt ?: 0L }
                    .take(10)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val universalGames: Flow<PagingData<Game>> =
        combine(
            sortOrder,
            favoritesOnly,
        ) { order, favOnly -> order to favOnly }
            .flatMapLatest { (order, favOnly) ->
                buildFlowPaging(PAGE_SIZE, viewModelScope) {
                    retrogradeDb.gameDao().selectPaged(GameListQuery.all(order, favOnly))
                }
            }
            .cachedIn(viewModelScope)

    val searchResults: Flow<PagingData<Game>> =
        searchQuery
            .debounce(150.milliseconds)
            .flatMapLatest { query ->
                if (GameSearchDao.sanitizeFtsQuery(query).isEmpty()) {
                    flowOf(PagingData.empty())
                } else {
                    buildFlowPaging(PAGE_SIZE, viewModelScope) { retrogradeDb.gameSearchDao().search(query) }
                }
            }
            .cachedIn(viewModelScope)

    /** Lightweight cached map of gameId -> hasSaveFile, populated off main thread. */
    private val saveCache = ConcurrentHashMap<Int, Boolean>()
    val saveAvailability = MutableStateFlow<Map<Int, Boolean>>(emptyMap())

    fun checkSaveForGame(game: Game) {
        if (saveCache.containsKey(game.id)) return
        saveCache[game.id] = false
        viewModelScope.launch {
            val hasSave =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val info = savesManager.getSaveRAMInfo(game)
                        info.exists
                    }.getOrDefault(false)
                }
            saveCache[game.id] = hasSave
            saveAvailability.value = HashMap(saveCache)
        }
    }

    fun setSortOrder(order: GameSortOrder) {
        sortOrder.value = order
        prefs.edit().putString(PREF_SORT_ORDER, order.name).apply()
    }

    fun cycleSortOrder() {
        val all =
            listOf(
                GameSortOrder.RECENTLY_PLAYED,
                GameSortOrder.NAME,
                GameSortOrder.IMPORT_DATE,
                GameSortOrder.MOST_PLAYED,
            )
        val nextIndex = (all.indexOf(sortOrder.value) + 1) % all.size
        setSortOrder(all[nextIndex])
    }

    fun setFavoritesOnly(enabled: Boolean) {
        favoritesOnly.value = enabled
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectGame(game: Game?) {
        selectedGame.value = game
        if (game != null) checkSaveForGame(game)
    }

    fun supportsAchievements(game: Game): Boolean =
        runCatching { RetroAchievementsConsoleMap.isSupported(GameSystem.findById(game.systemId).id) }
            .getOrDefault(false)

    companion object {
        private const val PAGE_SIZE = 36
        private const val PREF_SORT_ORDER = "retrodeck_universal_sort_order"
    }
}
