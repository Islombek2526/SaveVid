package uz.avtodiag.obd.care.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Vaqt oqimlari: muddatlar kun almashganda (yarim tunda) va "keyinga qoldirish" tugaganda qayta hisoblanadi. */
object Ticker {
    fun every(periodMs: Long = 60_000): Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(periodMs)
        }
    }

    val today: Flow<LocalDate> = every().map { LocalDate.now() }.distinctUntilChanged()
}
