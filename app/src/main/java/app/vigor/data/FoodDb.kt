package app.vigor.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Nutrients per 100 g (CREA tabelle di composizione degli alimenti / USDA FoodData Central, rounded). */
data class Food(
    val name: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double = 0.0,
    val portion: Double = 100.0,
    val portionLabel: String = "100 g",
    val source: String = "db"
) {
    fun entry(grams: Double, meal: Int, date: String) = FoodEntry(
        date = date, meal = meal, name = name, grams = grams,
        kcal = kcal * grams / 100, protein = protein * grams / 100, carbs = carbs * grams / 100,
        fat = fat * grams / 100, fiber = fiber * grams / 100, source = source
    )
}

object FoodDb {
    private fun f(n: String, k: Int, p: Double, c: Double, fa: Double, fi: Double = 0.0, por: Double = 100.0, lab: String = "100 g") =
        Food(n, k.toDouble(), p, c, fa, fi, por, lab)

    val foods: List<Food> = listOf(
        // Cereali e derivati
        f("Pasta di semola (cruda)", 357, 12.5, 71.0, 1.5, 3.0, 80.0, "1 porzione 80 g"),
        f("Pasta integrale (cruda)", 348, 13.4, 64.0, 2.5, 8.0, 80.0, "1 porzione 80 g"),
        f("Riso bianco (crudo)", 350, 7.0, 79.0, 0.6, 1.0, 80.0, "1 porzione 80 g"),
        f("Riso basmati (crudo)", 353, 8.0, 77.0, 0.9, 1.3, 80.0, "1 porzione 80 g"),
        f("Pane comune", 270, 8.5, 56.0, 0.8, 3.0, 50.0, "1 fetta 50 g"),
        f("Pane integrale", 245, 9.0, 45.0, 2.4, 7.0, 50.0, "1 fetta 50 g"),
        f("Fette biscottate", 400, 11.0, 77.0, 5.5, 4.0, 10.0, "1 fetta 10 g"),
        f("Avena in fiocchi", 375, 13.0, 60.0, 7.0, 10.0, 40.0, "4 cucchiai 40 g"),
        f("Corn flakes", 370, 7.0, 84.0, 0.9, 3.0, 30.0, "1 tazza 30 g"),
        f("Muesli senza zucchero", 360, 10.0, 62.0, 6.0, 8.0, 40.0, "40 g"),
        f("Pizza margherita", 260, 11.0, 33.0, 9.0, 2.0, 300.0, "1 pizza 300 g"),
        f("Piadina", 330, 8.0, 50.0, 10.0, 2.0, 120.0, "1 piadina 120 g"),
        f("Gnocchi di patate", 150, 3.5, 33.0, 0.5, 1.5, 200.0, "1 porzione 200 g"),
        f("Couscous (crudo)", 360, 12.5, 72.0, 0.6, 5.0, 80.0, "80 g"),
        f("Farro (crudo)", 335, 15.0, 67.0, 2.5, 7.0, 80.0, "80 g"),
        f("Quinoa (cruda)", 368, 14.0, 64.0, 6.0, 7.0, 80.0, "80 g"),
        f("Gallette di riso", 380, 8.0, 80.0, 3.0, 4.0, 10.0, "1 galletta 10 g"),
        f("Biscotti secchi", 430, 7.0, 75.0, 11.0, 2.5, 25.0, "4 biscotti 25 g"),
        f("Cornetto semplice", 410, 7.0, 50.0, 20.0, 2.0, 50.0, "1 cornetto 50 g"),
        f("Patate (crude)", 80, 2.0, 18.0, 0.1, 1.8, 200.0, "1 patata media 200 g"),
        f("Patate dolci (crude)", 86, 1.6, 20.0, 0.1, 3.0, 150.0, "150 g"),
        // Carne, pesce, uova
        f("Petto di pollo (crudo)", 110, 23.0, 0.0, 1.5, 0.0, 150.0, "1 petto 150 g"),
        f("Fesa di tacchino (cruda)", 107, 24.0, 0.0, 1.2, 0.0, 150.0, "150 g"),
        f("Manzo magro (crudo)", 130, 21.0, 0.0, 5.0, 0.0, 150.0, "150 g"),
        f("Macinato di manzo 10% grassi", 175, 20.0, 0.0, 10.0, 0.0, 150.0, "150 g"),
        f("Maiale lonza (cruda)", 140, 21.0, 0.0, 6.0, 0.0, 150.0, "150 g"),
        f("Prosciutto crudo", 270, 26.0, 0.0, 18.0, 0.0, 50.0, "50 g"),
        f("Prosciutto cotto", 215, 20.0, 1.0, 14.0, 0.0, 50.0, "50 g"),
        f("Bresaola", 151, 32.0, 0.0, 2.6, 0.0, 50.0, "50 g"),
        f("Salmone (crudo)", 185, 20.0, 0.0, 12.0, 0.0, 150.0, "150 g"),
        f("Tonno al naturale (sgocciolato)", 103, 24.0, 0.0, 1.0, 0.0, 80.0, "1 scatoletta 80 g"),
        f("Tonno sott'olio (sgocciolato)", 190, 25.0, 0.0, 10.0, 0.0, 80.0, "1 scatoletta 80 g"),
        f("Merluzzo (crudo)", 80, 18.0, 0.0, 0.7, 0.0, 200.0, "200 g"),
        f("Gamberi (crudi)", 80, 18.0, 0.5, 0.8, 0.0, 150.0, "150 g"),
        f("Uovo intero", 140, 12.5, 0.5, 9.5, 0.0, 60.0, "1 uovo 60 g"),
        f("Albume d'uovo", 48, 11.0, 0.7, 0.2, 0.0, 100.0, "100 g"),
        // Latticini
        f("Latte parzialmente scremato", 46, 3.3, 5.0, 1.6, 0.0, 200.0, "1 tazza 200 ml"),
        f("Latte intero", 64, 3.3, 4.9, 3.6, 0.0, 200.0, "1 tazza 200 ml"),
        f("Yogurt greco 0%", 57, 10.0, 4.0, 0.2, 0.0, 170.0, "1 vasetto 170 g"),
        f("Yogurt greco intero", 115, 6.5, 4.0, 8.5, 0.0, 170.0, "1 vasetto 170 g"),
        f("Yogurt bianco intero", 66, 3.8, 4.3, 3.9, 0.0, 125.0, "1 vasetto 125 g"),
        f("Skyr", 63, 11.0, 4.0, 0.2, 0.0, 150.0, "150 g"),
        f("Fiocchi di latte", 100, 12.0, 3.0, 4.5, 0.0, 150.0, "1 vasetto 150 g"),
        f("Ricotta vaccina", 146, 9.0, 3.5, 11.0, 0.0, 100.0, "100 g"),
        f("Mozzarella", 253, 18.7, 0.7, 19.5, 0.0, 125.0, "1 mozzarella 125 g"),
        f("Mozzarella light", 165, 20.0, 1.0, 9.0, 0.0, 125.0, "125 g"),
        f("Parmigiano Reggiano", 392, 33.0, 0.0, 28.0, 0.0, 10.0, "1 cucchiaio 10 g"),
        f("Grana Padano", 384, 33.0, 0.0, 28.0, 0.0, 10.0, "1 cucchiaio 10 g"),
        f("Proteine whey in polvere", 380, 78.0, 7.0, 5.0, 0.0, 30.0, "1 misurino 30 g"),
        // Legumi
        f("Ceci (cotti)", 140, 7.5, 20.0, 2.5, 6.0, 150.0, "150 g"),
        f("Lenticchie (cotte)", 115, 9.0, 18.0, 0.4, 8.0, 150.0, "150 g"),
        f("Fagioli borlotti (cotti)", 120, 8.0, 20.0, 0.5, 7.0, 150.0, "150 g"),
        f("Piselli (surgelati)", 75, 5.5, 11.0, 0.4, 5.0, 150.0, "150 g"),
        f("Tofu", 120, 13.0, 1.5, 7.0, 1.0, 100.0, "100 g"),
        f("Edamame", 120, 11.0, 9.0, 5.0, 5.0, 100.0, "100 g"),
        // Verdura
        f("Insalata mista", 18, 1.3, 2.5, 0.3, 1.5, 80.0, "1 ciotola 80 g"),
        f("Pomodori", 19, 1.0, 3.5, 0.2, 1.2, 150.0, "1 pomodoro 150 g"),
        f("Zucchine", 17, 1.3, 2.0, 0.1, 1.2, 200.0, "200 g"),
        f("Broccoli", 34, 2.8, 4.5, 0.4, 2.6, 200.0, "200 g"),
        f("Spinaci", 23, 2.9, 2.0, 0.4, 2.2, 200.0, "200 g"),
        f("Carote", 41, 0.9, 8.0, 0.2, 2.8, 100.0, "1 carota 100 g"),
        f("Peperoni", 26, 1.0, 5.0, 0.3, 2.0, 150.0, "1 peperone 150 g"),
        f("Melanzane", 20, 1.1, 2.6, 0.2, 2.6, 200.0, "200 g"),
        f("Funghi champignon", 22, 3.0, 1.0, 0.3, 1.0, 150.0, "150 g"),
        f("Verdure grigliate (con olio)", 70, 1.5, 5.0, 5.0, 2.5, 150.0, "150 g"),
        f("Minestrone di verdure", 45, 2.0, 7.0, 1.0, 2.5, 300.0, "1 piatto 300 g"),
        // Frutta
        f("Mela", 52, 0.3, 14.0, 0.2, 2.4, 180.0, "1 mela 180 g"),
        f("Banana", 89, 1.1, 23.0, 0.3, 2.6, 120.0, "1 banana 120 g"),
        f("Arancia", 47, 0.9, 12.0, 0.1, 2.4, 180.0, "1 arancia 180 g"),
        f("Kiwi", 61, 1.1, 15.0, 0.5, 3.0, 80.0, "1 kiwi 80 g"),
        f("Fragole", 32, 0.7, 7.7, 0.3, 2.0, 150.0, "150 g"),
        f("Mirtilli", 57, 0.7, 14.0, 0.3, 2.4, 100.0, "100 g"),
        f("Pera", 57, 0.4, 15.0, 0.1, 3.1, 180.0, "1 pera 180 g"),
        f("Uva", 69, 0.7, 18.0, 0.2, 0.9, 150.0, "150 g"),
        f("Datteri secchi", 280, 2.5, 75.0, 0.4, 8.0, 30.0, "3 datteri 30 g"),
        // Grassi e frutta secca
        f("Olio extravergine d'oliva", 884, 0.0, 0.0, 100.0, 0.0, 10.0, "1 cucchiaio 10 g"),
        f("Burro", 717, 0.9, 0.1, 81.0, 0.0, 10.0, "10 g"),
        f("Mandorle", 580, 21.0, 9.0, 50.0, 12.0, 30.0, "1 manciata 30 g"),
        f("Noci", 654, 15.0, 7.0, 65.0, 6.7, 30.0, "1 manciata 30 g"),
        f("Burro di arachidi", 590, 25.0, 15.0, 50.0, 6.0, 15.0, "1 cucchiaio 15 g"),
        f("Avocado", 160, 2.0, 2.0, 15.0, 6.7, 100.0, "1/2 avocado 100 g"),
        f("Cioccolato fondente 70%", 600, 7.8, 34.0, 43.0, 11.0, 20.0, "2 quadretti 20 g"),
        // Pronti, bevande, altro
        f("Hamburger di manzo (cotto)", 250, 26.0, 0.0, 16.0, 0.0, 120.0, "1 hamburger 120 g"),
        f("Panino al prosciutto", 260, 12.0, 32.0, 9.0, 2.0, 150.0, "1 panino 150 g"),
        f("Lasagne alla bolognese", 160, 8.0, 14.0, 8.0, 1.0, 300.0, "1 porzione 300 g"),
        f("Pasta al pomodoro (cotta, condita)", 140, 4.5, 25.0, 2.5, 1.8, 300.0, "1 piatto 300 g"),
        f("Risotto (cotto)", 150, 3.5, 24.0, 4.5, 0.5, 300.0, "1 piatto 300 g"),
        f("Patatine fritte", 310, 3.5, 40.0, 15.0, 3.5, 150.0, "1 porzione 150 g"),
        f("Gelato alla crema", 210, 3.8, 24.0, 11.0, 0.0, 100.0, "1 coppetta 100 g"),
        f("Miele", 304, 0.3, 82.0, 0.0, 0.0, 10.0, "1 cucchiaino 10 g"),
        f("Marmellata", 250, 0.5, 62.0, 0.0, 1.0, 20.0, "1 cucchiaio 20 g"),
        f("Zucchero", 400, 0.0, 100.0, 0.0, 0.0, 5.0, "1 cucchiaino 5 g"),
        f("Caffè espresso", 2, 0.1, 0.3, 0.0, 0.0, 30.0, "1 tazzina"),
        f("Cappuccino", 45, 2.5, 4.0, 2.0, 0.0, 150.0, "1 tazza 150 ml"),
        f("Succo d'arancia", 45, 0.7, 10.0, 0.2, 0.2, 200.0, "1 bicchiere 200 ml"),
        f("Bibita zuccherata (cola)", 42, 0.0, 10.6, 0.0, 0.0, 330.0, "1 lattina 330 ml"),
        f("Birra", 43, 0.5, 3.6, 0.0, 0.0, 330.0, "1 bottiglia 330 ml"),
        f("Vino rosso", 85, 0.1, 2.6, 0.0, 0.0, 125.0, "1 bicchiere 125 ml"),
        f("Barretta proteica", 370, 33.0, 35.0, 12.0, 5.0, 55.0, "1 barretta 55 g")
    )

