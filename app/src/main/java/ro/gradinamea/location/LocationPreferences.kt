package ro.gradinamea.location

import android.content.Context

data class LocationInfo(
    val locality: String,
    val county: String,
    val latitude: Double,
    val longitude: Double
)

object LocationPreferences {
    private const val PREFS_NAME = "garden_location_prefs"
    private const val KEY_LOCALITY = "locality"
    private const val KEY_COUNTY = "county"
    private const val KEY_LATITUDE = "latitude"
    private const val KEY_LONGITUDE = "longitude"

    val DEFAULT_LOCATION = LocationInfo(
        locality = "București",
        county = "București",
        latitude = 44.4323,
        longitude = 26.1063
    )

    val COUNTY_LOCALITIES = mapOf(
        "Alba" to listOf("Abrud", "Alba Iulia", "Aiud", "Baia de Arieș", "Blaj", "Câmpeni", "Cugir", "Ocna Mureș", "Sebeș", "Teiuș", "Zlatna", "Acmariu", "Albac", "Almașu Mare", "Arieșeni", "Avram Iancu", "Berghin", "Bistra", "Blandiana", "Bucerdea Grânoasă", "Cergău", "Câlnic", "Cenade", "Cergău Mare", "Ceru-Băcăinți", "Cetatea de Baltă", "Ciugud", "Ciuruleasa", "Crăciunelul de Jos", "Cricău", "Cut", "Dărmănești", "Doștat", "Fărău", "Galda de Jos", "Gârbova", "Gârda de Sus", "Hopârta", "Horea", "Ighiu", "Întregalde", "Jidvei", "Lopadea Nouă", "Lunca Mureșului", "Lupșa", "Meteș", "Mihalț", "Miraslău", "Mogoș", "Noșlac", "Ocoliș", "Ohaba", "Pianu", "Poiana Vadului", "Ponor", "Poșaga", "Rădești", "Râmeț", "Rimetea", "Roșia de Secaș", "Roșia Montană", "Sălciua", "Săliștea", "Sâncel", "Sâncristian", "Sântimbru", "Săsciori", "Scăunești", "Sohodol", "Stremț", "Șibot", "Șona", "Șpring", "Talpa", "Tărtăria", "Unirea", "Vadu Moților", "Valea Lungă", "Vingard", "Vințu de Jos").sorted(),

        "Arad" to listOf("Arad", "Chișineu-Criș", "Curtici", "Ineu", "Lipova", "Nădlac", "Pâncota", "Pecica", "Sântana", "Sebiș", "Iratosu", "Vinga", "Zăbrani", "Macea", "Șicula", "Bârzava", "Șiria", "Păuliș", "Frumușeni", "Vlad Tudor Vladimirescu", "Zimandu Nou", "Secusigiu", "Almaș", "Apateu", "Așchileu", "Beliu", "Birchiș", "Bocsig", "Brazii", "Buteni", "Cărand", "Cermei", "Chisindia", "Conop", "Covăsânț", "Craiva", "Dezna", "Dieci", "Donești", "Felnac", "Fiscut", "Ghindari", "Glogovăț", "Grăniceri", "Gurahonț", "Hălmagiu", "Hălmăgel", "Hășmaș", "Ignești", "Iratoșu", "Livada", "Moneasa", "Olari", "Petriș", "Păuliș", "Săvârșin", "Secusigiu", "Șandru", "Șeitin", "Șepreuș", "Șicula", "Șilindia", "Șimand", "Șiria", "Șiștarovăț", "Târnova", "Tauț", "Vărădia de Mureș", "Vinga", "Vladimirescu", "Zăbrani", "Zărand", "Zimandu Nou").sorted(),

        "Argeș" to listOf("Costești", "Câmpulung", "Curtea de Argeș", "Mioveni", "Pitești", "Ștefănești", "Topoloveni", "Albeștii de Argeș", "Aninoasa", "Arefu", "Băiculești", "Bălilești", "Băsăști", "Bascov", "Beleți-Negrești", "Berevoești", "Băbana", "Bogdănești", "Boteni", "Boțești", "Bradu", "Brăduleț", "Budeasa", "Bughea de Jos", "Bughea de Sus", "Buzoești", "Călinești", "Căteasca", "Cepari", "Cetățeni", "Cicănești", "Ciofrângeni", "Ciomăgești", "Cocu", "Corbeni", "Corbii Mari", "Corbi", "Cotmeana", "Cuca", "Dâmbovicioara", "Dănești", "Davideni", "Didești", "Domnești", "Drăganu", "Dragoslavele", "Godeni", "Găulești", "Hârsești", "Hârtiești", "Lăzărești", "Leordeni", "Lerești", "Limpeziș", "Lunca Corbului", "Mălureni", "Mărăcineni", "Micești", "Mihăești", "Milcioiu", "Morărești", "Moșoaia", "Mozăceni", "Mușătești", "Nădrag", "Nigrișoara", "Oarja", "Pietroșani", "Poiana Lacului", "Poienarii de Argeș", "Poienarii de Muscel", "Popești", "Priboieni", "Râca", "Rătești", "Recea", "Rociu", "Rucăr", "Sălătrucu", "Săpata", "Schitu Golești", "Stâlpeni", "Stoenești", "Stolnici", "Ștefănești", "Șuici", "Teiu", "Tigveni", "Țițești", "Udești", "Ungheni", "Valea Danului", "Valea Iașiului", "Valea Mare Pravăț", "Vedea", "Vischina", "Zărnești").sorted(),

        "Bacău" to listOf("Bacău", "Buhuși", "Comănești", "Dărmănești", "Moinești", "Onești", "Slănic-Moldova", "Târgu Ocna", "Agăș", "Ardeoani", "Asău", "Balcani", "Bârsănești", "Blăgești", "Bogdana", "Brusturoasa", "Bucium", "Bucerești", "Căiuți", "Cașin", "Cleja", "Colonești", "Corbasca", "Dămienești", "Dealu Morii", "Dofteana", "Faraoani", "Filipești", "Găiceana", "Gârleni", "Ghimeș-Făget", "Giurgeni", "Gura Văii", "Hemeiuș", "Horgești", "Huruiești", "Itești", "Izvoru Berheciului", "Letea Veche", "Lipova", "Livezi", "Luiza Călugăra", "Măgirești", "Măgura", "Mănăstirea Cașin", "Mărgineni", "Motoșeni", "Negri", "Nicolae Bălcescu", "Odobești", "Oituz", "Orbeni", "Palanca", "Parava", "Pârjol", "Plopana", "Podu Turcului", "Poduri", "Prăjești", "Răcăciuni", "Răchitoasa", "Roșiori", "Sascut", "Săucești", "Scobinți", "Secuieni", "Solonț", "Stănișești", "Strugari", "Ștefan cel Mare", "Tămași", "Tătărăști", "Traian", "Ungureni", "Urechești", "Valea Seacă", "Vultureni", "Zemeș").sorted(),

        "Bihor" to listOf("Aleșd", "Beiuș", "Marghita", "Nucet", "Oradea", "Salonta", "Săcueni", "Ștei", "Valea lui Mihai", "Vascău", "Abram", "Abramânt", "Aghireș", "Ahiș", "Aușeu", "Avram Iancu", "Balc", "Batăr", "Becheș", "Biharia", "Boianu Mare", "Borș", "Bratca", "Buntești", "Căbești", "Căpâlnița", "Câmpani", "Călacea", "Ceica", "Cetariu", "Cherechiu", "Chișlaz", "Ciuhoi", "Ciumeghiu", "Cociuba Mare", "Copăcel", "Criștioru de Jos", "Curățele", "Curtuișeni", "Derna", "Diosig", "Dobra", "Drăgănești", "Finiș", "Girișu de Criș", "Hidișelu de Sus", "Holod", "Huşu", "Husasău de Tinca", "Lăzăreni", "Lazuri de Beiuș", "Lunca", "Mădăras", "Măgești", "Nojorid", "Olcea", "Oșorhei", "Paleu", "Pietroasa", "Pomezeu", "Popești", "Răcăd", "Remetea", "Rieni", "Roșia", "Sălacea", "Sălard", "Săcădat", "Sânnicolau Român", "Sântandrei", "Șimian", "Șinteu", "Șolduba", "Spinuș", "Suplacu de Barcău", "Tăuteu", "Tărian", "Tarcea", "Tinca", "Tulca", "Țețchea", "Vadu Crișului").sorted(),

        "Bistrița-Năsăud" to listOf("Beclean", "Bistrița", "Năsăud", "Sângeorz-Băi", "Braniștea", "Budacu de Jos", "Budești", "Căianu Mic", "Cetate", "Chiochiș", "Chiuza", "Ciceu-Giurgești", "Ciceu-Mihăești", "Coșbuc", "Dumbrăvești", "Feldru", "Galații Bistriței", "Ilva Mare", "Ilva Mică", "Josenii Bârgăului", "Lechința", "Livezile", "Lunca Ilvei", "Măgura Ilvei", "Maieru", "Mărișelu", "Matei", "Miceștii de Câmpie", "Milășelu", "Monor", "Negrilești", "Nimigea", "Nușeni", "Parva", "Petru Rareș", "Poiana Ilvei", "Prundu Bârgăului", "Rebra", "Rebrișoara", "Rodna", "Romuli", "Runcu Salvei", "Salva", "Sânmihaiu de Câmpie", "Șieu", "Șieu-Măgheruș", "Șieu-Odorhei", "Șieuț", "Șintereag", "Teaca", "Tiha Bârgăului", "Uriu", "Urmeniș", "Zagra").sorted(),

        "Botoșani" to listOf("Botoșani", "Bucecea", "Darabani", "Dorohoi", "Flămânzi", "Săveni", "Adășeni", "Albești", "Avrămeni", "Bălușeni", "Blândești", "Brăiești", "Brodina", "Călărași", "Cândești", "Capu Câmpului", "Cătănășeni", "Ceplea", "Ciornei", "Cordăreni", "Corlăteni", "Corni", "Coșula", "Cotuș", "Crasna", "Cristești", "Curtești", "Dângeni", "Dersca", "Drăgușeni", "Dumbrăvița", "Durnești", "Frumușica", "George Enescu", "Gorgota", "Glavănești", "Hănești", "Hilișeu-Horia", "Hlipiceni", "Hudești", "Ibănești", "Leorda", "Lubenita", "Manoleasa", "Măstăcani", "Mihai Eminescu", "Mihăileni", "Miroslava", "Mitocași", "Mileanca", "Mitoc", "Nicșeni", "Păltiniș", "Pomârla", "Prăjeni", "Răchiți", "Rădăuți-Prut", "Răuseni", "Ripiceni", "Roma", "Românești", "Santa Mare", "Stăuceni", "Suharac", "Sulița", "Șendriceni", "Ștefănești", "Tudor Vladimirescu", "Todireni", "Trușești", "Ungureni", "Văculești", "Vârfu Câmpului", "Vlădeni", "Vorniceni", "Vorona").sorted(),

        "Brașov" to listOf("Codlea", "Făgăraș", "Ghimbav", "Brașov", "Predeal", "Râșnov", "Rupea", "Săcele", "Victoria", "Zărnești", "Aita Mare", "Apața", "Augustin", "Baraolt", "Beclean", "Bod", "Bran", "Budila", "Bunești", "Crizbav", "Cristian", "Cincu", "Dumbrăvița", "Feldioara", "Fundata", "Hălchiu", "Hărman", "Hârseni", "Jibert", "Lisa", "Măieruș", "Mândra", "Moieciu", "Negreni", "Ormeniș", "Pârâu", "Poiana Mărului", "Prejmer", "Racoș", "Recea", "Sânpetru", "Șercaia", "Șinca", "Șinca Nouă", "Tărlungeni", "Teliu", "Ucea", "Ungra", "Vama Buzăului", "Viştea", "Vlad Țepeș").sorted(),

        "Brăila" to listOf("Brăila", "Făurei", "Ianca", "Însurăței", "Bărăganul", "Berteștii de Jos", "Boardești", "Borderiu", "Cazasu", "Chiscani", "Ciocile", "Cireșu", "Dudești", "Frecăței", "Galbenu", "Gemenele", "Grădiștea", "Gropeni", "Jirlău", "Mărașu", "Mihai Kogălniceanu", "Mircea Vodă", "Movila Miresii", "Nazu", "Olăneasca", "Oprișești", "Racovița", "Râmnicelu", "Romanu", "Sălcioara", "Scărlătești", "Stăncuța", "Șuțești", "Tichilești", "Traian", "Tufești", "Unirea", "Vădeni", "Victoria", "Viziru", "Zăvoaia").sorted(),

        "Buzău" to listOf("Buzău", "Nehoiu", "Pătârlagele", "Pogoanele", "Râmnicu Sărat", "Amaru", "Bărcănești", "Bătești", "Beceni", "Berca", "Bisoca", "Blăjani", "Boldu", "Bozioru", "Brădeanu", "Brăiești", "Brebenești", "Buda", "C.A. Rosetti", "Calvini", "Căpățâneni", "Cilibia", "Cislău", "Cochirleanca", "Colți", "Cănești", "Costești", "Cudalbi", "Dărvari", "Gălbinași", "Ghergheasa", "Gherăseni", "Girov", "Grebănu", "Gura Teghii", "Largu", "Luciu", "Măgura", "Mărăcineni", "Mărgăritari", "Merei", "Mihăilești", "Movila Banului", "Mușat", "Năeni", "Odăile", "Pardoasa", "Pârscov", "Petrăchești", "Pietroasele", "Podgoria", "Poșta Câlnău", "Puiești", "Râmnicelu", "Robești", "Rușavăț", "Săgeata", "Sărulești", "Scorțoasa", "Sătuc", "Săviești", "Scutelnici", "Siriu", "Smeeni", "Stâlpu", "Stoenești", "Tătaru", "Tisău", "Țintești", "Ulmeni", "Vadu Pașii", "Văleni", "Vâlcelele", "Vintilă Vodă", "Viperești", "Zăbrăuți", "Zărnești", "Ziduri").sorted(),

        "Caraș-Severin" to listOf("Anina", "Băile Herculane", "Bocșa", "Caransebeș", "Moldova Nouă", "Oravița", "Oțelu Roșu", "Reșița", "Armeniș", "Bănia", "Bârzava", "Berzasca", "Berliște", "Bolvașnița", "Bozovici", "Brebu", "Brebu Nou", "Carașova", "Cărbunari", "Căvăran", "Ciclova Română", "Ciuchici", "Ciudanovița", "Cornereva", "Cornea", "Dâlma", "Dognacea", "Dobrei", "Eftimie Murgu", "Forotic", "Gârnic", "Glimboca", "Grădinari", "Iablanița", "Lăpușnicel", "Lăpușnicu Mare", "Luncavița", "Lupac", "Marga", "Mehadia", "Mehadica", "Naidăș", "Obreja", "Păltiniș", "Petnic", "Poiana Sibiului", "Prigor", "Răcășdia", "Ramna", "Râmnicelu", "Sasca Montană", "Sichevița", "Slatina-Timiș", "Socol", "Șopotu Nou", "Târnova", "Teregova", "Ticvaniu Mare", "Topleț", "Turnu Ruieni", "Valea Bistrei", "Vărădia", "Verendin", "Zăvoi", "Zorlențu Mare").sorted(),

        "Călărași" to listOf("Budești", "Călărași", "Fundulea", "Lehliu Gară", "Oltenița", "Alexandru Odobescu", "Belciugatele", "Borcea", "Cărasu", "Căzănești", "Chirnogi", "Ciobanu", "Ciocănești", "Crivăț", "Cuza Vodă", "Dănești", "Dor Mărunt", "Dorobanțu", "Dragalina", "Dragoș Vodă", "Frăsinet", "Frumușani", "Fundeni", "Gălbinași", "Gâldău", "Ileana", "Independența", "Jegălia", "Lehliu", "Luica", "Lupsanu", "Mânăstirea", "Mitreni", "Modelu", "Nana", "Nicolae Bălcescu", "Perişoru", "Plătărești", "Radu Vodă", "Roseți", "Sărulești", "Sohatu", "Spanțov", "Ștefan cel Mare", "Ștefan Vodă", "Tămădău Mare", "Ulm", "Ulmu", "Unirea", "Vâlcelele", "Văldeni", "Vlad Țepeș").sorted(),

        "Cluj" to listOf("Câmpia Turzii", "Cluj-Napoca", "Dej", "Gherla", "Huedin", "Turda", "Aghireșu", "Aiton", "Aluniș", "Apahida", "Așchileu", "Baciu", "Băișoara", "Beliș", "Bobâlna", "Bonțida", "Borșa", "Buza", "Căianu", "Călățele", "Cămărașu", "Căpușu Mare", "Cășeiu", "Câțcău", "Ceanu Mare", "Ciucea", "Ciurila", "Cojocna", "Cornești", "Cuzdrioara", "Dăbâca", "Feleacu", "Fizeșu Gherlii", "Florești", "Gârbău", "Geaca", "Gilău", "Iara", "Iclod", "Izvoru Crișului", "Jichișu de Jos", "Jucu", "Luna", "Măguri-Răcătău", "Mănăstireni", "Mărișel", "Mihai Viteazu", "Mintiu Gherlii", "Mociu", "Moldovenești", "Negreni", "Pălatca", "Panticeu", "Petreștii de Jos", "Ploscoș", "Poieni", "Recea-Cristur", "Râșca", "Săvădisla", "Sâncraiu", "Sânmărtin", "Sânpaul", "Șieu", "Suatu", "Tritenii de Jos", "Țaga", "Unguraș", "Valea Ierii", "Viișoara", "Vultureni").sorted(),

        "Constanța" to listOf("Băneasa", "Cernavodă", "Constanța", "Eforie", "Hârșova", "Mangalia", "Medgidia", "Murfatlar", "Năvodari", "Negru Vodă", "Ovidiu", "Techirghiol", "2 Mai", "Adamclisi", "Agigea", "Albești", "Aliman", "Amzacea", "Bărăganu", "Castelu", "Cogealac", "Comana", "Corbu", "Costinești", "Cumpăna", "Cuza Vodă", "Dumbrăveni", "Fântâna Mare", "Gârliciu", "Ghindărești", "Grădina", "Ion Corvin", "Istria", "Limanu", "Lipnița", "Lumina", "Mereni", "Mihai Viteazu", "Mihail Kogălniceanu", "Mircea Vodă", "Nicolae Bălcescu", "Oltina", "Ostrov", "Peștera", "Poarta Albă", "Râmnicioara", "Saligny", "Seimeni", "Târgușor", "Topraisar", "Tortoman", "Tuzla", "Valu lui Traian", "Vama Veche").sorted(),

        "Covasna" to listOf("Baraolt", "Covasna", "Întorsura Buzăului", "Sfântu Gheorghe", "Târgu Secuiesc", "Aita Mare", "Arcuș", "Bărcani", "Bățani", "Belin", "Bixad", "Bodoc", "Boroșneu Mare", "Brădet", "Brețcu", "Cernat", "Chichiș", "Comandău", "Dalnic", "Ghelința", "Estelnic", "Haghig", "Ilieni", "Lemnia", "Malnaș", "Mereni", "Micfalău", "Moacșa", "Ojdula", "Ozun", "Poiana Sărată", "Reci", "Sânzieni", "Sita Buzăului", "Teliu", "Valea Crișului", "Vâlcele", "Vârghiș", "Zăbala", "Zagon").sorted(),

        "Dâmbovița" to listOf("Fieni", "Găești", "Moreni", "Pucioasa", "Răcari", "Târgoviște", "Titu", "Aninoasa", "Băleni", "Bărbuceanu", "Bilciurești", "Brănești", "Brezoaele", "Buciumeni", "Bucșani", "Butimanu", "Cândești", "Ciocănești", "Cobia", "Cojasca", "Colacu", "Comișani", "Conțești", "Corbii Mari", "Cornățelu", "Cornești", "Costeștii din Vale", "Crângurile", "Dărmănești", "Doicești", "Dragomirești", "Finta", "Gura Foii", "Gura Ocniței", "Glodeni", "I.L. Caragiale", "Iedera", "Lucieni", "Ludești", "Lungulețu", "Mănești", "Mătăsaru", "Mogoșești", "Moroeni", "Niculești", "Nucet", "Ocnița", "Odobești", "Perșinari", "Petrești", "Pietrari", "Poiana", "Potlogi", "Râu Alb", "Runcu", "Sălcioara", "Șelaru", "Șotânga", "Tărtășești", "Tătărani", "Uliești", "Văcărești", "Vârfuri", "Vişina", "Voinești").sorted(),

        "Dolj" to listOf("Băilești", "Bechet", "Calafat", "Craiova", "Dăbuleni", "Filiași", "Segarcea", "Apele Vii", "Argetoaia", "Bărca", "Bistreț", "Bârca", "Botoșești-Paia", "Braloștița", "Bratovoești", "Breasta", "Bulzești", "Calopăr", "Caraula", "Cârcea", "Cârna", "Carpen", "Castranova", "Catane", "Călărași", "Cernele", "Cioroiași", "Ciupercenii Noi", "Coșoveni", "Coțofenii din Dos", "Coțofenii din Față", "Desa", "Dobrețu", "Drănic", "Fărcaș", "Galicea Mare", "Galiciuica", "Gângiova", "Ghercești", "Gidici", "Giurgița", "Gogoșu", "Goicea", "Goiești", "Grecești", "Întorsura", "Ișalnița", "Leu", "Lipovu", "Măceșu de Jos", "Măceșu de Sus", "Malu Mare", "Mârșani", "Melinești", "Mizil", "Moțăței", "Murgași", "Negoi", "Orodel", "Ostroveni", "Perisor", "Pielești", "Piscu Vechi", "Plenița", "Podari", "Poiana Mare", "Predești", "Radovan", "Rast", "Robănești", "Rojiște", "Sadova", "Sălcuța", "Scăești", "Secu", "Seaca de Câmp", "Seaca de Pădure", "Siliștea Crucii", "Șimnicu de Sus", "Teasc", "Terpezița", "Teslui", "Țuglui", "Urzicuța", "Valea Stanciului", "Vârtop", "Verbița").sorted(),

        "Galați" to listOf("Berești", "Galați", "Târgu Bujor", "Tecuci", "Băneasa", "Bălășești", "Băleni", "Barcea", "Berești-Meria", "Brăhășești", "Buciumeni", "Cudalbi", "Cuca", "Corod", "Cosmești", "Costache Negri", "Cuza Vodă", "Drăgănești", "Drăgușeni", "Fârțănești", "Foltești", "Frumușița", "Fundeni", "Galbeni", "Ghidigeni", "Grivița", "Independența", "Liești", "Măstăcani", "Matca", "Movileni", "Nănești", "Negrea", "Nicorești", "Oancea", "Pechea", "Piscu", "Priponești", "Rădești", "Rediu", "Scânteiești", "Slobozia Conachi", "Smârdan", "Smulți", "Suceveni", "Tudor Vladimirescu", "Țepu", "Umbrărești", "Valea Mărului", "Vânători", "Vârlezi").sorted(),

        "Giurgiu" to listOf("Bolintin-Vale", "Giurgiu", "Mihăilești", "Adunații-Copăceni", "Băneasa", "Bolintin Deal", "Bucșani", "Bulbucata", "Buturugeni", "Călugăreni", "Clejani", "Colibași", "Comana", "Cornetu", "Cosoba", "Crevedia Mare", "Daia", "Drăgănești", "Frătești", "Găiseni", "Găujani", "Ghimpați", "Gogoșari", "Greaca", "Herăști", "Hotarele", "Iepurești", "Isvoarele", "Joița", "Letca Nouă", "Malu", "Mârșa", "Mihai Bravu", "Ogrezeni", "Oinacu", "Prundu", "Răsuceni", "Roata de Jos", "Săbăreni", "Schitu", "Singureni", "Stănești", "Stoenești", "Toporu", "Ulmi", "Vânătorii Mici", "Vărăști", "Zăvoiu").sorted(),

        "Gorj" to listOf("Bumbești-Jiu", "Motru", "Rovinari", "Târgu Cărbunești", "Târgu Jiu", "Tismana", "Turceni", "Țicleni", "Albeni", "Albești", "Aninoasa", "Arcani", "Baia de Fier", "Bălești", "Bărbătești", "Bengești-Ciocadia", "Berlești", "Bălănești", "Bumbesti-Pitic", "Bustuchin", "Căpreni", "Cătunele", "Câlnic", "Ciuperceni", "Crăciunești", "Crasna", "Crușeț", "Dănești", "Dăneți", "Drăgotești", "Drăguțești", "Fărcășești", "Glogova", "Godinești", "Hurezani", "Ionești", "Jupânești", "Lelești", "Licurici", "Logrești", "Mătăsaru", "Mușetești", "Negomir", "Novaci", "Padeș", "Peștișani", "Plopșoru", "Polovragi", "Prigoria", "Roșia de Amaradia", "Runcu", "Săcelu", "Samarinești", "Săulești", "Schela", "Scoarța", "Slivilești", "Stănești", "Stejari", "Stoina", "Telești", "Turburea", "Turcinești", "Urdari", "Văgiulești").sorted(),

        "Harghita" to listOf("Bălan", "Băile Tușnad", "Baraolt", "Borsec", "Cristuru Secuiesc", "Gheorgheni", "Miercurea Ciuc", "Odorheiu Secuiesc", "Praid", "Toplița", "Vlăhița", "Atid", "Avrămești", "Bilbor", "Brădești", "Căpâlnița", "Cârța", "Ciceu", "Ciucsângeorgiu", "Ciumani", "Corund", "Dănești", "Dârjiu", "Dealu", "Ditrău", "Feliceni", "Frumoasa", "Joseni", "Lăzarea", "Leliceni", "Lueta", "Lupeni", "Mădăraș", "Mărtiniș", "Mugeni", "Ocland", "Plăieșii de Jos", "Rachitiș", "Remetea", "Săcel", "Sâncrăieni", "Sândominic", "Sânmartin", "Sânsimion", "Sântimbru", "Sărmaș", "Subcetate", "Tușnad", "Urmeniș", "Vărșag", "Zetea").sorted(),

        "Hunedoara" to listOf("Aninoasa", "Baru", "Călan", "Deva", "Geoagiu", "Hațeg", "Hunedoara", "Lupeni", "Orăștie", "Petrila", "Petroșani", "Simeria", "Uricani", "Vulcan", "Baia de Criș", "Balșa", "Băcia", "Bănița", "Bătrâna", "Beriu", "Blăjeni", "Buceș", "Bunila", "Cârjiți", "Cerbăl", "Certeju de Sus", "Cristur", "Denșuș", "Dobra", "General Berthelot", "Ghelari", "Gurasada", "Hărău", "Ilia", "Lăpugiu de Jos", "Lăpușnic", "Orăștioara de Sus", "Pestisu Mic", "Pui", "Răchitova", "Râu de Mori", "Ribița", "Sălașu de Sus", "Sârbi", "Sântandrei", "Șoimuș", "Teliucu Inferior", "Tomești", "Toplița", "Turdaș", "Vălișoara", "Zam").sorted(),

        "Ialomița" to listOf("Amara", "Căzănești", "Fetești", "Fierbinți-Târg", "Slobozia", "Țăndărei", "Urziceni", "Albești", "Alexeni", "Andrășești", "Armășești", "Axintele", "Bărcănești", "Bordușani", "Bucovăț", "Bucu", "Ciochina", "Ciulnița", "Cocora", "Colelia", "Copuzu", "Cosâmbești", "Cotorca", "Dâlga", "Drăgoești", "Duduiești", "Făcăeni", "Gârbovi", "Gheorghe Doja", "Gheorghe Lazăr", "Giurgeni", "Grindu", "Grivița", "Gura Ialomiței", "Ion Roată", "Jilavele", "Mărculești", "Mihail Kogălniceanu", "Miloșești", "Moldoveni", "Movila", "Movilița", "Murgeanca", "Perieți", "Platonești", "Rădulești", "Reviga", "Săveni", "Scânteia", "Sălcioara", "Sărățeni", "Sfântu Gheorghe", "Stelnica", "Traian", "Valea Ciorii", "Valea Măcrișului", "Vlădeni").sorted(),

        "Iași" to listOf("Hârlău", "Iași", "Pașcani", "Podu Iloaiei", "Târgu Frumos", "Alexandru Ioan Cuza", "Andrieșeni", "Aroneanu", "Bălțați", "Bârnova", "Belcești", "Bivolari", "Brăești", "Butea", "Ceplenița", "Ciohorăni", "Ciurea", "Coarnele Caprei", "Comarna", "Costești", "Cozmești", "Cristești", "Cucuteni", "Dagâța", "Deleni", "Dobrovăț", "Dolhești", "Drăgușeni", "Dumești", "Fântânele", "Focuri", "Golăiești", "Gropnița", "Grozești", "Hălăucești", "Helesteni", "Holboca", "Horlești", "Ion Neculce", "Ipate", "Lespezi", "Lețcani", "Lungani", "Mircești", "Miroslava", "Miroslăvești", "Mogoșești", "Mogoșești-Siret", "Moțca", "Movileni", "Oțeleni", "Plopana", "Popricani", "Prisăcani", "Răducăneni", "Rediu", "Râșca", "Românești", "Roșcani", "Ruginoasa", "Scânteia", "Schitu Duca", "Șcheia", "Șipote", "Sirețel", "Stolniceni-Prăjescu", "Strunga", "Tansa", "Tomești", "Trifești", "Țibănești", "Țibana", "Țigănași", "Ungheni", "Valea Lupului", "Vânători", "Victoria", "Vlădeni").sorted(),

        "Ilfov" to listOf("Bragadiru", "Buftea", "Chitila", "Măgurele", "Otopeni", "Pantelimon", "Popești-Leordeni", "Voluntari", "Afumați", "Balotești", "Bălăceanca", "Berceni", "Cernica", "Chiajna", "Ciorogârla", "Clinceni", "Copăceni", "Corbeanca", "Cornetu", "Dascălu", "Dobroești", "Domnești", "Dragomirești-Vale", "Găneasa", "Glina", "Grădiștea", "Gruiu", "Jilava", "Moara Vlăsiei", "Mogoșoaia", "Nuci", "Periş", "Petrăchești", "Snagov", "Ștefăneștii de Jos", "Tunari", "Vidra").sorted(),

        "Maramureș" to listOf("Baia Mare", "Baia Sprie", "Borșa", "Cavnic", "Dragomirești", "Săliștea de Sus", "Seini", "Sighetu Marmației", "Șomcuta Mare", "Târgu Lăpuș", "Tăuții-Măgherăuș", "Vișeu de Sus", "Ariniș", "Asuaju de Sus", "Băița de Sub Codru", "Băiuț", "Băsești", "Bârsana", "Bicău", "Bistra", "Bocicoiu Mare", "Bogdan Vodă", "Botiza", "Budești", "Călinești", "Câmpulung la Tisa", "Cernești", "Cicârlău", "Coaș", "Coltău", "Copalnic-Mănăștur", "Coroieni", "Cupșeni", "Dănești", "Desești", "Dumbrăvița", "Fărcașa", "Gârdani", "Giulești", "Groșii Țibleșului", "Groși", "Ieud", "Lăpuș", "Leordina", "Miresu Mare", "Moisei", "Oarța de Jos", "Ocna Șugatag", "Oncești", "Petrova", "Poienile de Sub Munte", "Poienile Izei", "Rona de Jos", "Rona de Sus", "Rozavlea", "Ruscova", "Săcălășeni", "Săcel", "Săpânța", "Șieu", "Strâmtura", "Suciu de Sus", "Vadu Izei", "Valea Chioarului", "Vima Mică", "Vișeu de Jos").sorted(),

        "Mehedinți" to listOf("Baia de Aramă", "Drobeta-Turnu Severin", "Orșova", "Strehaia", "Vânju Mare", "Bâcleș", "Bala", "Balta", "Braniștea", "Breznița-Ocol", "Broșteni", "Burila Mare", "Butoiești", "Căzănești", "Cioroboreni", "Corcova", "Corbu", "Cujmir", "Dănești", "Devesel", "Dubova", "Dumbrava", "Eșelnița", "Gârla Mare", "Gheorghe Lazăr", "Gogoșu", "Greci", "Hinova", "Husnicioara", "Ilovăț", "Ilovița", "Isverna", "Izvoru Bârzii", "Jiana", "Livezile", "Malovăț", "Obreja", "Pădureni", "Pătulea", "Ponoarele", "Poroina Mare", "Punghina", "Rogova", "Salcia", "Șimian", "Șovarna", "Stângăceaua", "Svinița", "Tâmna", "Vânători", "Vlădaia").sorted(),

        "Mureș" to listOf("Iernut", "Luduș", "Miercurea Nirajului", "Reghin", "Sărmașu", "Sângeorgiu de Pădure", "Sighișoara", "Sovata", "Târgu Mureș", "Târnăveni", "Ungheni", "Acățari", "Adămuș", "Albești", "Aluniș", "Apold", "Ațintiș", "Băgaciu", "Bala", "Băla", "Bălăușeri", "Band", "Batoș", "Băiești", "Beica de Jos", "Bichiș", "Bogata", "Brâncovenești", "Breaza", "Căpâlnița", "Ceuașu de Câmpie", "Chețani", "Chibed", "Chiheru de Jos", "Coroisânmartin", "Corunca", "Cozma", "Crăciunești", "Crăiești", "Cristești", "Cucerdea", "Cuci", "Deda", "Eremitu", "Ernei", "Fântânele", "Fărăgău", "Gănești", "Gheorghe Doja", "Gornești", "Grebenișu de Câmpie", "Gurghiu", "Hodoșa", "Ibănești", "Iclănzel", "Livezeni", "Lunca", "Lunca Bradului", "Măgherani", "Mădăraș", "Mica", "Mihai Viteazu", "Nadeș", "Neaua", "Ogra", "Pănet", "Păsăreni", "Pogăceaua", "Râciu", "Răstolița", "Sâncraiu de Mureș", "Sângeorgiu de Mureș", "Sânger", "Sânpaul", "Sântana de Mureș", "Solovăstru", "Stânceni", "Suplac", "Suseni", "Tăureni", "Vărgata", "Vătava", "Viișoara", "Voivodeni", "Zau de Câmpie").sorted(),

        "Neamț" to listOf("Bicaz", "Piatra Neamț", "Roman", "Roznov", "Târgu Neamț", "Alexandru cel Bun", "Bahna", "Bălțătești", "Bicazu Ardelean", "Bistrița", "Bozieni", "Brusturi", "Cândești", "Călugăreni", "Ceahlău", "Cordun", "Crăcăoani", "Dămuc", "Dochia", "Dragomirești", "Dumbrava Roșie", "Fărcașa", "Gâdinți", "Gârcina", "Girov", "Hangu", "Horia", "Icușești", "Ion Creangă", "Lunca", "Mărgineni", "Moldoveni", "Negrești", "Oniceni", "Pângărați", "Petricani", "Piatra Șoimului", "Pipirig", "Podoleni", "Poienari", "Răucești", "Războieni", "Ruginoasa", "Săbăoani", "Săvinești", "Secuieni", "Stănița", "Ștefan cel Mare", "Tămășeni", "Tarcău", "Țibucani", "Tupilați", "Urecheni", "Văleni", "Vânători-Neamț", "Zănești").sorted(),

        "Olt" to listOf("Balș", "Caracal", "Corabia", "Drăgănești-Olt", "Piatra-Olt", "Potcoava", "Scornicești", "Slatina", "Băbiciu", "Bălteni", "Bărăști", "Brâncoveni", "Brastavățu", "Bucinișu", "Călui", "Carlogani", "Cungrea", "Curtișoara", "Dăneasa", "Deveselu", "Dobroteasa", "Dobrosloveni", "Dobrețu", "Făgețelu", "Găneasa", "Gârcov", "Găvănești", "Giuvărăști", "Gura Padinii", "Iancu Jianu", "Icoana", "Ipotești", "Izbiceni", "Izvoarele", "Leleasca", "Mărunței", "Mihăești", "Milcov", "Morunglav", "Movileni", "Nicolae Titulescu", "Obârșia", "Oporelu", "Optași-Măgura", "Orlea", "Osica de Sus", "Pârșcoveni", "Perieți", "Poboru", "Priseaca", "Radomirești", "Redea", "Rotunda", "Rusănești", "Sâmburești", "Schitu", "Seaca", "Spineni", "Ștefan cel Mare", "Stoenești", "Stoicănești", "Strejești", "Studina", "Tătulești", "Teslui", "Tia Mare", "Topana", "Traian", "Tufeni", "Urzica", "Vădastra", "Vădăstrița", "Vâlcele", "Văleni", "Verguleasa", "Vişina", "Vişina Nouă", "Vlădila").sorted(),

        "Prahova" to listOf("Azuga", "Băicoi", "Breaza", "Bușteni", "Câmpina", "Comarnic", "Mizil", "Plopeni", "Ploiești", "Sinaia", "Slănic", "Urlați", "Vălenii de Munte", "Ariceștii Rahtivani", "Ariceștii Zeletin", "Baba Ana", "Bălțești", "Bănești", "Bărcănești", "Bertea", "Blejoi", "Boldești-Scăeni", "Brazi", "Brebu", "Călugăreni", "Ceptura", "Ciorani", "Cocorăștii Mislii", "Cocorăștii Colț", "Colceag", "Cornu", "Cosminele", "Drajna", "Dumbrăvești", "Filipeștii de Târg", "Filipeștii de Pădure", "Fântânele", "Gura Vadului", "Iordăcheanu", "Izvoarele", "Lapoș", "Măgurele", "Măgureni", "Măneciu", "Mănești", "Olari", "Păcureți", "Păulești", "Plopu", "Poiana Câmpina", "Poienarii Burchii", "Posești", "Predeal", "Provița de Jos", "Provița de Sus", "Puchenii Mari", "Râfov", "Salcia", "Sângeru", "Scorțeni", "Secăria", "Șirna", "Șoimari", "Șotrile", "Starchiojd", "Ștefești", "Surani", "Tătaru", "Teișani", "Tinosu", "Vadu Săpat", "Valea Călugărească", "Valea Doftanei", "Vâlcănești").sorted(),

        "Sălaj" to listOf("Cehu Silvaniei", "Jibou", "Șimleu Silvaniei", "Zalău", "Agriș", "Almașu", "Băbeni", "Bălan", "Bănișor", "Benesat", "Bobota", "Bocșa", "Bughiș", "Carastelec", "Căianu", "Crasna", "Creaca", "Crișeni", "Cizer", "Doba", "Dragu", "Fildu de Jos", "Gâlgău", "Gârdani", "Halmășd", "Hereclean", "Hida", "Horoatu Crasnei", "Ileanda", "Ip", "Letca", "Lozna", "Marca", "Măeriște", "Meseșenii de Jos", "Mirșid", "Năpradea", "Nușfalău", "Pericei", "Plopiș", "Poiana Blenchii", "Românași", "Rus", "Sâg", "Sălățig", "Sânmihaiu Almașului", "Someș-Odorhei", "Surduc", "Tășnad", "Treznea", "Valcău de Jos", "Vârșolț").sorted(),

        "Satu Mare" to listOf("Ardud", "Carei", "Livada", "Negrești-Oaș", "Satu Mare", "Tășnad", "Acâș", "Agriș", "Andrid", "Apele", "Aștileu", "Bătarci", "Beltiug", "Bixad", "Bârsău", "Călinești-Oaș", "Căpleni", "Căuaș", "Cehal", "Certeze", "Ciumești", "Craidorolț", "Crasna", "Crucișor", "Culciu", "Doba", "Dorolț", "Foieni", "Ghenci", "Gherța Mică", "Halmeu", "Hodod", "Homoroade", "Lazuri", "Medieșu Aurit", "Micula", "Moftin", "Odoreu", "Orașu Nou", "Păulești", "Petrești", "Pomi", "Porumbești", "Săcășeni", "Sanislău", "Tarna Mare", "Terebești", "Tiream", "Turț", "Turulung", "Urziceni", "Valea Vinului", "Vama", "Vetiș", "Viile Satu Mare").sorted(),

        "Sibiu" to listOf("Agnita", "Avrig", "Cisnădie", "Copșa Mică", "Dumbrăveni", "Mediaș", "Săliște", "Sibiu", "Tălmaciu", "Alțâna", "Apoldu de Jos", "Arpașu de Jos", "Ațel", "Axente Sever", "Bârghiș", "Bazna", "Biertan", "Blăjel", "Boița", "Bruiu", "Cârța", "Cârțișoara", "Câineni", "Chirpăr", "Cristian", "Dârlos", "Gura Râului", "Hoghilag", "Iacobeni", "Jidvei", "Ludoș", "Marpod", "Merghindeal", "Micăsasa", "Miercurea Sibiului", "Moardăș", "Nocrich", "Orlat", "Păltiniș", "Poiana Sibiului", "Porumbacu de Jos", "Racovița", "Rășinari", "Râu Sadului", "Roșia", "Sadu", "Slimnic", "Șeica Mare", "Șeica Mică", "Șura Mare", "Șura Mică", "Tilișca", "Turnu Roșu", "Valea Viilor", "Vurpăr").sorted(),

        "Suceava" to listOf("Broșteni", "Câmpulung Moldovenesc", "Dolhasca", "Fălticeni", "Frasin", "Gura Humorului", "Liteni", "Marginea", "Milișăuți", "Rădăuți", "Salcea", "Siret", "Solca", "Suceava", "Vatra Dornei", "Vicovu de Sus", "Adâncata", "Arbore", "Baia", "Bălăceana", "Bălcăuți", "Berchișești", "Bilca", "Bogdănești", "Boroaia", "Bosanci", "Botoșana", "Breaza", "Brodina", "Bunești", "Cacica", "Calafindești", "Capu Câmpului", "Cârlibaba", "Ciocănești", "Ciprian Porumbescu", "Coșna", "Cornu Luncii", "Dărmănești", "Dolhești", "Dornești", "Drăgoiești", "Dumbrava", "Fântâna Mare", "Fântânele", "Forăști", "Frătăuții Noi", "Frătăuții Vechi", "Gălănești", "Grănicești", "Hănțești", "Hârtop", "Horodnic de Jos", "Horodnic de Sus", "Horodniceni", "Iacobeni", "Iaslovăț", "Ilișești", "Ipotești", "Izvoarele Sucevei", "Lupcina", "Mălini", "Mănăstirea Humorului", "Mitocu Dragomirnei", "Moara", "Moldovița", "Mușenița", "Ostra", "Păltinoasa", "Panaci", "Pătrăuți", "Poiana Stampei", "Poieni-Solca", "Pojorâta", "Prisăcani", "Rădășeni", "Râșca", "Sadova", "Satu Mare", "Șcheia", "Șerbăuți", "Siminicea", "Stulpicani", "Sucevița", "Todirești", "Udești", "Valea Moldovei", "Vama", "Vatra Moldoviței", "Vicovu de Jos", "Voitinel", "Volovăț", "Vulturești", "Zvoriștea").sorted(),

        "Teleorman" to listOf("Alexandria", "Roșiorii de Vede", "Turnu Măgurele", "Videle", "Zimnicea", "Băbăița", "Beuca", "Blejești", "Bogdana", "Botoroaga", "Brânceni", "Bujoreni", "Călmățuiu", "Călmățuiu de Sus", "Călinești", "Cervenia", "Ciolănești", "Ciuperceni", "Conțești", "Cosmești", "Crângeni", "Creveni", "Dănești", "Didești", "Dobrotești", "Drăgănești de Vede", "Drăgănești-Vlașca", "Fântânele", "Frăsinet", "Frumoasa", "Gălăteni", "Gratia", "Islaz", "Lăceni", "Lița", "Lunca", "Măgura", "Mavrodin", "Mereni", "Miloșești", "Moșteni", "Nenciulești", "Olteni", "Orbeasca", "Peretu", "Piatra", "Plosca", "Poeni", "Poroschia", "Purani", "Putineiu", "Rădoiești", "Răsmirești", "Saelele", "Salcia", "Sârbeni", "Săceni", "Scrioaște", "Scurtu Mare", "Seaca", "Sfințești", "Siliștea", "Siliștea Gumești", "Smârdioasa", "Stejaru", "Știuca", "Suhaia", "Talpa", "Tătărăștii de Jos", "Tătărăștii de Sus", "Trivalea-Moșteni", "Traian", "Uda-Clocociov", "Vedea", "Vitanesti").sorted(),

        "Timiș" to listOf("Buzoiaș", "Buziaș", "Ciacova", "Deta", "Făget", "Gătaia", "Jimbolia", "Lugoj", "Recaș", "Sânnicolau Mare", "Silagiu", "Timișoara", "Beba Veche", "Bârna", "Bazoșu Nou", "Belinț", "Bethausen", "Biled", "Birda", "Boldur", "Brestovăț", "Cărpiniș", "Cenei", "Checea", "Chevereșu Mare", "Comloșu Mare", "Coșteiu", "Criciova", "Curtea", "Denta", "Dudeștii Noi", "Dudeștii Vechi", "Dumbrăvița", "Fârdea", "Fibiş", "Ficătar", "Găvojdia", "Giera", "Giarmata", "Ghiroda", "Giroc", "Giuchici", "Gottlob", "Iecea Mare", "Jebel", "Lenauheim", "Liebling", "Lovrin", "Margina", "Mănăștiur", "Moravița", "Moșnița Nouă", "Nădrag", "Nițchidorf", "Ohaba Lungă", "Orțișoara", "Otelec", "Pădureni", "Parța", "Peciu Nou", "Periam", "Petroman", "Pișchia", "Racovița", "Remetea Mare", "Sânandrei", "Sânmihaiu Român", "Săcălaz", "Satchinez", "Secaș", "Șag", "Șandra", "Știuca", "Teremia Mare", "Tormac", "Traian Vuia", "Uivar", "Vălcani", "Variaș", "Victor Vlad Delamarina", "Voiteg", "Vucova").sorted(),

        "Tulcea" to listOf("Babadag", "Isaccea", "Măcin", "Sulina", "Tulcea", "Baia", "Beidaud", "Beștepe", "C.A. Rosetti", "Carcaliu", "Casimcea", "Cerna", "Chilia Veche", "Ciucurova", "Crișan", "Dăeni", "Dorobanțu", "Frecăței", "Greci", "Horia", "I.C. Brătianu", "Istria", "Jijila", "Jurilovca", "Luncavița", "Mahmudia", "Maliuc", "Mihai Bravu", "Mihail Kogălniceanu", "Murighiol", "Nalbant", "Niculițel", "Nufăru", "Ostrov", "Pardina", "Peceneaga", "Sarichioi", "Sfântu Gheorghe", "Slava Cercheză", "Smârdan", "Somova", "Stejaru", "Topolog", "Turcoaia", "Valea Nucarilor", "Văcăreni").sorted(),

        "Vâlcea" to listOf("Băbeni", "Băile Govora", "Băile Olănești", "Bălcești", "Berbești", "Brezoi", "Călimănești", "Drăgășani", "Horezu", "Ocnele Mari", "Râmnicelu", "Râmnicu Vâlcea", "Alunu", "Amărăști", "Bărbătești", "Berislăvești", "Bistrița", "Budești", "Bujoreni", "Bunești", "Câineni", "Cernişoara", "Copăceni", "Costești", "Dăești", "Diculești", "Drăgoești", "Făurești", "Fârtățești", "Frâncești", "Golești", "Grădiștea", "Gușoeni", "Ionești", "Lăcusteni", "Lăpușata", "Livezi", "Lungești", "Măciuca", "Mădulari", "Măldărești", "Mihăești", "Milcoiu", "Mitrofani", "Muereasca", "Nicolae Bălcescu", "Olanu", "Orlești", "Păușești", "Păușești-Măglași", "Perișani", "Pietrari", "Popești", "Prundeni", "Roești", "Roșiile", "Runcu", "Sălătrucel", "Scundu", "Sinești", "Ștefănești", "Stănești", "Stoenești", "Stoilești", "Stroești", "Sutești", "Titești", "Tomșani", "Vaideeni", "Valea Mare", "Vlădești", "Voineasa", "Zătreni").sorted(),

        "Vaslui" to listOf("Bârlad", "Huși", "Murgeni", "Negrești", "Vaslui", "Albești", "Alexandru Vlahuță", "Arsura", "Banca", "Berezeni", "Blăgești", "Bogdana", "Bogdănești", "Bogdănița", "Bunești-Averești", "Ciocani", "Codăești", "Coroiești", "Costești", "Cozmești", "Cresta", "Dănești", "Deleni", "Delești", "Dodești", "Dragomirești", "Duda-Epureni", "Dumești", "Fălciu", "Fruntișeni", "Găgești", "Gârceni", "Gherghești", "Grivița", "Hoceni", "Iana", "Ibănești", "Ivănești", "Laza", "Lipovăț", "Lunca Banului", "Mălușteni", "Miclești", "Muntenii de Jos", "Muntenii de Sus", "Oltenești", "Oșești", "Pădureni", "Perieni", "Pochidia", "Pogana", "Pungești", "Puiești", "Pușcași", "Rafaila", "Rebricea", "Roșiești", "Ștefan cel Mare", "Tăcuta", "Tanacu", "Tătărăni", "Todirești", "Tutova", "Văleni", "Vetrișoaia", "Vindereu", "Voinești", "Vutcani", "Zăpodeni", "Zorleni").sorted(),

        "Vrancea" to listOf("Adjud", "Focșani", "Mărășești", "Odobești", "Panciu", "Andreiașu de Jos", "Bălești", "Bârsești", "Biliești", "Boghești", "Bolotești", "Bordești", "Broșteni", "Câmpineanca", "Câmpuri", "Chiojdeni", "Ciorăști", "Cârligele", "Corbița", "Cotești", "Dumbrava", "Dumbrăveni", "Fitionești", "Garoafa", "Gologanu", "Golești", "Gura Caliței", "Homocea", "Jariștea", "Jitia", "Măicănești", "Mera", "Milcovul", "Movilița", "Nănești", "Năruja", "Negrilești", "Nereju", "Nistorești", "Obrejița", "Păulești", "Păunești", "Ploscuțeni", "Poiana Cristei", "Popești", "Pufești", "Răcoasa", "Răstoaca", "Reghiu", "Ruginești", "Slobozia Bradului", "Slobozia Ciorăști", "Soveja", "Spulber", "Străoane", "Suraia", "Tănăsoaia", "Tătaranu", "Țifești", "Urechești", "Valea Sării", "Vânători", "Vârteșcoiu", "Vizantea-Livezi", "Vrâncioaia", "Vulturu").sorted(),

        "București" to listOf("București (Centru)", "Sector 1", "Sector 2", "Sector 3", "Sector 4", "Sector 5", "Sector 6").sorted()
    )

