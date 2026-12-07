# AGENTS.md — Grădina mea

Acest fișier stabilește regulile de lucru pentru orice agent AI care lucrează în proiectul Android „Grădina mea”.

## 1. Reguli obligatorii de lucru

- Înainte de orice intervenție, inspectează codul existent și identifică exact fișierele și funcțiile afectate.
- Începe fiecare sarcină prin analiză. Nu modifica fișiere doar pentru că ai identificat o posibilă îmbunătățire.
- Explică pe scurt ce intenționezi să modifici și de ce. Cere aprobarea utilizatorului înainte de modificări care schimbă comportamentul aplicației, structura bazei de date, datele utilizatorului sau mai multe componente.
- Nu extinde unilateral cerința și nu modifica funcționalități fără legătură cu sarcina.
- Înainte de a modifica un fișier existent, creează o copie de siguranță cu dată/oră în nume. Nu suprascrie și nu șterge copii de siguranță.
- Preferă modificări mici, locale, reversibile. Nu reformata și nu rescrie fișiere mari fără necesitate și aprobare.
- Nu șterge date, tabele, coloane, înregistrări, istorice sau fișiere fără aprobare explicită.
- Nu modifica schema Room, versiunea bazei de date sau migrațiile fără să explici impactul și să obții aprobarea utilizatorului.
- Nu introduce chei API, parole, tokenuri sau alte secrete în cod, fișiere de configurare versionate ori jurnale.
- După modificare, inspectează diferențele și verifică exact ce s-a schimbat. Rulează verificările/compilarea relevante și raportează rezultatul real. Nu declara compilarea reușită dacă nu există rezultat confirmat.
- Dacă o comandă eșuează, oprește-te și analizează eroarea înainte de a încerca alte modificări. Nu aplica remedieri speculative.
- Nu instala pachete, pluginuri, SDK-uri sau instrumente și nu activa servicii cu plată fără aprobarea utilizatorului.

## 2. Tehnologii și structură cunoscută

- Aplicație Android nativă, scrisă în Kotlin.
- Interfață construită cu Jetpack Compose și Material 3.
- Persistență locală prin Room; aplicația este concepută offline-first.
- Coroutines și Flow sunt folosite pentru operații asincrone și fluxuri reactive.
- Namespace: `ro.gradinamea`.
- `applicationId` pentru această distribuție publică: `ro.gradinamea.noua`.
- `app/src/main/java/ro/gradinamea/MainActivity.kt` conține în prezent activitatea și o parte importantă a interfeței.
- Pachete funcționale cunoscute:
  - `data/` — entități, DAO, baza de date și backup;
  - `advisor/` — recomandări agronomice și calendare;
  - `calendar/` — calendar ortodox;
  - `location/` — configurarea locației grădinii;
  - `weather/` — servicii meteo.
- Înainte de a presupune că documentația sau structura au rămas neschimbate, verifică fișierele actuale. README-ul și configurația Gradle pot avea versiuni declarate diferit; nu le armoniza fără cerință explicită.

## 3. Reguli funcționale care trebuie păstrate

### 3.1. Stadiile culturilor

- Stadiile vizibile în aplicație sunt numai:
  - `Planificată`
  - `Semănată`
  - `Plantată`
- `Plantată` este denumirea curentă și înlocuiește denumirile vechi `Existentă` și `Înființată`.
- Valorile vechi `Existentă` și `Înființată` trebuie recunoscute de Grădinarul AI ca echivalente cu `Plantată`. Nu le prezenta ca stadii distincte în interfață.

### 3.2. Răsaduri — surse și evidență cantitativă

- Modulul Răsaduri gestionează două surse:
  1. răsaduri produse de utilizator din semințe semănate în alveole/recipiente;
  2. răsaduri achiziționate.
- Pentru răsadurile achiziționate se înregistrează cultura/soiul, data achiziției și cantitatea disponibilă. Acestea trebuie să poată fi transferate în grădină prin același flux de transfer ca răsadurile produse.
- Pentru răsadurile produse, cantitatea inițială este `Semănate`.
- Invariantă obligatorie:
  `Semănate = Transferate în grădină + Pierderi + Răsaduri disponibile`
- `Răsărite` este o informație separată despre germinare. Nu înlocuiește și nu modifică valoarea `Semănate`.
- Orice operație de transfer, pierdere sau corecție trebuie să păstreze invariantă și să valideze cantitățile înainte de salvare.

### 3.3. Calendar și zile de repaus

