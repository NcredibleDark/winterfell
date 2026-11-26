package de.dayrecall

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.text.DateFormat
import java.util.Date

class MainActivity: ComponentActivity() {
    private val watch by lazy { isWatch(this) }
    private lateinit var root: LinearLayout
    private lateinit var scroller: ScrollView
    private val bg = Color.rgb(16,25,35)
    private val panel = Color.rgb(30,44,55)
    private val mint = Color.rgb(128,216,206)
    private val muted = Color.rgb(165,184,197)
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { render() }
    private val healthPermission = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { checkHealth() }
    private val voice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if(result.resultCode == RESULT_OK && !text.isNullOrBlank()) {
            save(text)
        } else if(result.resultCode == RESULT_OK) toast("Nichts verstanden. Bitte erneut versuchen.")
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(!watch) { ReminderNotifications.setup(this); WakeWorker.schedule(this) }
        render()
    }
    override fun onResume() {
        super.onResume()
        render()
        if(watch) WearSync.queue(this) else lifecycleScope.launch {
            try { WearSync.pull(this@MainActivity) } catch(e: CancellationException) { throw e } catch(_: Exception) { }
            checkHealth()
        }
    }
    private fun dp(value: Int) = (value*resources.displayMetrics.density+0.5f).toInt()
    private fun rounded(color: Int, radius: Int = 20) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun txt(value: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(this).apply { text = value; textSize = size; setTextColor(color); if(bold) setTypeface(typeface,Typeface.BOLD); setLineSpacing(dp(2).toFloat(),1f) }
    private fun line(parent: LinearLayout, view: View, top: Int = 0) { parent.addView(view,LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(top) }) }
    private fun button(value: String, main: Boolean = false, action: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; textSize = if(watch) 14f else 16f; minHeight = dp(if(watch) 44 else 52)
        setTextColor(if(main) bg else Color.WHITE); backgroundTintList = ColorStateList.valueOf(if(main) mint else panel); setOnClickListener { action() }
    }
    private fun card(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16),dp(14),dp(16),dp(14)); background = rounded(panel) }
    private fun toast(value: String) = Toast.makeText(this,value,Toast.LENGTH_SHORT).show()
    private fun date(value: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(value))
    private fun render() {
        val oldScroll = if(::scroller.isInitialized) scroller.scrollY else 0
        scroller = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(if(watch) 28 else 22),dp(if(watch) 22 else 20),dp(if(watch) 28 else 22),dp(if(watch) 24 else 24)) }
        scroller.addView(root,ViewGroup.LayoutParams(-1,-2)); setContentView(scroller)
        scroller.setOnApplyWindowInsetsListener { view, insets ->
            if(Build.VERSION.SDK_INT >= 30 && !watch) { val bars = insets.getInsets(WindowInsets.Type.systemBars()); view.setPadding(bars.left,bars.top,bars.right,bars.bottom) }
            insets
        }; scroller.requestApplyInsets()
        val title = txt("DayRecall",if(watch) 19f else 32f,mint,true); if(watch) title.gravity = Gravity.CENTER; line(root,title)
        if(watch) renderWatch() else renderPhone()
        if(oldScroll > 0) scroller.post { scroller.scrollTo(0,oldScroll) }
    }
    private fun renderWatch() {
        line(root,button("🎙 Einsprechen",true) { startVoice() },10)
        val notes = Store(this).use { it.list() }
        val pending = notes.count { it.pending }
        line(root,txt(if(pending>0) "$pending lokal gespeichert · Übertragung ausstehend" else "Notizen an Handy senden",12f,muted).apply { gravity = Gravity.CENTER },6)
        if(notes.isNotEmpty()) line(root,txt("Zuletzt: ${notes.first().text.take(100)}",12f,muted).apply { gravity = Gravity.CENTER },8)
        line(root,button("Synchronisieren") { WearSync.queue(this); toast("Übertragung eingeplant") },6)
        if(notes.any { !it.pending }) line(root,button("Lokale Kopien leeren") {
            Store(this).use { store -> store.list().filter { !it.pending }.forEach { store.delete(it.id) } }; render()
        },4)
    }
    private fun renderPhone() {
        line(root,txt("Heute festhalten. Nach dem Schlaf erinnern.",14f,muted),4)
        line(root,button("🎙  Erinnerung einsprechen",true) { startVoice() },20)
        line(root,button("+  Text eingeben") { editDialog(null) },4)
        val p = prefs(this)
        val health = card()
        line(health,txt("Automatische Aufwacherkennung",17f,Color.WHITE,true))
        line(health,txt(p.getString("status","Health Connect einrichten").orEmpty(),14f,muted),5)
        val detected = p.getLong("detectedEnd",0); if(detected>0) line(health,txt("Letztes erkanntes Schlafende: ${date(detected)}",13f,muted),5)
        val lastCheck = p.getLong("lastCheck",0); if(lastCheck>0) line(health,txt("Letzte Prüfung: ${date(lastCheck)}",12f,muted),3)
        line(health,button("Schlafzugriff einrichten") { requestHealth() },8)
        line(health,button("Jetzt prüfen") { checkHealth(true) })
        line(health,button("Schlafdatenquelle wählen") { sourceDialog() })
        if(!ReminderNotifications.allowed(this)) line(health,button("Benachrichtigungen erlauben") { requestNotifications() },6)
        line(root,health,18)
        val notes = Store(this).use { it.list() }
        val open = notes.filterNot { it.done }; val done = notes.filter { it.done }
        line(root,txt("Offen · ${open.size}",22f,Color.WHITE,true),22)
        if(open.isEmpty()) line(root,txt("Noch keine offenen Erinnerungen. Sprich einfach eine ein.",14f,muted),8)
        for(note in open) noteCard(note)
        if(done.isNotEmpty()) { line(root,txt("Erledigt · ${done.size}",20f,muted,true),20); for(note in done) noteCard(note) }
        line(root,button("Testbenachrichtigung senden") { if(ReminderNotifications.allowed(this)) { ReminderNotifications.send(this,open,test=true); toast("Test gesendet") } else requestNotifications() },18)
        line(root,button("Datenschutz & Hinweise") { startActivity(Intent(this,PrivacyActivity::class.java)) },4)
    }
    private fun noteCard(note: Note) {
        val item = card(); val check = CheckBox(this).apply { text = note.text; textSize = 16f; setTextColor(if(note.done) muted else Color.WHITE); isChecked = note.done; buttonTintList = ColorStateList.valueOf(mint); setOnCheckedChangeListener { _, checked -> Store(this@MainActivity).use { it.done(note.id,checked) }; render() } }
        line(item,check); line(item,txt(date(note.created),12f,muted),3)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("Bearbeiten") { editDialog(note) },LinearLayout.LayoutParams(0,-2,1f))
        row.addView(button("Löschen") { AlertDialog.Builder(this).setTitle("Erinnerung löschen?").setMessage(note.text).setNegativeButton("Abbrechen",null).setPositiveButton("Löschen") { _,_-> Store(this).use { it.delete(note.id) }; render() }.show() },LinearLayout.LayoutParams(0,-2,1f))
        line(item,row,4); line(root,item,8)
    }
    private fun startVoice() {
        try { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); putExtra(RecognizerIntent.EXTRA_LANGUAGE,"de-DE"); putExtra(RecognizerIntent.EXTRA_PROMPT,"Was möchtest du dir merken?"); putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1) }) }
        catch(_: Exception) { if(watch) toast("Keine Spracheingabe verfügbar") else editDialog(null) }
    }
    private fun save(text: String) { if(text.isBlank()) return; Store(this).use { it.add(text,watch) }; if(watch) WearSync.queue(this); toast(if(watch) "Lokal gespeichert" else "Erinnerung gespeichert"); render() }
    private fun editDialog(note: Note?) {
        val input = EditText(this).apply { setText(note?.text.orEmpty()); hint = "Erinnerung"; minLines=2; maxLines=8 }
        AlertDialog.Builder(this).setTitle(if(note==null) "Neue Erinnerung" else "Erinnerung bearbeiten").setView(input).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern") { _,_-> val text = input.text.toString().trim(); if(text.isNotEmpty()) { if(note==null) save(text) else { Store(this).use { it.edit(note.id,text) }; render() } } }.show()
    }
    private fun requestNotifications() {
        if(Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,packageName))
    }
    private fun requestHealth() {
        lifecycleScope.launch {
            try {
                val client = HealthAccess.client(this@MainActivity)
                if(client==null) { toast("Health Connect nicht verfügbar. Bitte Android / Health Connect aktualisieren."); return@launch }
                val required = mutableSetOf(HealthAccess.sleep)
                if(HealthAccess.backgroundAvailable(client)) required += HealthAccess.background
                val granted = client.permissionController.getGrantedPermissions()
                if(granted.containsAll(required)) { checkHealth(true); if(!ReminderNotifications.allowed(this@MainActivity)) requestNotifications() }
                else healthPermission.launch(required)
            } catch(e: CancellationException) { throw e } catch(_: Exception) { toast("Health Connect konnte nicht geöffnet werden.") }
        }
    }
    private fun checkHealth(showToast: Boolean = false) {
        if(watch) return
        lifecycleScope.launch {
            try {
                val result = WakeWorker.check(this@MainActivity,true)
                val client = HealthAccess.client(this@MainActivity)
                if(client!=null && (!HealthAccess.backgroundAvailable(client) || HealthAccess.background !in client.permissionController.getGrantedPermissions())) {
                    prefs(this@MainActivity).edit().putString("status", "$result · Hintergrundzugriff fehlt").apply()
                }
                if(showToast) toast(result)
            } catch(e: CancellationException) { throw e } catch(e: Exception) { prefs(this@MainActivity).edit().putString("status","Schlafprüfung fehlgeschlagen: ${e.javaClass.simpleName}").apply() }
            render()
        }
    }
    private fun sourceDialog() {
        val p = prefs(this); val sources = p.getString("sources", "").orEmpty().split(", ").filter { it.isNotBlank() }
        val values = listOf("")+sources; val labels = listOf("Automatisch (alle freigegebenen Quellen)")+sources
        AlertDialog.Builder(this).setTitle("Schlafdatenquelle").setSingleChoiceItems(labels.toTypedArray(),values.indexOf(p.getString("source", "").orEmpty()).coerceAtLeast(0)) { dialog, index -> p.edit().putString("source",values[index]).apply(); dialog.dismiss(); checkHealth(true) }.setNegativeButton("Abbrechen",null).show()
    }
}
