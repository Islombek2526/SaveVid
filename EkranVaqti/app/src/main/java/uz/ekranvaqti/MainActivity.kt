package uz.ekranvaqti

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var permBox: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var tabs: List<TextView>
    private var tab = 0
    private var authed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = this
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        root.setOnApplyWindowInsetsListener { v, ins ->
            @Suppress("DEPRECATION")
            v.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom)
            ins
        }

        root.addView(Ui.text(c, "Ekran Vaqti", 24f, Ui.PRIMARY, true).apply {
            setPadding(Ui.dp(c, 18), Ui.dp(c, 14), Ui.dp(c, 18), Ui.dp(c, 6))
        })

        permBox = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0)
        }
        root.addView(permBox)

        val tabBar = LinearLayout(c).apply {
            setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 8))
        }
        tabs = listOf("Bugun", "Tarix", "Limitlar").mapIndexed { i, s ->
            Ui.text(c, s, 15f, Color.BLACK, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10))
                setOnClickListener { selectTab(i) }
            }.also { tabBar.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(c, 6) }) }
        }
        root.addView(tabBar)

        content = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), Ui.dp(c, 20))
        }
        root.addView(ScrollView(c).apply { addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.hasPassword(this)) {
            startActivity(Intent(this, SetupActivity::class.java))
            return
        }
        renderPerms()
        MonitorService.start(this)
        render()
    }

    override fun onStop() {
        super.onStop()
        authed = false // limitlar bo'limi har safar qayta parol so'raydi
        if (tab == 2) tab = 0
    }

    private fun selectTab(i: Int) {
        if (i == 2 && !authed) {
            Ui.askPassword(this, "Limitlarni boshqarish uchun parol") {
                authed = true; tab = 2; render()
            }
            return
        }
        tab = i
        render()
    }

    // ------------------------------------------------------------------ ruxsatlar
    private fun renderPerms() {
        permBox.removeAllViews()
        val c = this
        fun item(title: String, desc: String, action: () -> Unit) {
            val card = Ui.card(c).apply { background = Ui.round(0xFFFFF3E0.toInt(), Ui.dp(c, 12)) }
            card.addView(Ui.text(c, title, 15f, Color.BLACK, true))
            card.addView(Ui.text(c, desc, 13f, Ui.TEXT2))
            val btns = LinearLayout(c)
            btns.addView(Ui.button(c, "Ruxsat berish", Ui.ORANGE, action),
                LinearLayout.LayoutParams(-2, -2).apply { marginEnd = Ui.dp(c, 8) })
            btns.addView(Ui.button(c, "Ruxsat berilmayapti?", Ui.RED) { restrictedHelp() })
            card.addView(btns, LinearLayout.LayoutParams(-2, -2).apply { topMargin = Ui.dp(c, 6) })
            permBox.addView(card)
        }
        if (!Ui.hasUsageAccess(c)) item("1. Foydalanish ma'lumotlariga ruxsat",
            "Qaysi ilova qancha ishlatilganini bilish uchun. Ro'yxatdan \"Ekran Vaqti\"ni toping va yoqing.") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        if (!Ui.hasOverlay(c)) item("2. Boshqa ilovalar ustida ko'rsatish",
            "Limit tugaganda ilovani qulf oynasi bilan yopish uchun.") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) item("3. Batareya cheklovini o'chirish",
            "Tizim kuzatuv servisini to'xtatib qo'ymasligi uchun.") {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    /** Android 13+ "Cheklangan sozlama" (Restricted setting) bo'yicha yo'riqnoma. */
    private fun restrictedHelp() {
        AlertDialog.Builder(this)
            .setTitle("Ruxsat berilmayaptimi?")
            .setMessage(
                "Android 13 va undan yuqorida fayldan o'rnatilgan ilovalarga bu ruxsatlar " +
                "\"Cheklangan sozlama\" sifatida bloklanadi. Quyidagicha oching:\n\n" +
                "1. Avval \"Ruxsat berish\"ni bosib, Ekran Vaqti'ni bir marta yoqishga urinib ko'ring " +
                "(xabar chiqadi — bu kerak).\n" +
                "2. Pastdagi \"Ilova sozlamalarini ochish\" tugmasini bosing.\n" +
                "3. Yuqori o'ng burchakdagi ⋮ (uch nuqta) menyusini bosing.\n" +
                "4. \"Cheklangan sozlamalarga ruxsat berish\" (Allow restricted settings) ni tanlang va " +
                "ekran qulfi kodini kiriting.\n" +
                "5. Ekran Vaqti'ga qaytib, \"Ruxsat berish\"ni yana bosing — endi yoqiladi.\n\n" +
                "Xiaomi/Redmi/POCO: Ilova sozlamalari → \"Boshqa ruxsatlar\" bo'limida ham " +
                "\"Qalqib chiquvchi oynalar\" va \"Fonda ishlash\" ni yoqing.\n" +
                "Uch nuqta menyusi ko'rinmasa, 1-qadamni qayta bajaring."
            )
            .setPositiveButton("Ilova sozlamalarini ochish") { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            .setNegativeButton("Yopish", null)
            .show()
    }

    // ------------------------------------------------------------------ chizish
    private fun render() {
        tabs.forEachIndexed { i, t ->
            val sel = i == tab
            t.setTextColor(if (sel) Color.WHITE else Ui.PRIMARY)
            t.background = Ui.round(if (sel) Ui.PRIMARY else Color.WHITE, Ui.dp(this, 10))
        }
        content.removeAllViews()
        when (tab) {
            0 -> renderToday()
            1 -> renderHistory()
            2 -> renderLimits()
        }
    }

    private fun todayUsage(): Map<String, Long> {
        if (!Ui.hasUsageAccess(this)) return emptyMap()
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val t = DayTracker(DayTracker.todayStart(now))
        t.update(usm, now)
        val snap = t.snapshot(now)
        try { Db(this).save(t.day, snap) } catch (_: Exception) {}
        return snap.filterKeys { it != packageName }.filterValues { it >= 1000 }
    }

    private fun appRow(pkg: String, sub: String, right: String? = null): LinearLayout {
        val c = this
        val row = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ImageView(c).apply { setImageDrawable(Ui.icon(c, pkg)) },
            LinearLayout.LayoutParams(Ui.dp(c, 38), Ui.dp(c, 38)).apply { marginEnd = Ui.dp(c, 12) })
        val texts = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(Ui.text(c, Ui.label(c, pkg), 15f, Color.BLACK, true).apply { maxLines = 1 })
        texts.addView(Ui.text(c, sub, 13f, Ui.TEXT2))
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (right != null) row.addView(Ui.text(c, right, 14f, Ui.PRIMARY, true))
        return row
    }

    private fun renderToday() {
        val c = this
        val usage = todayUsage().entries.sortedByDescending { it.value }
        val total = usage.sumOf { it.value }

        val head = Ui.card(c)
        head.addView(Ui.text(c, "Bugungi ekran vaqti", 14f, Ui.TEXT2))
        head.addView(Ui.text(c, Ui.fmt(total), 32f, Ui.PRIMARY, true))
        head.addView(Ui.text(c, SimpleDateFormat("d MMMM yyyy", Locale("uz")).format(System.currentTimeMillis()), 13f, Ui.TEXT2))
        content.addView(head)

        if (usage.isEmpty()) {
            content.addView(Ui.text(c, "Hozircha ma'lumot yo'q.", 15f, Ui.TEXT2).apply { setPadding(8, 20, 8, 20) })
            return
        }
        val max = usage.first().value.toFloat()
        content.addView(Ui.header(c, "ILOVALAR"))
        val now = System.currentTimeMillis()
        for ((pkg, ms) in usage) {
            val card = Ui.card(c)
            val limit = Prefs.limit(c, pkg)
            val sub: String
            val frac: Float
            val color: Int
            if (limit > 0) {
                val lm = limit * 60_000L
                val unlocked = now < Prefs.unlockUntil(c, pkg)
                sub = when {
                    ms >= lm && unlocked -> "Limit ${Ui.fmtLimit(limit)} · parol bilan ochilgan"
                    ms >= lm -> "Limit ${Ui.fmtLimit(limit)} · BLOKLANGAN 🔒"
                    else -> "Limit ${Ui.fmtLimit(limit)} · ${Ui.fmt(lm - ms)} qoldi"
                }
                frac = ms / lm.toFloat()
                color = when { frac >= 1f -> Ui.RED; frac >= 0.8f -> Ui.ORANGE; else -> Ui.GREEN }
            } else {
                sub = "Limit yo'q"
                frac = ms / max
                color = Ui.PRIMARY
            }
            card.addView(appRow(pkg, sub, Ui.fmt(ms)))
            card.addView(Ui.bar(c, frac, color))
            content.addView(card)
        }
    }

    private fun renderHistory() {
        val c = this
        val db = Db(c)
        val days = db.days()
        if (days.isEmpty()) {
            content.addView(Ui.text(c, "Hali saqlangan statistika yo'q.", 15f, Ui.TEXT2).apply { setPadding(8, 20, 8, 20) })
            return
        }
        content.addView(Ui.header(c, "HAR KUNLIK STATISTIKA (kunni bosing)"))
        val parse = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val show = SimpleDateFormat("d MMMM yyyy, EEEE", Locale("uz"))
        val maxDay = days.maxOf { it.second }.toFloat()
        for ((day, totalAll) in days) {
            val apps = db.dayApps(day).filter { it.first != packageName }
            val total = apps.sumOf { it.second }
            val card = Ui.card(c)
            val title = try { show.format(parse.parse(day)!!) } catch (_: Exception) { day }
            val top = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
            top.addView(Ui.text(c, title, 15f, Color.BLACK, true), LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(Ui.text(c, Ui.fmt(total), 15f, Ui.PRIMARY, true))
            card.addView(top)
            card.addView(Ui.bar(c, if (maxDay > 0) totalAll / maxDay else 0f, Ui.PRIMARY))
            val details = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
            card.addView(details)
            card.setOnClickListener {
                if (details.visibility == View.VISIBLE) { details.visibility = View.GONE; return@setOnClickListener }
                if (details.childCount == 0) {
                    for ((pkg, ms) in apps) {
                        details.addView(appRow(pkg, "", Ui.fmt(ms)).apply { setPadding(0, Ui.dp(c, 8), 0, 0) })
                    }
                }
                details.visibility = View.VISIBLE
            }
            content.addView(card)
        }
    }

    private fun renderLimits() {
        val c = this
        val actions = Ui.card(c)
        actions.addView(Ui.text(c, "Har bir ilova uchun kunlik limit belgilang. Limit tugashi bilan ilova avtomatik bloklanadi va faqat parol bilan ochiladi.", 13f, Ui.TEXT2))
        actions.addView(Ui.button(c, "Parolni o'zgartirish") { changePassword() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 8) })
        content.addView(actions)

        val usage = todayUsage()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchable = packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }.toMutableSet()
        launchable.addAll(Prefs.allLimits(c).keys)
        launchable.remove(packageName)
        val limits = Prefs.allLimits(c)
        val sorted = launchable.sortedWith(
            compareByDescending<String> { limits.containsKey(it) }
                .thenByDescending { usage[it] ?: 0L }
                .thenBy { Ui.label(c, it).lowercase() })

        content.addView(Ui.header(c, "ILOVALAR"))
        for (pkg in sorted) {
            val limit = limits[pkg] ?: 0
            val card = Ui.card(c)
            val sub = "Bugun: ${Ui.fmt(usage[pkg] ?: 0L)} · " +
                if (limit > 0) "Limit: ${Ui.fmtLimit(limit)}" else "Limit yo'q"
            card.addView(appRow(pkg, sub, if (limit > 0) "⏱" else "+"))
            card.setOnClickListener { chooseLimit(pkg) }
            content.addView(card)
        }
    }

    private fun chooseLimit(pkg: String) {
        val opts = listOf(
            "Limitsiz" to 0, "15 daqiqa" to 15, "30 daqiqa" to 30, "1 soat" to 60,
            "1.5 soat" to 90, "2 soat" to 120, "3 soat" to 180, "Boshqa (daqiqada)…" to -1
        )
        AlertDialog.Builder(this)
            .setTitle("${Ui.label(this, pkg)} — kunlik limit")
            .setItems(opts.map { it.first }.toTypedArray()) { _, i ->
                val m = opts[i].second
                if (m >= 0) applyLimit(pkg, m) else customLimit(pkg)
            }
            .show()
    }

    private fun customLimit(pkg: String) {
        val e = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; hint = "Daqiqa, masalan 45" }
        val box = LinearLayout(this).apply { setPadding(Ui.dp(this@MainActivity, 20), 0, Ui.dp(this@MainActivity, 20), 0); addView(e, -1, -2) }
        AlertDialog.Builder(this)
            .setTitle("Kunlik limit (daqiqa)")
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                val m = e.text.toString().toIntOrNull()
                if (m != null && m in 1..1440) applyLimit(pkg, m)
                else Toast.makeText(this, "1 dan 1440 gacha son kiriting", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }

    private fun applyLimit(pkg: String, minutes: Int) {
        Prefs.setLimit(this, pkg, minutes)
        Prefs.setUnlockUntil(this, pkg, 0)
        Toast.makeText(this,
            if (minutes > 0) "${Ui.label(this, pkg)}: ${Ui.fmtLimit(minutes)} limit qo'yildi" else "Limit olib tashlandi",
            Toast.LENGTH_SHORT).show()
        render()
    }

    private fun changePassword() {
        val c = this
        val box = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0)
        }
        val old = Ui.passwordField(c, "Eski parol")
        val p1 = Ui.passwordField(c, "Yangi parol (kamida 4 belgi)")
        val p2 = Ui.passwordField(c, "Yangi parolni takrorlang")
        box.addView(old); box.addView(p1); box.addView(p2)
        AlertDialog.Builder(c)
            .setTitle("Parolni o'zgartirish")
            .setView(box)
            .setPositiveButton("Saqlash") { _, _ ->
                val msg = when {
                    Prefs.lockoutRemaining(c) > 0 -> "Ko'p xato urinish, keyinroq urining"
                    !Prefs.checkPassword(c, old.text.toString()) -> "Eski parol noto'g'ri"
                    p1.text.length < 4 -> "Yangi parol juda qisqa"
                    p1.text.toString() != p2.text.toString() -> "Yangi parollar mos kelmadi"
                    else -> { Prefs.setPassword(c, p1.text.toString()); "Parol o'zgartirildi" }
                }
                Toast.makeText(c, msg, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }
}
