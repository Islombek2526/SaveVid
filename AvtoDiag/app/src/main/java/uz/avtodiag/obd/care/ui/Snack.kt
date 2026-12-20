package uz.avtodiag.obd.care.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** Ekran yopilgandan keyin ham ko'rinadigan qisqa xabar (masalan, "Saqlandi. Oxirgi sarf: 8,1 l/100 km"). */
object Snack {
    data class Message(val text: String, val long: Boolean = false)

    private val flow = MutableSharedFlow<Message>(extraBufferCapacity = 8)
    val messages: SharedFlow<Message> = flow

    fun show(text: String, long: Boolean = false) {
        flow.tryEmit(Message(text, long))
    }
}
