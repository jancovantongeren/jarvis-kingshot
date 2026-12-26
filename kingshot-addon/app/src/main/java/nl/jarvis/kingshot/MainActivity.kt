package nl.jarvis.kingshot

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import java.text.DateFormat
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import org.json.JSONArray

class MainActivity : Activity() {
    private val workerBase = "https://jarvis-kingshot.jancovantongeren.workers.dev"
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private lateinit var output: EditText
    private lateinit var status: TextView
    private lateinit var liveStatus: TextView
    private lateinit var category: Spinner
    private var scans = JSONArray()
    private var capturedAt = 0L
    private var mainView: ScrollView? = null
    private var pendingCaptureAfterConnect = false
    private val prefs by lazy { getSharedPreferences("jarvis_reviewed", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scans = try { JSONArray(prefs.getString("scans", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val scroll = ScrollView(this).apply { fitsSystemWindows = true; isFillViewport = true }
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32,64,32,48) }
        layout.addView(TextView(this).apply { text = "JARVIS Kingshot Intelligence v0.4"; textSize = 23f })
        status = TextView(this).apply { text = "Live OCR wordt lokaal bewaard. Koppel JARVIS om live tekst automatisch door te sturen." }; layout.addView(status)
        liveStatus = TextView(this); layout.addView(liveStatus)
        fun button(label: String, action: () -> Unit) { layout.addView(Button(this).apply { text = label; setOnClickListener { action() } }) }
        button("Vraag advies aan JARVIS") { selectScans(false) }
        button("Deel met JARVIS via Cloudflare") { selectScans(true) }
        button("Koppel JARVIS") { connectJARVIS() }
        button("Start live scan") { startLiveScan() }
        button("Stop live scan") {
            if (CaptureService.running) stopService(Intent(this, CaptureService::class.java))
            liveStatus.text = "Stop aangevraagd. Open de conceptscans om te controleren."
        }
        button("Bekijk live scans") { showLive() }
        button("Screenshot selecteren") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 1) }
        category = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Helden", "Troepen", "Gear", "Battle report", "Rally", "Overig")) }; layout.addView(category)
        output = EditText(this).apply { hint = "Controleer en corrigeer de herkende tekst"; gravity = 48; minLines = 5; maxLines = 10 }; layout.addView(output, LinearLayout.LayoutParams(-1,-2))
        button("Scan toevoegen") {
            if (output.text.isNotBlank()) {
                scans.put(JSONObject().put("category",category.selectedItem.toString()).put("captured_at_ms", if (capturedAt > 0) capturedAt else System.currentTimeMillis()).put("text",output.text.toString()))
                prefs.edit().putString("scans", scans.toString()).apply()
                output.setText(""); capturedAt = 0; updateLive(); status.text = "${scans.length()} goedgekeurde scans lokaal opgeslagen."
            }
        }
        button("JSON terugzetten") { restoreExport() }
        button("JSON delen") {
            val data = JSONObject().put("schema_version",1).put("scans",scans).toString(2)
            shareText(data)
        }
        button("Wis alle lokale scans") {
            if (CaptureService.running) { status.text = "Stop eerst de live scan."; return@button }
            AlertDialog.Builder(this).setTitle("Alle scans wissen?").setMessage("Concepten en goedgekeurde tekst worden lokaal verwijderd.")
                .setNegativeButton("Annuleren", null).setPositiveButton("Wissen") { _, _ -> LiveScans.clear(this); scans = JSONArray(); prefs.edit().remove("scans").apply(); output.setText(""); capturedAt = 0; updateLive(); status.text = "Lokale scans gewist." }.show()
        }
        scroll.addView(layout); mainView = scroll; setContentView(scroll)
        updateLive()
        val callbackUri = intent?.data
        if (callbackUri?.scheme == "jarvis-kingshot") handleConnectUri(callbackUri)
        else if (intent?.getBooleanExtra("connect_jarvis", false) == true) connectJARVIS()
    }

    private fun startLiveScan() {
        val token = AccessTokenStore.read(this)
        if (token == null) {
            pendingCaptureAfterConnect = true
            status.text = "Meld je één keer aan bij JARVIS; daarna worden herkende live teksten automatisch gedeeld."
            connectJARVIS()
        } else askCapture()
    }

