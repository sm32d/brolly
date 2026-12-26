package uk.sume.brolly.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SearchPhase { Idle, Waiting, Loading, Complete, Failed }

data class SearchState(
    val query: String = "",
    val phase: SearchPhase = SearchPhase.Idle,
    val results: List<Place> = emptyList(),
) {
    val searching get() = phase == SearchPhase.Waiting || phase == SearchPhase.Loading

    fun savedMatches(places: List<Place>): List<Place> {
        val term = query.trim()
        if (term.isEmpty()) return emptyList()
        return places.filter { place ->
            listOf(place.name, place.region, place.country).any { it.contains(term, ignoreCase = true) }
        }
    }
}

/** Edits and keyboard submits share one request, owned by the view model. */
class PlaceSearch(
    private val scope: CoroutineScope,
    private val lookup: suspend (String) -> List<Place> = OpenMeteo::search,
) {
    private val current = MutableStateFlow(SearchState())
    val state = current.asStateFlow()
    private var request: Job? = null

    fun edit(text: String) {
        if (text == current.value.query) return
        start(text, immediate = false)
    }

    fun submit() {
        val search = current.value
        if (search.phase == SearchPhase.Waiting || search.phase == SearchPhase.Failed)
            start(search.query, immediate = true)
    }

    private fun start(text: String, immediate: Boolean) {
        request?.cancel()
        val term = text.trim()
        if (term.length < 2) {
            current.value = SearchState(text)
            return
        }
        current.value = SearchState(text, SearchPhase.Waiting)
        request = scope.launch {
            if (!immediate) delay(350)
            current.value = SearchState(text, SearchPhase.Loading)
            val found = runCatching { lookup(term) }
            if (!isActive) return@launch
            val matches = found.getOrDefault(emptyList()).distinctBy {
                Triple(it.name.lowercase(), Math.round(it.lat * 2), Math.round(it.lon * 2))
            }
            current.value = SearchState(text,
                if (found.isFailure) SearchPhase.Failed else SearchPhase.Complete, matches)
        }
    }
}