    fun names(): List<String> = foods.map { it.name }
    fun byName(name: String): Food? = name.trim().takeIf { it.isNotEmpty() }?.let { n -> foods.firstOrNull { it.name.equals(n, ignoreCase = true) } }

    fun search(query: String): List<Food> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return foods
        val words = q.split(' ').filter { it.isNotBlank() }
        return foods.filter { f -> words.all { f.name.lowercase().contains(it) } }
            .sortedBy { if (it.name.lowercase().startsWith(q)) 0 else 1 }
    }

    /** Searches Open Food Facts (free, open database of packaged products). */
    fun searchOnline(query: String): List<Food> {
        val url = "https://world.openfoodfacts.org/cgi/search.pl?search_simple=1&action=process&json=1&page_size=20" +
            "&fields=product_name,brands,nutriments&lc=it&search_terms=" + URLEncoder.encode(query, "UTF-8")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            setRequestProperty("User-Agent", "Vigor-Android/1.0")
        }
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        val products = JSONObject(text).optJSONArray("products") ?: return emptyList()
        return (0 until products.length()).mapNotNull { i ->
            val p = products.getJSONObject(i)
            val n = p.optJSONObject("nutriments") ?: return@mapNotNull null
            val kcal = n.optDouble("energy-kcal_100g", Double.NaN)
            val name = p.optString("product_name").trim()
            if (kcal.isNaN() || name.isEmpty()) return@mapNotNull null
            val brand = p.optString("brands").split(',').firstOrNull()?.trim().orEmpty()
            Food(
                name = if (brand.isNotEmpty()) "$name · $brand" else name,
                kcal = kcal,
                protein = n.optDouble("proteins_100g", 0.0).orZero(),
                carbs = n.optDouble("carbohydrates_100g", 0.0).orZero(),
                fat = n.optDouble("fat_100g", 0.0).orZero(),
                fiber = n.optDouble("fiber_100g", 0.0).orZero(),
                source = "web"
            )
        }
    }

    private fun Double.orZero() = if (isNaN()) 0.0 else this
}
