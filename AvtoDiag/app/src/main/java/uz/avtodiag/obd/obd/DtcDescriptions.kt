package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/**
 * Keng tarqalgan xato kodlari tavsiflari (o'zbek / rus / ingliz).
 * Ro'yxatda bo'lmagan kodlar uchun [categoryRes] umumiy toifani beradi.
 */
object DtcDescriptions {

    private data class D(val uz: String, val ru: String, val en: String)

    private val MAP: Map<String, D> = mapOf(
        "P0010" to D("Kiritish taqsimlash vali (A) faza regulyatori — elektr zanjiri", "Регулятор фаз впускного распредвала (A) — цепь", "Intake (A) camshaft position actuator circuit (bank 1)"),
        "P0011" to D("Kiritish taqsimlash vali (A) — faza juda erta / tizim ishlashi", "Впускной распредвал (A) — фаза слишком ранняя / производительность", "Intake (A) camshaft timing over-advanced or system performance"),
        "P0012" to D("Kiritish taqsimlash vali (A) — faza juda kech", "Впускной распредвал (A) — фаза слишком поздняя", "Intake (A) camshaft timing over-retarded"),
        "P0013" to D("Chiqarish taqsimlash vali (B) faza regulyatori — elektr zanjiri", "Регулятор фаз выпускного распредвала (B) — цепь", "Exhaust (B) camshaft position actuator circuit (bank 1)"),
        "P0014" to D("Chiqarish taqsimlash vali (B) — faza juda erta / tizim ishlashi", "Выпускной распредвал (B) — фаза слишком ранняя / производительность", "Exhaust (B) camshaft timing over-advanced or system performance"),
        "P0015" to D("Chiqarish taqsimlash vali (B) — faza juda kech", "Выпускной распредвал (B) — фаза слишком поздняя", "Exhaust (B) camshaft timing over-retarded"),
        "P0016" to D("Tirsakli val va kiritish taqsimlash vali (A) holati mos emas", "Несоответствие положений коленвала и впускного распредвала (A)", "Crankshaft/camshaft position correlation (sensor A)"),
        "P0017" to D("Tirsakli val va chiqarish taqsimlash vali (B) holati mos emas", "Несоответствие положений коленвала и выпускного распредвала (B)", "Crankshaft/camshaft position correlation (sensor B)"),
        "P0030" to D("Kislorod datchigi isitgichi (1-qator, 1-datchik) — elektr zanjiri", "Нагреватель датчика кислорода (банк 1, датчик 1) — цепь", "HO2S heater control circuit (bank 1, sensor 1)"),
        "P0031" to D("Kislorod datchigi isitgichi (1-qator, 1-datchik) — past kuchlanish", "Нагреватель датчика кислорода (банк 1, датчик 1) — низкий уровень", "HO2S heater control circuit low (bank 1, sensor 1)"),
        "P0032" to D("Kislorod datchigi isitgichi (1-qator, 1-datchik) — yuqori kuchlanish", "Нагреватель датчика кислорода (банк 1, датчик 1) — высокий уровень", "HO2S heater control circuit high (bank 1, sensor 1)"),
        "P0037" to D("Kislorod datchigi isitgichi (1-qator, 2-datchik) — past kuchlanish", "Нагреватель датчика кислорода (банк 1, датчик 2) — низкий уровень", "HO2S heater control circuit low (bank 1, sensor 2)"),
        "P0038" to D("Kislorod datchigi isitgichi (1-qator, 2-datchik) — yuqori kuchlanish", "Нагреватель датчика кислорода (банк 1, датчик 2) — высокий уровень", "HO2S heater control circuit high (bank 1, sensor 2)"),
        "P0036" to D("Kislorod datchigi isitgichi (1-qator, 2-datchik) — elektr zanjiri", "Нагреватель датчика кислорода (банк 1, датчик 2) — цепь", "HO2S heater control circuit (bank 1, sensor 2)"),
        "P0101" to D("Havo sarfi datchigi (MAF) — diapazon/ishlash", "Датчик массового расхода воздуха (ДМРВ) — диапазон", "MAF sensor range/performance"),
        "P0102" to D("Havo sarfi datchigi (MAF) — past signal", "ДМРВ — низкий сигнал", "MAF sensor circuit low"),
        "P0103" to D("Havo sarfi datchigi (MAF) — yuqori signal", "ДМРВ — высокий сигнал", "MAF sensor circuit high"),
        "P0105" to D("Kollektor bosimi datchigi (MAP) — elektr zanjiri", "ДАД — цепь", "MAP sensor circuit"),
        "P0106" to D("Kollektor bosimi datchigi (MAP) — diapazon/ishlash", "Датчик абсолютного давления (ДАД) — диапазон", "MAP sensor range/performance"),
        "P0107" to D("Kollektor bosimi datchigi (MAP) — past signal", "ДАД — низкий сигнал", "MAP sensor circuit low"),
        "P0108" to D("Kollektor bosimi datchigi (MAP) — yuqori signal", "ДАД — высокий сигнал", "MAP sensor circuit high"),
        "P0110" to D("Kiruvchi havo harorati datchigi — elektr zanjiri", "Датчик температуры воздуха — цепь", "Intake air temperature sensor circuit"),
        "P0112" to D("Kiruvchi havo harorati datchigi — past signal", "Датчик температуры воздуха — низкий сигнал", "Intake air temperature sensor circuit low"),
        "P0113" to D("Kiruvchi havo harorati datchigi — yuqori signal", "Датчик температуры воздуха — высокий сигнал", "Intake air temperature sensor circuit high"),
        "P0115" to D("Sovutish suyuqligi harorati datchigi — elektr zanjiri", "Датчик температуры ОЖ — цепь", "Engine coolant temperature sensor circuit"),
        "P0116" to D("Sovutish suyuqligi harorati datchigi — diapazon/ishlash", "Датчик температуры ОЖ — диапазон", "Engine coolant temperature sensor range/performance"),
        "P0117" to D("Sovutish suyuqligi harorati datchigi — past signal", "Датчик температуры ОЖ — низкий сигнал", "Engine coolant temperature sensor circuit low"),
        "P0118" to D("Sovutish suyuqligi harorati datchigi — yuqori signal", "Датчик температуры ОЖ — высокий сигнал", "Engine coolant temperature sensor circuit high"),
        "P0120" to D("Drossel holati datchigi (A) — elektr zanjiri", "Датчик положения дросселя (A) — цепь", "Throttle position sensor A circuit"),
        "P0121" to D("Drossel holati datchigi (A) — diapazon/ishlash", "Датчик положения дросселя (A) — диапазон", "Throttle position sensor A range/performance"),
        "P0122" to D("Drossel holati datchigi (A) — past signal", "Датчик положения дросселя (A) — низкий сигнал", "Throttle position sensor A circuit low"),
        "P0123" to D("Drossel holati datchigi (A) — yuqori signal", "Датчик положения дросселя (A) — высокий сигнал", "Throttle position sensor A circuit high"),
        "P0125" to D("Dvigatel yopiq sikl rejimiga o'tadigan haroratgacha qizimayapti", "Температура ОЖ недостаточна для перехода в замкнутый цикл", "Insufficient coolant temperature for closed-loop fuel control"),
        "P0128" to D("Termostat — sovutish suyuqligi harorati past (termostat ochiq qolgan)", "Термостат — температура ОЖ ниже нормы", "Coolant thermostat — temperature below regulating"),
        "P0130" to D("Kislorod datchigi (1-qator, 1-datchik) — elektr zanjiri", "Датчик кислорода (банк 1, датчик 1) — цепь", "O2 sensor circuit (bank 1, sensor 1)"),
        "P0131" to D("Kislorod datchigi (1-qator, 1-datchik) — past kuchlanish", "Датчик кислорода (банк 1, датчик 1) — низкое напряжение", "O2 sensor circuit low voltage (bank 1, sensor 1)"),
        "P0132" to D("Kislorod datchigi (1-qator, 1-datchik) — yuqori kuchlanish", "Датчик кислорода (банк 1, датчик 1) — высокое напряжение", "O2 sensor circuit high voltage (bank 1, sensor 1)"),
        "P0133" to D("Kislorod datchigi (1-qator, 1-datchik) — sekin javob", "Датчик кислорода (банк 1, датчик 1) — медленный отклик", "O2 sensor slow response (bank 1, sensor 1)"),
        "P0134" to D("Kislorod datchigi (1-qator, 1-datchik) — signal o'zgarmayapti", "Датчик кислорода (банк 1, датчик 1) — нет активности", "O2 sensor no activity detected (bank 1, sensor 1)"),
        "P0135" to D("Kislorod datchigi isitgichi (1-qator, 1-datchik) — elektr zanjiri", "Нагреватель датчика кислорода (банк 1, датчик 1) — цепь", "O2 sensor heater circuit (bank 1, sensor 1)"),
        "P0136" to D("Kislorod datchigi (1-qator, 2-datchik) — elektr zanjiri", "Датчик кислорода (банк 1, датчик 2) — цепь", "O2 sensor circuit (bank 1, sensor 2)"),
        "P0137" to D("Kislorod datchigi (1-qator, 2-datchik) — past kuchlanish", "Датчик кислорода (банк 1, датчик 2) — низкое напряжение", "O2 sensor circuit low voltage (bank 1, sensor 2)"),
        "P0138" to D("Kislorod datchigi (1-qator, 2-datchik) — yuqori kuchlanish", "Датчик кислорода (банк 1, датчик 2) — высокое напряжение", "O2 sensor circuit high voltage (bank 1, sensor 2)"),
        "P0140" to D("Kislorod datchigi (1-qator, 2-datchik) — signal o'zgarmayapti", "Датчик кислорода (банк 1, датчик 2) — нет активности", "O2 sensor no activity detected (bank 1, sensor 2)"),
        "P0141" to D("Kislorod datchigi isitgichi (1-qator, 2-datchik) — elektr zanjiri", "Нагреватель датчика кислорода (банк 1, датчик 2) — цепь", "O2 sensor heater circuit (bank 1, sensor 2)"),
        "P0171" to D("Yoqilg'i aralashmasi juda suyuq (1-qator) — ortiqcha havo so'rilayotgan bo'lishi mumkin", "Слишком бедная смесь (банк 1) — подсос воздуха?", "System too lean (bank 1)"),
        "P0172" to D("Yoqilg'i aralashmasi juda quyuq (1-qator)", "Слишком богатая смесь (банк 1)", "System too rich (bank 1)"),
        "P0201" to D("1-silindr forsunkasi — elektr zanjiri", "Форсунка цилиндра 1 — цепь", "Injector circuit — cylinder 1"),
        "P0202" to D("2-silindr forsunkasi — elektr zanjiri", "Форсунка цилиндра 2 — цепь", "Injector circuit — cylinder 2"),
        "P0203" to D("3-silindr forsunkasi — elektr zanjiri", "Форсунка цилиндра 3 — цепь", "Injector circuit — cylinder 3"),
        "P0204" to D("4-silindr forsunkasi — elektr zanjiri", "Форсунка цилиндра 4 — цепь", "Injector circuit — cylinder 4"),
        "P0217" to D("Dvigatel qizib ketgan (sovutish suyuqligi harorati haddan yuqori)", "Перегрев двигателя (температура ОЖ выше допустимой)", "Engine coolant over-temperature condition"),
        "P0230" to D("Benzin nasosi boshqaruv zanjiri", "Цепь управления бензонасосом", "Fuel pump primary circuit"),
        "P0300" to D("Bir nechta silindrda tasodifiy yonish uzilishi (propusk)", "Случайные/множественные пропуски зажигания", "Random/multiple cylinder misfire detected"),
        "P0301" to D("1-silindrda yonish uzilishi (propusk)", "Пропуски зажигания в цилиндре 1", "Cylinder 1 misfire detected"),
        "P0302" to D("2-silindrda yonish uzilishi (propusk)", "Пропуски зажигания в цилиндре 2", "Cylinder 2 misfire detected"),
        "P0303" to D("3-silindrda yonish uzilishi (propusk)", "Пропуски зажигания в цилиндре 3", "Cylinder 3 misfire detected"),
        "P0304" to D("4-silindrda yonish uzilishi (propusk)", "Пропуски зажигания в цилиндре 4", "Cylinder 4 misfire detected"),
        "P0325" to D("Detonatsiya datchigi — elektr zanjiri", "Датчик детонации — цепь", "Knock sensor circuit"),
        "P0327" to D("Detonatsiya datchigi — past signal", "Датчик детонации — низкий сигнал", "Knock sensor circuit low"),
        "P0328" to D("Detonatsiya datchigi — yuqori signal", "Датчик детонации — высокий сигнал", "Knock sensor circuit high"),
        "P0335" to D("Tirsakli val holati datchigi — elektr zanjiri", "Датчик положения коленвала — цепь", "Crankshaft position sensor circuit"),
        "P0336" to D("Tirsakli val holati datchigi — signal noto'g'ri (diapazon/ishlash)", "Датчик положения коленвала — диапазон/производительность", "Crankshaft position sensor range/performance"),
        "P0340" to D("Taqsimlash vali holati datchigi — elektr zanjiri", "Датчик положения распредвала — цепь", "Camshaft position sensor circuit"),
        "P0341" to D("Taqsimlash vali holati datchigi — signal noto'g'ri (diapazon/ishlash)", "Датчик положения распредвала — диапазон/производительность", "Camshaft position sensor range/performance"),
        "P0342" to D("Taqsimlash vali holati datchigi — past signal", "Датчик положения распредвала — низкий сигнал", "Camshaft position sensor circuit low"),
        "P0343" to D("Taqsimlash vali holati datchigi — yuqori signal", "Датчик положения распредвала — высокий сигнал", "Camshaft position sensor circuit high"),
        "P0351" to D("O't oldirish g'altagi A — elektr zanjiri", "Катушка зажигания A — цепь", "Ignition coil A primary/secondary circuit"),
        "P0352" to D("O't oldirish g'altagi B — elektr zanjiri", "Катушка зажигания B — цепь", "Ignition coil B primary/secondary circuit"),
        "P0400" to D("Ishlatilgan gazlar resirkulyatsiyasi (EGR) — oqim", "Рециркуляция ОГ (EGR) — поток", "EGR flow malfunction"),
        "P0420" to D("Katalizator samaradorligi past (1-qator)", "Эффективность катализатора ниже порога (банк 1)", "Catalyst efficiency below threshold (bank 1)"),
        "P0441" to D("Bug'lanish tizimi (EVAP) — noto'g'ri tozalash oqimi", "Система улавливания паров (EVAP) — неверный поток продувки", "EVAP incorrect purge flow"),
        "P0443" to D("Adsorber klapani (EVAP) — elektr zanjiri", "Клапан продувки адсорбера — цепь", "EVAP purge control valve circuit"),
        "P0442" to D("Benzin bug'lari tizimida kichik oqish", "EVAP — небольшая утечка", "EVAP system small leak detected"),
        "P0455" to D("Benzin bug'lari tizimida katta oqish (ko'pincha bak qopqog'i)", "EVAP — большая утечка (часто крышка бака)", "EVAP system large leak detected"),
        "P0456" to D("Benzin bug'lari tizimida juda kichik oqish", "EVAP — очень малая утечка", "EVAP system very small leak detected"),
        "P0458" to D("Adsorber klapani — past signal (zanjir)", "Клапан продувки адсорбера — низкий уровень", "EVAP purge valve circuit low"),
        "P0459" to D("Adsorber klapani — yuqori signal (zanjir)", "Клапан продувки адсорбера — высокий уровень", "EVAP purge valve circuit high"),
        "P0461" to D("Bakdagi yoqilg'i sathi datchigi — diapazon/ishlash", "Датчик уровня топлива — диапазон", "Fuel level sensor A range/performance"),
        "P0462" to D("Bakdagi yoqilg'i sathi datchigi — past signal", "Датчик уровня топлива — низкий сигнал", "Fuel level sensor A circuit low"),
        "P0463" to D("Bakdagi yoqilg'i sathi datchigi — yuqori signal", "Датчик уровня топлива — высокий сигнал", "Fuel level sensor A circuit high"),
        "P0480" to D("Radiator ventilyatori (1) — boshqaruv zanjiri", "Вентилятор радиатора (1) — цепь управления", "Fan 1 control circuit"),
        "P0496" to D("Benzin bug'lari tizimi — tozalash oqimi haddan ko'p (adsorber klapani ochiq qolgan bo'lishi mumkin)", "EVAP — повышенный поток продувки (клапан адсорбера мог заклинить открытым)", "EVAP system high purge flow"),
        "P0500" to D("Avtomobil tezligi datchigi — nosozlik", "Датчик скорости автомобиля — неисправность", "Vehicle speed sensor malfunction"),
        "P0502" to D("Avtomobil tezligi datchigi — past signal", "Датчик скорости автомобиля — низкий сигнал", "Vehicle speed sensor circuit low"),
        "P0503" to D("Avtomobil tezligi datchigi — signal uzilib-uzilib / noto'g'ri", "Датчик скорости автомобиля — прерывистый/неверный сигнал", "Vehicle speed sensor intermittent/erratic/high"),
        "P0505" to D("Salt ishlash (XX) tizimida nosozlik", "Система холостого хода — неисправность", "Idle air control system malfunction"),
        "P0506" to D("Salt ishlashdagi aylanishlar me'yordan past", "Обороты ХХ ниже нормы", "Idle control — RPM lower than expected"),
        "P0507" to D("Salt ishlashdagi aylanishlar me'yordan yuqori", "Обороты ХХ выше нормы", "Idle control — RPM higher than expected"),
        "P0532" to D("Konditsioner bosimi datchigi — past signal", "Датчик давления кондиционера — низкий сигнал", "A/C refrigerant pressure sensor circuit low"),
        "P0533" to D("Konditsioner bosimi datchigi — yuqori signal", "Датчик давления кондиционера — высокий сигнал", "A/C refrigerant pressure sensor circuit high"),
        "P0562" to D("Tizim kuchlanishi past (akkumulyator/generator)", "Низкое напряжение бортсети", "System voltage low"),
        "P0563" to D("Tizim kuchlanishi yuqori", "Высокое напряжение бортсети", "System voltage high"),
        "P0601" to D("Dvigatel bloki (ECM) — xotira nazorat summasi xatosi", "ЭБУ — ошибка контрольной суммы памяти", "Internal control module memory checksum error"),
        "P0602" to D("Blok dasturlash xatosi (dasturlanmagan yoki proshivka noto'g'ri)", "Ошибка программирования блока", "Control module programming error"),
        "P0603" to D("Blok doimiy xotirasi (KAM) xatosi — ko'pincha akkumulyator uzilgandan keyin", "Ошибка памяти KAM блока — часто после отключения АКБ", "Internal control module keep-alive memory (KAM) error"),
        "P0606" to D("Blok protsessori nosozligi", "Неисправность процессора блока", "Control module processor fault"),
        "P0630" to D("Dvigatel blokiga VIN yozilmagan yoki mos emas", "VIN не записан в ЭБУ или не совпадает", "VIN not programmed or mismatch — ECM/PCM"),
        "P0641" to D("Datchiklar tayanch kuchlanishi (A, 5 V) — zanjir", "Опорное напряжение датчиков (A, 5 В) — цепь", "Sensor reference voltage A circuit"),
        "P0651" to D("Datchiklar tayanch kuchlanishi (B, 5 V) — zanjir", "Опорное напряжение датчиков (B, 5 В) — цепь", "Sensor reference voltage B circuit"),
        "P0685" to D("Dvigatel bloki ta'minot relesi — boshqaruv zanjiri", "Реле питания ЭБУ — цепь управления", "ECM/PCM power relay control circuit"),
        "P0700" to D("Uzatmalar qutisi (korobka) boshqaruv tizimida nosozlik — TCM blokida xato bor", "Неисправность системы управления АКПП", "Transmission control system malfunction"),
        "P0705" to D("Uzatmalar qutisi selektori holati datchigi — elektr zanjiri", "Датчик положения селектора АКПП — цепь", "Transmission range sensor circuit"),
        "P0715" to D("Uzatmalar qutisi kirish vali tezligi datchigi — elektr zanjiri", "Датчик скорости входного вала АКПП — цепь", "Input/turbine speed sensor circuit"),
        "P0741" to D("Gidrotransformator blokirovka mufta — ishlash", "Муфта блокировки гидротрансформатора — неисправность", "Torque converter clutch circuit performance"),
        "P2101" to D("Elektron drossel yuritmasi — diapazon/ishlash", "Привод электронного дросселя — диапазон", "Throttle actuator control motor range/performance"),
        "P2100" to D("Elektron drossel yuritmasi — elektr zanjiri", "Привод электронного дросселя — цепь", "Throttle actuator control motor circuit"),
        "P2119" to D("Elektron drossel korpusi — zaslonka buyruqqa mos harakatlanmayapti", "Корпус электронного дросселя — диапазон/производительность", "Throttle actuator control throttle body range/performance"),
        "P2122" to D("Gaz pedali holati datchigi (D) — past signal", "Датчик положения педали (D) — низкий сигнал", "Accelerator pedal position sensor D circuit low"),
        "P2123" to D("Gaz pedali holati datchigi (D) — yuqori signal", "Датчик положения педали (D) — высокий сигнал", "Accelerator pedal position sensor D circuit high"),
        "P2127" to D("Gaz pedali holati datchigi (E) — past signal", "Датчик положения педали (E) — низкий сигнал", "Accelerator pedal position sensor E circuit low"),
        "P2128" to D("Gaz pedali holati datchigi (E) — yuqori signal", "Датчик положения педали (E) — высокий сигнал", "Accelerator pedal position sensor E circuit high"),
        "P2135" to D("Drossel/pedal datchiklari mos emas (A/B)", "Несоответствие датчиков дросселя/педали (A/B)", "Throttle/pedal position sensor A/B correlation"),
        "P2138" to D("Gaz pedali datchiklari (D/E) bir-biriga mos emas", "Несоответствие датчиков педали (D/E)", "Accelerator pedal position sensor D/E correlation"),
        "P2176" to D("Elektron drossel — salt yurish holati o'rgatilmagan (adaptatsiya kerak)", "Электронный дроссель — положение ХХ не обучено (нужна адаптация)", "Throttle actuator control — idle position not learned"),
        "P2177" to D("Aralashma suyuq — salt yurishdan tashqari rejimda (1-qator)", "Слишком бедная смесь вне холостого хода (банк 1)", "System too lean off idle (bank 1)"),
        "P2178" to D("Aralashma boy — salt yurishdan tashqari rejimda (1-qator)", "Слишком богатая смесь вне холостого хода (банк 1)", "System too rich off idle (bank 1)"),
        "P2187" to D("Aralashma suyuq — salt yurishda (1-qator)", "Слишком бедная смесь на холостом ходу (банк 1)", "System too lean at idle (bank 1)"),
        "P2188" to D("Aralashma boy — salt yurishda (1-qator)", "Слишком богатая смесь на холостом ходу (банк 1)", "System too rich at idle (bank 1)"),
        "C0035" to D("Old chap g'ildirak tezligi datchigi — elektr zanjiri", "Датчик скорости переднего левого колеса — цепь", "Left front wheel speed sensor circuit"),
        "C0040" to D("Old o'ng g'ildirak tezligi datchigi — elektr zanjiri", "Датчик скорости переднего правого колеса — цепь", "Right front wheel speed sensor circuit"),
        "C0045" to D("Orqa chap g'ildirak tezligi datchigi — elektr zanjiri", "Датчик скорости заднего левого колеса — цепь", "Left rear wheel speed sensor circuit"),
        "C0050" to D("Orqa o'ng g'ildirak tezligi datchigi — elektr zanjiri", "Датчик скорости заднего правого колеса — цепь", "Right rear wheel speed sensor circuit"),
        "C0036" to D("Old chap g'ildirak tezligi datchigi — signal noto'g'ri (diapazon/ishlash)", "Датчик скорости переднего левого колеса — диапазон", "Left front wheel speed sensor range/performance"),
        "C0041" to D("Old o'ng g'ildirak tezligi datchigi — signal noto'g'ri (diapazon/ishlash)", "Датчик скорости переднего правого колеса — диапазон", "Right front wheel speed sensor range/performance"),
        "C0046" to D("Orqa chap g'ildirak tezligi datchigi — signal noto'g'ri (diapazon/ishlash)", "Датчик скорости заднего левого колеса — диапазон", "Left rear wheel speed sensor range/performance"),
        "C0051" to D("Orqa o'ng g'ildirak tezligi datchigi — signal noto'g'ri (diapazon/ishlash)", "Датчик скорости заднего правого колеса — диапазон", "Right rear wheel speed sensor range/performance"),
        "C0110" to D("ABS nasos dvigateli — elektr zanjiri", "Двигатель насоса ABS — цепь", "ABS pump motor circuit"),
        "C0131" to D("ABS bosim datchigi — elektr zanjiri", "Датчик давления ABS — цепь", "ABS pressure sensor circuit"),
        "C0161" to D("ABS tormoz chirog'i kaliti — elektr zanjiri", "Выключатель стоп-сигнала (ABS) — цепь", "ABS/TCS brake switch circuit"),
        "C0242" to D("Dvigatel bloki tormozlash nazoratini (TCS) so'rovini rad etdi", "ЭБУ двигателя отклонил запрос TCS", "PCM indicated TCS malfunction"),
        "B0001" to D("Haydovchi old havo yostig'i (1-bosqich) — ishga tushirish zanjiri", "Фронтальная подушка водителя (ступень 1) — цепь срабатывания", "Driver frontal stage 1 deployment control"),
        "B0051" to D("Ishga tushgan havo yostig'i qayd etilgan (avariya)", "Зафиксировано срабатывание подушки (авария)", "Deployment commanded (crash recorded)"),
        "B1000" to D("Blok ichki nosozligi (ECU)", "Внутренняя неисправность блока", "ECU internal malfunction"),
        "B1325" to D("Blok ta'minot kuchlanishi past", "Низкое напряжение питания блока", "Device power — voltage low"),
        "U0001" to D("Yuqori tezlikli CAN shinasi — aloqa", "Высокоскоростная шина CAN — связь", "High speed CAN communication bus"),
        "U0073" to D("Boshqaruv shinasi o'chiq (Bus Off)", "Шина управления отключена (Bus Off)", "Control module communication bus off"),
        "U0100" to D("Dvigatel bloki (ECM) bilan aloqa yo'q", "Потеряна связь с ЭБУ двигателя", "Lost communication with ECM/PCM"),
        "U0101" to D("Uzatmalar qutisi bloki (TCM) bilan aloqa yo'q", "Потеряна связь с блоком АКПП", "Lost communication with TCM"),
        "U0121" to D("ABS bloki bilan aloqa yo'q", "Потеряна связь с блоком ABS", "Lost communication with ABS control module"),
        "U0140" to D("Kuzov bloki (BCM) bilan aloqa yo'q", "Потеряна связь с блоком кузова (BCM)", "Lost communication with body control module"),
        "U0151" to D("Havo yostiqlari bloki (SRS) bilan aloqa yo'q", "Потеряна связь с блоком SRS", "Lost communication with restraints control module"),
        "U0155" to D("Asboblar paneli (IPC) bilan aloqa yo'q", "Потеряна связь с панелью приборов", "Lost communication with instrument panel cluster"),
    )

