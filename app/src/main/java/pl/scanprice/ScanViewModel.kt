package pl.scanprice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.scanprice.data.NbpClient
import pl.scanprice.model.ExchangeRate
import pl.scanprice.model.ScannedProduct
import pl.scanprice.ocr.PriceParser

class ScanViewModel(
    private val nbpClient: NbpClient = NbpClient(),
) : ViewModel() {

    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state

    private var pendingPrice: String? = null
    private var pendingHits = 0
    private var cooldownUntil = 0L
    private var lastLiveUpdate = 0L

    init {
        refreshRate()
    }

    fun refreshRate() {
        _state.update { it.copy(rate = RateState.Loading) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { nbpClient.fetchEurPln() }
                .onSuccess { rate ->
                    _state.update { it.copy(rate = RateState.Ready(rate)) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            rate = RateState.Error(
                                error.message ?: "Nie udało się pobrać kursu NBP",
                            ),
                        )
                    }
                }
        }
    }

    fun onOcrLines(lines: List<String>) {
        val now = System.currentTimeMillis()
        val current = _state.value
        if (now - lastLiveUpdate > 180) {
            lastLiveUpdate = now
            val preview = lines.take(8).joinToString(" · ")
            _state.update {
                it.copy(
                    liveText = preview,
                    ocrStatus = if (preview.isBlank()) "Szukam tekstu…" else "Widzę etykietę — szukam ceny…",
                )
            }
        }
        if (current.product != null || now < cooldownUntil) {
            return
        }

        val parsed = PriceParser.parse(lines) ?: run {
            pendingPrice = null
            pendingHits = 0
            return
        }

        val key = parsed.priceEur.toPlainString()
        if (key == pendingPrice) {
            pendingHits += 1
        } else {
            pendingPrice = key
            pendingHits = 1
        }

        if (pendingHits >= CONFIRM_FRAMES) {
            pendingPrice = null
            pendingHits = 0
            _state.update {
                it.copy(
                    product = parsed,
                    ocrStatus = "Rozpoznano cenę",
                )
            }
        }
    }

    fun dismissProduct() {
        cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS
        pendingPrice = null
        pendingHits = 0
        _state.update { it.copy(product = null, ocrStatus = "Szukam kolejnej ceny…") }
    }

    companion object {
        private const val CONFIRM_FRAMES = 1
        private const val COOLDOWN_MS = 1_200L
    }
}

data class ScanUiState(
    val rate: RateState = RateState.Loading,
    val product: ScannedProduct? = null,
    val liveText: String = "",
    val ocrStatus: String = "Szukam tekstu…",
)

sealed interface RateState {
    data object Loading : RateState
    data class Ready(val rate: ExchangeRate) : RateState
    data class Error(val message: String) : RateState
}
