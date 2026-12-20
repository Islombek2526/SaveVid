package uz.avtodiag.obd.elm

/** ELM327 javobining tasniflangan natijasi. */
sealed interface ElmResponse {
    /** Asl matn (terminal va jurnal uchun). */
    val raw: String

    /** Ma'lumot qatorlari (bo'sh joylarsiz, katta harflarda). */
    data class Data(val lines: List<String>, override val raw: String) : ElmResponse

    /** "OK" yoki AT buyruqning matnli javobi (masalan "ELM327 v1.5", "12.4V"). */
    data class Text(val text: String, override val raw: String) : ElmResponse

    /** ECU javob bermadi — PID qo'llab-quvvatlanmaydi yoki blok yo'q. */
    data class NoData(override val raw: String) : ElmResponse

    /** Adapter avtomobil shinasi bilan aloqa o'rnata olmadi (zajiganie o'chiq?). */
    data class UnableToConnect(override val raw: String) : ElmResponse

    /** Javob kutilayotganda yangi bayt kelib, adapter to'xtatildi. */
    data class Stopped(override val raw: String) : ElmResponse

    /** "?" — adapter buyruqni tushunmadi. */
    data class Unknown(override val raw: String) : ElmResponse

    /** Shina xatolari: CAN ERROR, BUS ERROR, BUFFER FULL, ERRxx va h.k. */
    data class BusError(val kind: String, override val raw: String) : ElmResponse

    /** ">" belgisi belgilangan vaqtda kelmadi. */
    data class Timeout(override val raw: String) : ElmResponse
}

val ElmResponse.isOk: Boolean
    get() = this is ElmResponse.Data || this is ElmResponse.Text