    /** SAE J2012: B0001–B0099 — xavfsizlik tizimlari (yostiqlar, kamar taranglagichlari, datchiklar). */
    private val SRS_GENERIC = D(
        "Xavfsizlik yostiqlari (SRS) tizimi — yostiq, kamar taranglagichi yoki datchik zanjiri",
        "Система подушек безопасности (SRS) — цепь подушки, преднатяжителя или датчика",
        "Airbag (SRS) system — airbag, pretensioner or sensor circuit",
    )

    /** Kutubxonadagi barcha kodlar (alifbo tartibida). */
    val codes: List<String> by lazy { MAP.keys.sorted() }

    fun has(code: String): Boolean = code.uppercase() in MAP

    /** Tilga mos tavsif (yoki null). */
    fun describe(code: String, language: String): String? {
        val c = code.substringBefore('-').trim().uppercase()
        val d = MAP[c] ?: SRS_GENERIC.takeIf { isSrsRange(c) } ?: return null
        return when (language) {
            "ru" -> d.ru
            "en" -> d.en
            else -> uzTypography(d.uz)
        }
    }

    internal fun isSrsRange(c: String): Boolean =
        c.length == 5 && c[0] == 'B' && (c.substring(1).toIntOrNull(16) ?: 0) in 0x0001..0x0099