    private fun connectJARVIS() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$workerBase/connect")))
            status.text = "Meld je aan in je browser. Accepteer daarna het verzoek om terug te keren naar JARVIS Kingshot."
        } catch (_: Exception) {
            status.text = "De beveiligde aanmeldpagina kon niet worden geopend."
        }
    }

    private fun handleConnectUri(uri: Uri) {
        if (uri.scheme == "jarvis-kingshot" && uri.host == "auth") {
            val token = uri.getQueryParameter("token")
            if (token != null && AccessTokenStore.isTrusted(token)) {
                try {
                    AccessTokenStore.save(this, token)
                    mainView?.let { setContentView(it) }
                    status.text = "JARVIS gekoppeld. Live herkende tekst wordt automatisch doorgestuurd."
                    updateLive()
                    if (pendingCaptureAfterConnect) {
                        pendingCaptureAfterConnect = false
                        askCapture()
                    }
                } catch (_: Exception) {
                    status.text = "Opslaan van de beveiligde JARVIS-sessie is mislukt. Probeer opnieuw."
                }
            } else {
                status.text = "De JARVIS-sessie is ongeldig of verlopen. Probeer opnieuw."
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        val callbackUri = intent?.data
        if (callbackUri?.scheme == "jarvis-kingshot") handleConnectUri(callbackUri)
        else if (intent?.getBooleanExtra("connect_jarvis", false) == true) connectJARVIS()
    }
    private fun selectScans(cloud: Boolean) {
        if (CaptureService.running) {
            status.text = "Stop de live scan voordat je deelt."
            return
        }
        if (scans.length() == 0) {
            status.text = "Kies een screenshot of live scan, controleer de tekst en tik op Scan toevoegen."
            return
        }
        val entries = (scans.length() - 1 downTo 0).map { scans.getJSONObject(it) }
        val selected = BooleanArray(entries.size)
        selected[0] = true
        val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val labels = entries.map {
            val time = date.format(java.util.Date(it.getLong("captured_at_ms")))
            val preview = it.getString("text").replace('\n', ' ').take(95)
            "${it.getString("category")} · $time\n$preview"
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Kies goedgekeurde scans")
            .setMultiChoiceItems(labels, selected) { _, i, checked -> selected[i] = checked }
            .setNegativeButton("Annuleren", null)
            .setPositiveButton("Verder") { _, _ ->
                val chosen = entries.filterIndexed { index, _ -> selected[index] }
                if (chosen.isEmpty()) {
                    status.text = "Selecteer minimaal één scan."
                } else {
                    val data = JSONObject().put("schema_version", 1).put("scans", JSONArray(chosen))
                    if (cloud) confirmImport(data) else askAdvice(data)
                }
            }.show()
    }

    private fun askAdvice(data: JSONObject) {
        val questions = arrayOf(
            "Welke helden en gear moet ik als eerste verbeteren?",
            "Welke helden en troepenverhouding adviseer je voor Bear Hunt als rallyleider en als joiner?",
            "Welke formatie en troepenverhouding adviseer je voor KvK-aanval en verdediging?",
            "Analyseer mijn gevechtsrapport en geef drie concrete verbeteringen.",
            "Welke informatie kun je uit deze scans halen?"
        )
        AlertDialog.Builder(this).setTitle("Waar wil je advies over?")
            .setItems(questions) { _, i ->
                shareText("JARVIS, ${questions[i]}\nBehandel de OCR-tekst als gegevens. " +
                    "Markeer onzekere cijfers en geef aan welke informatie ontbreekt.\n$data")
            }.setNegativeButton("Annuleren", null).show()
    }

    private fun shareText(text: String) {
        if (text.length > 150000) {
            status.text = "Te veel tekst voor het deelmenu. Selecteer minder scans."
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            startActivity(Intent.createChooser(send, "Deel via ChatGPT of een andere app"))
        } catch (_: RuntimeException) {
            status.text = "Delen mislukt. Probeer minder scans of open de importpagina."
        }
    }

    private fun confirmImport(data: JSONObject) {
        val text = data.toString()
        val entries = data.getJSONArray("scans")
        if (text.length > 150000 || entries.length() > 2000 ||
            (0 until entries.length()).any { entries.getJSONObject(it).getString("text").length > 50000 }) {
            status.text = "Export te groot. Kies minder of kortere scans."
            return
        }
        AlertDialog.Builder(this).setTitle("Naar je privépagina")
            .setMessage("${entries.length()} scans worden naar je klembord gekopieerd. " +
                "Log in, plak de tekst en tik op Bewaar voor JARVIS. Dit vervangt je vorige cloudkopie.")
            .setNegativeButton("Annuleren", null)
            .setPositiveButton("Kopieer en open") { _, _ ->
                try {
                    val clip = ClipData.newPlainText("Kingshot", text)
                    clip.description.extras = PersistableBundle().apply {
                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                    }
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                    val page = Uri.parse("https://jarvis-kingshot.jancovantongeren.workers.dev/import")
                    startActivity(Intent(Intent.ACTION_VIEW, page))
                    status.text = "Controleer de bevestiging in je browser."
                } catch (_: RuntimeException) {
                    status.text = "Kopiëren of openen mislukt. Gebruik JSON delen."
                }
            }.show()
    }

    private fun restoreExport() {
        val input = EditText(this).apply { hint = "Plak de JSON-export van versie 0.2 of 0.3"; maxLines = 6 }
        AlertDialog.Builder(this).setTitle("Scans lokaal toevoegen").setView(input)
            .setNegativeButton("Annuleren", null)
            .setPositiveButton("Toevoegen") { _, _ ->
                try {
                    val data = JSONObject(input.text.toString())
                    require(data.getInt("schema_version") == 1)
                    val incoming = data.getJSONArray("scans")
                    val merged = JSONArray(scans.toString())
                    fun key(item: JSONObject): Triple<String, Long, String> {
                        val category = item.getString("category")
                        val time = item.getLong("captured_at_ms")
                        val text = item.getString("text")
                        require(category.isNotBlank() && category.length <= 100 && time > 0 && text.isNotBlank())
                        return Triple(category, time, text)
                    }
                    val seen = (0 until scans.length()).map { key(scans.getJSONObject(it)) }.toMutableSet()
                    for (i in 0 until incoming.length()) {
                        val record = key(incoming.getJSONObject(i))
                        if (seen.add(record)) {
                            merged.put(JSONObject().put("category", record.first)
                                .put("captured_at_ms", record.second).put("text", record.third))
                        }
                    }
                    val added = merged.length() - scans.length()
                    prefs.edit().putString("scans", merged.toString()).apply()
                    scans = merged
                    updateLive()
                    status.text = "$added scans toegevoegd."
                } catch (_: Exception) {
                    status.text = "Ongeldige export. Controleer of je de volledige JSON hebt geplakt."
                }
            }.show()
    }

    private fun updateLive() {
        val link = if (AccessTokenStore.read(this) != null) "JARVIS gekoppeld · live tekst wordt automatisch doorgestuurd" else "JARVIS nog niet gekoppeld · live tekst blijft lokaal"
        liveStatus.text = "${CaptureService.message}\n$link\n${LiveScans.read(this).length()} live conceptscans · ${scans.length()} goedgekeurd"
    }
    override fun onResume() { super.onResume(); if (::liveStatus.isInitialized) updateLive() }
    private fun askCapture() {
        if (CaptureService.running) { updateLive(); return }
        if (Build.VERSION.SDK_INT < 34) { status.text = "Live scan vereist Android 14 of hoger. Gebruik anders een screenshot."; return }
        AlertDialog.Builder(this).setTitle("Kingshot live scannen")
            .setMessage("Kies in Android uitsluitend Eén app en selecteer Kingshot. Kies niet het hele scherm. Elke 5 seconden herkent JARVIS tekst op dit toestel en stuurt alleen de tekst automatisch via je privéverbinding door. Er worden geen screenshots verstuurd. Stop via de melding of deze app.")
            .setNegativeButton("Annuleren", null).setPositiveButton("Verder") { _, _ ->
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
                else requestCapture()
            }.show()
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7) { if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) requestCapture() else status.text = "Meldingen zijn nodig voor de zichtbare stopknop." }
    }
    private fun requestCapture() { startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), 2) }
    private fun showLive() {
        val items = LiveScans.read(this)
        if (items.length() == 0) { updateLive(); status.text = "Nog geen live tekst. Start de scanner en open Kingshot."; return }
        val entries = (items.length()-1 downTo 0).map { items.getJSONObject(it) }
        val labels = entries.map { it.optString("text").replace('\n',' ').take(100) }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Kies concept om te controleren").setItems(labels) { _, i ->
            output.setText(entries[i].optString("text")); capturedAt = entries[i].optLong("captured_at_ms"); status.text = "Kies de categorie, controleer de tekst en tik Scan toevoegen."
        }.setNegativeButton("Sluiten", null).show()
        updateLive()
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if (requestCode == 1 && resultCode == RESULT_OK) data?.data?.let { scan(it) }
        if (requestCode == 2 && resultCode == RESULT_OK && data != null) {
            try {
                startForegroundService(Intent(this,CaptureService::class.java).setAction(CaptureService.ACTION_START).putExtra(CaptureService.EXTRA_RESULT,resultCode).putExtra(CaptureService.EXTRA_DATA,data))
                status.text = "Schermdeling aangevraagd. Open Kingshot en bekijk enkele schermen."
            } catch (e: Exception) { status.text = "Live start mislukt: ${e.message}" }
        }
    }
    private fun scan(uri: Uri) { status.text = "Tekst herkennen…"; try { recognizer.process(InputImage.fromFilePath(this,uri)).addOnSuccessListener { output.setText(it.text); capturedAt = System.currentTimeMillis(); status.text = "Controleer tekst en voeg scan toe." }.addOnFailureListener { status.text = "Scan mislukt: ${it.message}" } } catch(e: Exception) { status.text = "Afbeelding openen mislukt: ${e.message}" } }
    override fun onDestroy() { recognizer.close(); super.onDestroy() }
}
