# Grădina mea – Android 0.3.1

Aplicație Android nativă dezvoltată în Kotlin, Jetpack Compose și Room. Interfața este în limba română.

## Funcționalități

- **Bază de date locală Room** – stocare locală, cu arhitectură Offline-First.
- **Administrarea grădinii** – configurarea zonelor, culturilor, rândurilor și pozițiilor de plantare.
- **Răsadniță interioară** – gestionarea semănării în tăvițe alveolare (24, 48, 72, 104, 128 alveole) sau ghivece, cu urmărirea pierderilor și transferurilor.
- **Grădinarul AI** – recomandări agronomice privind semănatul, plantarea, udarea, temperatura, lumina și tratamentele preventive.
- **Prognoză meteo** – temperaturi, precipitații, vânt și umiditate pentru localitatea selectată.
- **Irigare și protecție anti-îngheț** – evidența udărilor și avertizări meteo.
- **Calendar ortodox** – zile de repaus pentru duminici și sărbători, cu blocarea acțiunilor în aceste zile.
- **Jurnal și statistici** – observații, recolte și udări, cu statistici pe culturi și zone.
- **Inventar** – gestionarea loturilor de semințe și consumabilelor, cu alerte pentru stoc și expirare.
- **Backup și restaurare** – export și import SQLite, cu verificarea integrității bazei de date.

## Instalare și configurare

La prima pornire, aplicația nu conține zone sau plantări predefinite. Grădina se configurează de către utilizator.

1. Deschide proiectul în Android Studio.
2. Lasă Gradle să sincronizeze dependențele.
3. Configurează localitatea din secțiunea meteo.
4. Adaugă zonele și culturile dorite.
5. Rulează configurația `app` pe un dispozitiv sau emulator Android 8.0 (API 26) sau mai nou.

## Cerințe de construire

- Android Gradle Plugin 9.3.1
- Gradle 9.6.0
- Android SDK Platform 35
- JDK 17

Aplicația folosește `applicationId`: `ro.gradinamea.noua`.
