/*
 * RetroDeckHomeViewModel.kt
 *
 * ViewModel for RetroDeck OS Universal Game Library:
 * - Single universal game stream across all imported platforms (no forced console selector)
 * - Sorting (Last Played, Name, Import Date, Most Played)
 * - Favorites filter & instant FTS search
 * - Platform index and recent sessions
 * - Asynchronous save-availability cache (off main thread, zero scroll jank)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import com.swordfish.lemuroid.lib.achievements.RetroAchievementsConsoleMap
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.dao.GameListQuery
import com.swordfish.lemuroid.lib.library.db.dao.GameSortOrder
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.SavesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

internal fun indexSelection(ids: List<Int>, selectedId: Int?): Int? =
    selectedId?.takeIf { it in ids } ?: ids.firstOrNull()

internal fun splitIndex(widthDp: Int, heightDp: Int): Boolean = widthDp >= 560 && widthDp > heightDp

@OptIn(ExperimentalCoroutinesApi::class)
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
    val searchOpen = MutableStateFlow(false)
    val searchQuery = MutableStateFlow("")
    val platform = MutableStateFlow<String?>(null)
    val systems = retrogradeDb.gameDao().selectSystemsWithCount()
        .map { rows -> rows.sortedBy { it.systemId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val selectedGame = MutableStateFlow<Game?>(null)
    private val details = MutableStateFlow<Game?>(null)
    val detailsGame: StateFlow<Game?> = details
    private var selection = KairoSelection()
    private var detailsObserver: Job? = null
    internal val launchMode = MutableStateFlow(KairoLaunch.NORMAL)
    // Paging can publish an empty snapshot during re-entry or search. Keep the
    // navigation anchor, never the corresponding launch action, across that gap.
    var preferredId: Int? = null
        private set

    val totalGamesCount: StateFlow<Int> =
        retrogradeDb.gameDao().countGames()
            .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val recentGames: StateFlow<List<Game>> =
        retrogradeDb.gameDao().selectFirstFavoritesRecents(10)
            .combine(retrogradeDb.gameDao().selectFirstUnfavoriteRecents(10)) { favs, others ->
                (favs.filter { it.lastPlayedAt != null } + others)
                    .distinctBy { it.id }
                    .sortedByDescending { it.lastPlayedAt ?: 0L }
                    .take(10)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Cache only the latest generation. A cached Pager per keystroke would live until the
    // ViewModel is destroyed. Filtering the loaded page, not the snapshot, preserves append.
    val games: Flow<PagingData<Game>> =
        combine(sortOrder, favoritesOnly, platform, searchQuery) { order, favorites, system, raw ->
            flow {
                val query = raw.trim()
                if (query.isNotEmpty()) {
                    emit(PagingData.empty<Game>())
                    delay(150)
                }
                val pager = Pager(PagingConfig(PAGE_SIZE, enablePlaceholders = false)) {
                    when {
                        query.isNotEmpty() -> retrogradeDb.gameSearchDao().search(query)
                        system != null -> retrogradeDb.gameDao().selectPaged(GameListQuery.bySystems(listOf(system), order))
                        else -> retrogradeDb.gameDao().selectPaged(GameListQuery.all(order, favorites))
                    }
                }
                pager.flow.collect { page ->
                    emit(
                        page.filter { game ->
                            (!favorites || game.isFavorite) && (system == null || game.systemId == system)
                        },
                    )
                }
            }
        }.flatMapLatest { it }.cachedIn(viewModelScope)

    /** Lightweight cached map of gameId -> hasSaveFile, populated off main thread. */
    private val saveCache = ConcurrentHashMap<Int, Boolean>()
    private val lastCheckedSession = mutableMapOf<Int, Long?>()
    val saveAvailability = MutableStateFlow<Map<Int, Boolean>>(emptyMap())

    fun checkSaveForGame(game: Game) {
        if (saveCache.containsKey(game.id) && lastCheckedSession[game.id] == game.lastPlayedAt) return
        lastCheckedSession[game.id] = game.lastPlayedAt
        saveCache[game.id] = false
        viewModelScope.launch {
            val hasSave =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val info = savesManager.getSaveRAMInfo(game)
                        info.exists
                    }.getOrDefault(false)
                }
            if (lastCheckedSession[game.id] != game.lastPlayedAt) return@launch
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
        // A new Paging snapshot must not replace the game under an open sheet.
        if (selection.detailsId != null) return
        selection = selection.focus(game?.id)
        if (game != null) preferredId = game.id
        selectedGame.value = game
        if (game != null) checkSaveForGame(game)
    }

    fun openDetails(game: Game) = prepareDetails(game, KairoLaunch.NORMAL)

    internal fun prepareDetails(game: Game, mode: KairoLaunch) {
        detailsObserver?.cancel()
        selection = selection.select(game.id)
        preferredId = game.id
        selectedGame.value = game
        launchMode.value = mode
        details.value = game
        checkSaveForGame(game)
        detailsObserver = viewModelScope.launch {
            retrogradeDb.gameDao().selectByIdFlow(game.id).collect { live ->
                if (!selection.canPlay(game.id)) return@collect
                if (live == null) {
                    closeDetails()
                    selectGame(null)
                } else {
                    details.value = live
                    selectedGame.value = live
                    checkSaveForGame(live)
                }
            }
        }
    }

    fun closeDetails() {
        detailsObserver?.cancel()
        detailsObserver = null
        selection = selection.close()
        details.value = null
        launchMode.value = KairoLaunch.NORMAL
    }

    internal fun playFromSheet(id: Int, play: (Game, KairoLaunch) -> Unit) {
        val game = details.value ?: return
        if (game.id != id || !selection.canPlay(id)) return
        val mode = launchMode.value
        closeDetails()
        play(game, mode)
    }

    fun supportsAchievements(game: Game): Boolean =
        runCatching { RetroAchievementsConsoleMap.isSupported(GameSystem.findById(game.systemId).id) }
            .getOrDefault(false)

    companion object {
        private const val PAGE_SIZE = 36
        private const val PREF_SORT_ORDER = "retrodeck_universal_sort_order"
    }
}
