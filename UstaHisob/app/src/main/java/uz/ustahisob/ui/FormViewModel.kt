package uz.ustahisob.ui

import android.app.Application
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.ustahisob.UstaHisobApp
import uz.ustahisob.calc.CalcResult
import uz.ustahisob.data.SavedCalculation

/**
 * Hisoblagich ekranlari uchun umumiy ViewModel.
 * Kiritilgan qiymatlar SavedStateHandle'da saqlanadi — ekran burilganda yoki jarayon yopilganda yo'qolmaydi.
 */
class FormViewModel(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {

    private val repo = (app as UstaHisobApp).history
    private val values = mutableStateMapOf<String, String>()

    fun get(key: String, default: String = ""): String =
        values[key] ?: handle.get<String>(key) ?: default

    fun set(key: String, value: String) {
        values[key] = value
        handle[key] = value
    }

    fun save(type: String, result: CalcResult, onDone: () -> Unit) {
        viewModelScope.launch { repo.save(type, result); onDone() }
    }
}

class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as UstaHisobApp).history
    val items = repo.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun delete(item: SavedCalculation) { viewModelScope.launch { repo.delete(item) } }
}