- Transferul/replantarea răsadurilor trebuie să respecte zilele de repaus.
- Nu se permit transferuri duminica sau în sărbătorile ortodoxe.
- În dialogul de transfer se folosește `CalendarDatePickerDialog` cu `blockRestDays=true`.
- Nu schimba această setare în `false` și nu ocoli validarea prin alt flux.
- Validarea trebuie să existe și la nivelul operației de salvare, nu doar în interfață.

### 3.4. Editarea culturilor din Hartă

- Este permisă editarea datelor descriptive ale unei culturi existente, inclusiv data semănatului, data plantării și stadiul.
- Editarea acestor date nu trebuie să modifice pozițiile geometrice, distanțele, rândurile, alocările sau celelalte date ale plantării.
- Separă clar actualizarea datelor culturii de orice operație de repoziționare.

### 3.5. Eliminarea unei plante versus ștergerea culturii

- Acțiunea `Elimină` se aplică numai plantei/poziției individuale selectate dintr-un rând.
- Celelalte plante și coordonatele lor trebuie păstrate.
- Poziția eliberată devine disponibilă pentru plantări noi.
- Cultura și istoricul ei se păstrează.
- `Șterge cultura` este o acțiune separată, cu efect permanent asupra înregistrării culturii. Nu confunda și nu combina cele două operații.

### 3.6. Geometria și distanțarea plantelor

- Respectă geometria zonelor, rândurilor, orientarea, distanțele între plante/rânduri și marginile definite.
- Nu modifica geometria altor zone sau plantări în afara cerinței aprobate.

### 3.7. Locația grădinii și serviciile dependente de locație

- Locația grădinii trebuie să poată fi configurată prin localitate și județ, astfel încât aplicația să poată fi folosită și în alte localități/județe.
- Serviciile dependente de locație trebuie să folosească locația configurată în aplicație, nu o localitate fixată în cod.
- Aceste servicii includ calendarul agricol, perioadele de semănat/plantat/recoltat, recomandările de culturi, succesiunile și informațiile meteo.

### 3.8. Grădinarul AI și catalogul

- Recomandările trebuie să țină cont de cultura și soiul relevante, precum și de locația configurată.
- Păstrează distincția dintre catalogul de plante, culturile efectiv înregistrate în grădină și pozițiile geometrice ale plantelor.
- Nu inventa date agronomice și nu transforma presupunerile în reguli ferme. Marchează explicit informațiile incerte.

## 4. Baza de date și integritatea datelor

- Baza de date este gestionată prin Room, în `data/GardenDatabase.kt`.
- Accesul la date este centralizat prin `GardenDao`.
- Respectă cheile străine, indexurile, relațiile și comportamentul de ștergere existente.
- Operațiile care modifică mai multe tabele în mod logic unitar trebuie să folosească tranzacții Room (`@Transaction`/`withTransaction`) atunci când este necesar.
- Nu schimba identificatorii existenți ai entităților și nu recrea înregistrări când este necesară o actualizare.
- Orice migrare trebuie să păstreze datele utilizatorului și să fie verificată pe schema veche și cea nouă.

## 5. Flux recomandat pentru fiecare sarcină

1. Reformulează cerința și enumeră fișierele/componentele probabil afectate.
2. Inspectează implementarea actuală și identifică regulile/invariantele implicate.
3. Prezintă planul și solicită aprobarea înainte de modificările cu impact.
4. Creează copii de siguranță ale fișierelor care urmează să fie modificate.
5. Aplică cea mai mică modificare care rezolvă cerința.
6. Inspectează modificările și caută efecte secundare asupra fluxurilor existente.
7. Rulează verificările și compilarea relevante.
8. Raportează fișierele schimbate, backupurile create, testele executate și rezultatele/limitările.

## 6. Limitele acestui fișier

Acest fișier consemnează regulile confirmate până la 1 decembrie 2026. Nu înlocuiește cerințele noi ale utilizatorului. Dacă o cerință nouă pare să intre în conflict cu o regulă existentă, oprește-te, explică exact conflictul și cere clarificare înainte de a modifica implementarea.

## 7. Administrarea zonelor grădinii

- Utilizatorul trebuie să poată adăuga, edita și șterge zonele grădinii.
- Nu elimina, dezactiva sau restricționa butonul ori funcția de ștergere a zonelor.
- Înainte de ștergerea unei zone, avertizează dacă aceasta conține culturi, rânduri, poziții sau alte date asociate.
- Prezintă clar ce date vor fi afectate și cere confirmarea utilizatorului.
- Nu șterge accidental istoricul culturilor sau alte date asociate.
- Respectă comportamentul relațiilor și cheilor străine din Room; nu modifica regulile de ștergere în cascadă fără aprobare explicită.
- Ștergerea unei zone trebuie să rămână o funcționalitate disponibilă utilizatorului.
