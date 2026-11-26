package de.dayrecall
import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView

class PrivacyActivity: Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply {
            textSize = 17f; setPadding(32,48,32,48)
            text = "DayRecall – Datenschutz\n\n" +
                "Die App speichert deine Erinnerungen in einer lokalen Datenbank. Die Uhr überträgt Texte über die Wear-OS-Datenschicht an dein Handy. DayRecall betreibt keinen eigenen Server und verwendet keine Werbung oder Analyse-SDKs. Die Android-/Wear-OS-Spracheingabe kann abhängig von deinem Gerät und deinen Einstellungen Online-Spracherkennung verwenden. Google Play-Dienste können an der Übertragung beteiligt sein.\n\n" +
                "Health Connect: DayRecall liest ausschließlich freigegebene Schlafsitzungen, um das Ende eines Hauptschlafs zu erkennen. Der Hintergrundzugriff ist optional, für automatische Erinnerungen aber erforderlich. Gespeichert werden nur der letzte relevante Zeitstempel, Datenquellen und der Benachrichtigungsstatus; keine vollständigen Schlafverläufe. Du kannst Zugriffe in Health Connect jederzeit widerrufen.\n\n" +
                "Notizen können in der App gelöscht werden. Auf der Uhr verbleibt eine lokale Kopie der letzten Notizen; sie wird nicht durch Löschungen am Handy entfernt. Alle lokalen Daten lassen sich über die Android-App-Einstellungen löschen.\n\n" +
                "Die automatische Erkennung ist eine Näherung. Hauptschlaf: mindestens drei Stunden. Kurze Nickerchen werden ignoriert. Datenübertragung und Android-Energiesparfunktionen können die Benachrichtigung verzögern.\n\nVersion 0.1.0 – Entwicklungsstand."
        }
        setContentView(ScrollView(this).apply { addView(text) })
    }
}