    val COUNTY_COORDINATES = mapOf(
        "Alba" to Pair(46.0683, 23.5711),
        "Arad" to Pair(46.1866, 21.3123),
        "Argeș" to Pair(44.8565, 24.8692),
        "Bacău" to Pair(46.5670, 26.9146),
        "Bihor" to Pair(47.0465, 21.9189),
        "Bistrița-Năsăud" to Pair(47.1333, 24.5000),
        "Botoșani" to Pair(47.7486, 26.6656),
        "Brașov" to Pair(45.6580, 25.6012),
        "Brăila" to Pair(45.2715, 27.9579),
        "Buzău" to Pair(45.1500, 26.8333),
        "Caraș-Severin" to Pair(45.3000, 21.8833),
        "Călărași" to Pair(44.2000, 27.3333),
        "Cluj" to Pair(46.7712, 23.6236),
        "Constanța" to Pair(44.1807, 28.6343),
        "Covasna" to Pair(45.8500, 25.7833),
        "Dâmbovița" to Pair(44.9297, 25.4593),
        "Dolj" to Pair(44.3302, 23.7949),
        "Galați" to Pair(45.4353, 28.0080),
        "Giurgiu" to Pair(43.8900, 25.9600),
        "Gorj" to Pair(45.0333, 23.2833),
        "Harghita" to Pair(46.3600, 25.8000),
        "Hunedoara" to Pair(45.8770, 22.9056),
        "Ialomița" to Pair(44.5667, 27.3667),
        "Iași" to Pair(47.1585, 27.6014),
        "Ilfov" to Pair(44.5000, 26.1000),
        "Maramureș" to Pair(47.6592, 23.5852),
        "Mehedinți" to Pair(44.6333, 22.6500),
        "Mureș" to Pair(46.5456, 24.5625),
        "Neamț" to Pair(46.9292, 26.3714),
        "Olt" to Pair(44.4333, 24.3667),
        "Prahova" to Pair(44.9404, 26.0229),
        "Sălaj" to Pair(47.1900, 23.0500),
        "Satu Mare" to Pair(47.7900, 22.8800),
        "Sibiu" to Pair(45.7983, 24.1256),
        "Suceava" to Pair(47.6514, 26.2553),
        "Teleorman" to Pair(43.9700, 25.3300),
        "Timiș" to Pair(45.7489, 21.2087),
        "Tulcea" to Pair(45.1800, 28.8000),
        "Vâlcea" to Pair(45.1000, 24.3667),
        "Vaslui" to Pair(46.6400, 27.7900),
        "Vrancea" to Pair(45.7000, 27.1800),
        "București" to Pair(44.4323, 26.1063)
    )