    /** O'zbek lotin imlosi: oʻ, gʻ (U+02BB) va tutuq belgisi ʼ (U+02BC). */
    private fun uzTypography(t: String): String = t
        .replace("o'", "oʻ").replace("O'", "Oʻ").replace("g'", "gʻ").replace("G'", "Gʻ")
        .replace("'", "ʼ")

    /** Kod tuzilishiga ko'ra umumiy toifa. */
    @StringRes
    fun categoryRes(code: String): Int {
        val c = code.uppercase()
        if (c.length < 3) return R.string.dtc_cat_unknown
        val manufacturer = c[1] == '1' || c[1] == '3'
        return when (c[0]) {
            'P' -> when {
                manufacturer -> R.string.dtc_cat_p_manufacturer
                c[2] == '0' || c[2] == '1' -> R.string.dtc_cat_p_fuel_air
                c[2] == '2' -> R.string.dtc_cat_p_injector
                c[2] == '3' -> R.string.dtc_cat_p_ignition
                c[2] == '4' -> R.string.dtc_cat_p_emission
                c[2] == '5' -> R.string.dtc_cat_p_speed_idle
                c[2] == '6' -> R.string.dtc_cat_p_computer
                c[2] in "789" -> R.string.dtc_cat_p_transmission
                else -> R.string.dtc_cat_p_generic
            }
            'C' -> R.string.dtc_cat_chassis
            'B' -> R.string.dtc_cat_body
            'U' -> R.string.dtc_cat_network
            else -> R.string.dtc_cat_unknown
        }
    }
}
