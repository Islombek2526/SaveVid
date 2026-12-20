package uz.avtodiag.obd.ui

import androidx.lifecycle.ViewModel
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.modules.ModuleScanner
import uz.avtodiag.obd.obd.ObdService
import uz.avtodiag.obd.transport.TransportException

/** Adapter bilan ishlovchi ViewModel'lar uchun umumiy baza. */
abstract class ObdViewModel(protected val connection: ConnectionManager) : ViewModel() {
    val connectionState = connection.state

    protected suspend fun <T> withObd(block: suspend (ObdService) -> T): T? {
        val s = connection.obd ?: return null
        return try {
            block(s)
        } catch (e: TransportException) {
            connection.reportLost(e)
            null
        }
    }

    /**
     * Bir necha bosqichli o'qish oxirida chaqiriladi: [session] — boshida olingan `connection.obd`.
     * false — o'rtada aloqa uzilgan (yoki qayta ulangan): natija chala, uni ko'rsatib/saqlab bo'lmaydi.
     */
    protected fun stillConnected(session: ObdService?): Boolean =
        session != null && connection.obd === session && connection.state.value is ConnectionState.Connected

    protected suspend fun <T> withModules(block: suspend (ModuleScanner) -> T): T? {
        val m = connection.modules ?: return null
        return try {
            block(m)
        } catch (e: TransportException) {
            connection.reportLost(e)
            null
        }
    }
}