    suspend fun resolveCoordinates(
        context: Context,
        locality: String,
        county: String
    ): Pair<Double, Double> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            if (android.location.Geocoder.isPresent()) {
                val geocoder = android.location.Geocoder(context, java.util.Locale("ro", "RO"))
                val query = "${locality.trim()}, judetul ${county.trim()}, Romania"
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocationName(query, 1)
                if (!addresses.isNullOrEmpty()) {
                    val addr = addresses[0]
                    if (addr.hasLatitude() && addr.hasLongitude()) {
                        return@withContext Pair(addr.latitude, addr.longitude)
                    }
                }
            }
        } catch (_: Exception) {
            // Fallback la coordonatele județului în caz de eroare/offline
        }
        return@withContext COUNTY_COORDINATES[county] ?: Pair(44.4323, 26.1063)
    }

    fun getLocation(context: Context): LocationInfo {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val locality = prefs.getString(KEY_LOCALITY, DEFAULT_LOCATION.locality) ?: DEFAULT_LOCATION.locality
        val county = prefs.getString(KEY_COUNTY, DEFAULT_LOCATION.county) ?: DEFAULT_LOCATION.county
        val latitude = prefs.getFloat(KEY_LATITUDE, DEFAULT_LOCATION.latitude.toFloat()).toDouble()
        val longitude = prefs.getFloat(KEY_LONGITUDE, DEFAULT_LOCATION.longitude.toFloat()).toDouble()
        return LocationInfo(locality, county, latitude, longitude)
    }

    fun saveLocation(context: Context, location: LocationInfo) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOCALITY, location.locality.trim())
            .putString(KEY_COUNTY, location.county.trim())
            .putFloat(KEY_LATITUDE, location.latitude.toFloat())
            .putFloat(KEY_LONGITUDE, location.longitude.toFloat())
            .apply()
    }
}
