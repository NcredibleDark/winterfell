# DayRecall 0.1.0

Unabhängiger Android-/Wear-OS-Prototyp im Branch dayrecall. Nicht mit main zusammenführen.

- Deutsche Spracheingabe auf Handy und Uhr, lokale SQLite-Datenbank.
- Dieselbe APK auf beiden Geräten installieren; identischer Paketname und Signatur sind für die Wear Data Layer nötig.
- OHealth in Health Connect den Schreibzugriff auf Schlaf erlauben. In DayRecall Schlafzugriff und Hintergrundzugriff sowie Benachrichtigungen erlauben.
- Schlafphasen ab 3 Stunden werden ungefähr alle 15 Minuten geprüft; Android und OHealth können die Verarbeitung deutlich verzögern.
- Offene Notizen vor dem Schlafbeginn werden nach dem Hauptschlaf gesammelt angezeigt.
- Testbenachrichtigung und manuelle Schlafprüfung sind in der Handy-App verfügbar.
- Uhr: Entwickleroptionen und Wireless Debugging aktivieren; mit adb pair und adb connect (jeweilige IP und Ports der Uhr) koppeln, dann adb install DayRecall-0.1.0.apk. Auf dem Handy die APK normal öffnen.
- Build: GitHub Actions (DayRecall APK), Artefakt DayRecall-APK enthält die Debug-APK. Alternativ JDK 17, Gradle 8.11.1, Android SDK 36 und gradle :app:assembleDebug verwenden.
- Debug-Signatur kann sich zwischen CI-Läufen ändern. Bei Signaturkonflikt ist eine Neuinstallation nötig (lokale Daten gehen dabei verloren); für spätere Updates feste Signatur einrichten.
- Kein eigener Server; die System-Spracherkennung kann online arbeiten. Notizen und Schlafdaten werden nicht im Repository gespeichert.
- Entwicklungsstand: reale Geräte und Android-Build noch nicht verifiziert.
