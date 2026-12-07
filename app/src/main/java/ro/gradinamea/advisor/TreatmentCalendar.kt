package ro.gradinamea.advisor

import java.time.Month

data class TreatmentEntry(
    val period: String,
    val culture: String,
    val phenophase: String,
    val targetPestOrDisease: String,
    val preventiveMeasure: String,
    val treatmentName: String,
    val activeSubstance: String,
    val dosage: String,
    val applicationConditions: String,
    val intervalsAndRestrictions: String,
    val withholdingPeriod: String,
    val verificationSource: String,
    val status: String // "Confirmat", "Neconfirmat", "Necesită verificare"
)

object TreatmentCalendar {
    val entries = listOf(
        TreatmentEntry(
            period = "Decembrie – Ianuarie",
            culture = "Pomi fructiferi & Viță-de-vie",
            phenophase = "Repaus vegetativ",
            targetPestOrDisease = "Forme hibernante (păduchi, acarieni, spori fungi)",
            preventiveMeasure = "Curățarea ramurilor uscate și a resturilor vegetale",
            treatmentName = "Tratament de spălare cu Polisulfură de calciu",
            activeSubstance = "Polisulfură de calciu",
            dosage = "200–300 ml / 10L apă (2-3%)",
            applicationConditions = "Temperaturi peste 5°C, zi uscată, fără vânt",
            intervalsAndRestrictions = "O singură aplicare în repausul vegetativ",
            withholdingPeriod = "N/A (Repaus)",
            verificationSource = "Ghid Fitosanitar MADR & ICDP Pitești",
            status = "Confirmat"
        ),
        TreatmentEntry(
            period = "Sf. Februarie – Înc. Martie",
            culture = "Pomi fructiferi & Viță-de-vie",
            phenophase = "Umflarea mugurilor (Dezmugurire)",
            targetPestOrDisease = "Ouă de afide, acarieni, păduchi țestoși",
            preventiveMeasure = "Control vizual al scoarței și curățarea crăpăturilor",
            treatmentName = "Uleiere cu ulei horticol ecologic",
            activeSubstance = "Ulei de rafinărie / Ulei vegetal parafinic (ex. Ovipron Top)",
            dosage = "150–200 ml / 10L apă (1.5-2%)",
            applicationConditions = "Temperaturi > 5°C, fără risc de îngheț în 24h",
            intervalsAndRestrictions = "Aplicare unică înainte de deschiderea mugurilor",
            withholdingPeriod = "N/A",
            verificationSource = "Etichetă oficială produs ecologic",
            status = "Confirmat"
        ),
        TreatmentEntry(
            period = "Martie",
            culture = "Pomi fructiferi & Viță-de-vie",
            phenophase = "Pornirea în vegetație",
            targetPestOrDisease = "Monilioze, Mană, Ciuruire bacteriană și micotică",
            preventiveMeasure = "Igienizarea solului sub pomi, înlăturarea mumiilor din pomi",
            treatmentName = "Tratament cu Cupru (Zeamă Bordeleză)",
            activeSubstance = "Cupru sub formă de sulfat de cupru neutralizat",
            dosage = "100g / 10L apă (1%)",
            applicationConditions = "Vreme uscată, temperaturi pozitive",
            intervalsAndRestrictions = "Interval de 14 zile între aplicări cu cupru",
            withholdingPeriod = "N/A (în vegetație timpurie)",
            verificationSource = "Norme Fitosanitare Oficiale",
            status = "Confirmat"
        ),
        TreatmentEntry(
            period = "Sf. Martie – Înc. Aprilie",
            culture = "Peri, Pruni",
            phenophase = "Buton floral / Înainte de înflorire",
            targetPestOrDisease = "Viespea prunelor și a perilor (Hoplocampa)",
            preventiveMeasure = "Montare capcane adezive albe (câte 2-3 per pom)",
            treatmentName = "Monitorizare și captură mecanică",
            activeSubstance = "Capcane fizice adezive de culoare albă",
            dosage = "Conform instrucțiunilor producătorului (2-3 capcane/pom)",
            applicationConditions = "Montate înainte de zborul adulților",
            intervalsAndRestrictions = "Fără restricții, nepoluant",
            withholdingPeriod = "0 zile",
            verificationSource = "Practică Horticolă Ecologică",
            status = "Confirmat"
        ),
        TreatmentEntry(
            period = "Aprilie – Mai",
            culture = "Pomi fructiferi & Legume",
            phenophase = "Creșterea lăstarilor / După căderea petalelor",
            targetPestOrDisease = "Făinare, Monilioză, Ciuperci foliare",
            preventiveMeasure = "Aplicare preventivă de siliciu organic pentru întărirea cuticulei",
            treatmentName = "Decot de coada-calului",
            activeSubstance = "Extract bogat în siliciu din Equisetum arvense",
            dosage = "100g plantă uscată fiartă 30 min în 10L apă (diluat 1:5)",
            applicationConditions = "Dimineața pe răcoreală, pe frunze uscate",
            intervalsAndRestrictions = "Se poate repeta la 7-10 zile",
            withholdingPeriod = "0 zile",
            verificationSource = "Cercetare Agronomică Bio",
            status = "Confirmat"
        ),
        TreatmentEntry(
            period = "Mai – Iunie",
            culture = "Pomi (Măr, Prun)",
            phenophase = "Creșterea fructelor",
            targetPestOrDisease = "Viermele merilor și prunilor (Cydia pomonella - Gen. 1)",
            preventiveMeasure = "Colectarea periodică a fructelor căzute / viermănoase",
            treatmentName = "Combatere biologică cu bacterii specifice",
            activeSubstance = "Bacillus thuringiensis (Dipel DF)",
            dosage = "10g / 10L apă",
            applicationConditions = "Aplicare seara sau pe vreme noroasă",
            intervalsAndRestrictions = "Interval 7-10 zile în perioada de zbor a fluturilor",
            withholdingPeriod = "0 zile",
            verificationSource = "Certificare Ecologică Inputs",
            status = "Confirmat"
        ),
        TreatmentEntry(
            period = "Iunie – August",
            culture = "Viță-de-vie, Legume, Pomi",
            phenophase = "Creștere & Pârgență",
            targetPestOrDisease = "Făinare, Mană, Putregai cenușiu (Botrytis)",
            preventiveMeasure = "Aerisirea coroanei, mulcire, irigare la sol",
            treatmentName = "Protecție antifungică cu Bicarbonat și Săpun potasic",
            activeSubstance = "Bicarbonat de potasiu/sodiu + Săpun potasic",
            dosage = "50g Bicarbonat + 20ml Săpun potasic / 10L apă",
            applicationConditions = "Seara, evitând soarele arzător",
            intervalsAndRestrictions = "La 7-10 zile după ploi",
            withholdingPeriod = "0 zile",
            verificationSource = "Universități Agrotehnice",
            status = "Confirmat"
        ),
        TreatmentEntry(
            period = "Noiembrie",
            culture = "Pomi (Pruni, Peri, Meri)",
            phenophase = "Căderea frunzelor / Repaus",
            targetPestOrDisease = "Larve, pupe și spori fungi iernați în sol",
            preventiveMeasure = "Săpatul / Arătura superficială sub coroana pomilor",
            treatmentName = "Sanitizare mecanică a solului",
            activeSubstance = "Lucrare culturală mecanică",
            dosage = "N/A",
            applicationConditions = "Sol zvântat, neîmbibat cu apă",
            intervalsAndRestrictions = "O singură lucrare toamna târziu",
            withholdingPeriod = "N/A",
            verificationSource = "Management Integrat de Protecție",
            status = "Confirmat"
        )
    )
}
