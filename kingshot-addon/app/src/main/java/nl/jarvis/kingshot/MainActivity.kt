package nl.jarvis.kingshot

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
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
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private lateinit var output: EditText
    private lateinit var status: TextView
    private lateinit var liveStatus: TextView
    private lateinit var category: Spinner
    private var scans = JSONArray()
    private var capturedAt = 0L
    private val prefs by lazy { getSharedPreferences("jarvis_reviewed", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scans = try { JSONArray(prefs.getString("scans", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val scroll = ScrollView(this).apply { fitsSystemWindows = true; isFillViewport = true }
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32,64,32,48) }
        layout.addView(TextView(this).apply { text = "JARVIS Kingshot Intelligence v0.2"; textSize = 23f })
        status = TextView(this).apply { text = "Alle scans blijven lokaal totdat je ze zelf deelt." }; layout.addView(status)
        liveStatus = TextView(this); layout.addView(liveStatus)
        fun button(label: String, action: () -> Unit) { layout.addView(Button(this).apply { text = label; setOnClickListener { action() } }) }
        button("Start live scan") { askCapture() }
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
                output.setText(""); capturedAt = 0; status.text = "${scans.length()} goedgekeurde scans lokaal opgeslagen."
            }
        }
        button("JSON delen") {
            val data = JSONObject().put("schema_version",1).put("scans",scans).toString(2)
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,data) },"Deel gecontroleerde accountgegevens"))
        }
        button("Wis alle lokale scans") {
            if (CaptureService.running) { status.text = "Stop eerst de live scan."; return@button }
            AlertDialog.Builder(this).setTitle("Alle scans wissen?").setMessage("Concepten en goedgekeurde tekst worden lokaal verwijderd.")
                .setNegativeButton("Annuleren", null).setPositiveButton("Wissen") { _, _ -> LiveScans.clear(this); scans = JSONArray(); prefs.edit().remove("scans").apply(); output.setText(""); capturedAt = 0; updateLive(); status.text = "Lokale scans gewist." }.show()
        }
        scroll.addView(layout); setContentView(scroll)
        updateLive()
    }
    private fun updateLive() { liveStatus.text = "${CaptureService.message}\n${LiveScans.read(this).length()} live conceptscans · ${scans.length()} goedgekeurd" }
    override fun onResume() { super.onResume(); if (::liveStatus.isInitialized) updateLive() }
    private fun askCapture() {
        if (CaptureService.running) { updateLive(); return }
        if (Build.VERSION.SDK_INT < 34) { status.text = "Live scan vereist Android 14 of hoger. Gebruik anders een screenshot."; return }
        AlertDialog.Builder(this).setTitle("Kingshot live scannen")
            .setMessage("Kies in het Android-venster uitsluitend Eén app en selecteer Kingshot. Kies niet het hele scherm. Elke 5 seconden wordt lokaal tekst herkend. Geen afbeeldingen opgeslagen of online verstuurd. Stop via de melding of deze app; na 10 minuten stopt de sessie automatisch.")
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
