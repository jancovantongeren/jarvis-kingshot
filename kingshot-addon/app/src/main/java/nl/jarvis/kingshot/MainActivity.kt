package nl.jarvis.kingshot

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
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
 private lateinit var category: Spinner
 private val scans = JSONArray()
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32,64,32,32) }
  layout.addView(TextView(this).apply { text = "JARVIS Kingshot Intelligence v0.1"; textSize = 23f })
  status = TextView(this).apply { text = "Selecteer een Kingshot-screenshot. Alles blijft lokaal tot je deelt." }; layout.addView(status)
  category = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Helden", "Troepen", "Gear", "Battle report", "Rally", "Overig")) }; layout.addView(category)
  fun button(label: String, action: () -> Unit) { layout.addView(Button(this).apply { text = label; setOnClickListener { action() } }) }
  button("Screenshot selecteren") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 1) }
  output = EditText(this).apply { hint = "Controleer en corrigeer de herkende tekst"; gravity = 48; minLines = 5 }; layout.addView(output, LinearLayout.LayoutParams(-1,0,1f))
  button("Scan toevoegen") { if(output.text.isNotBlank()) { scans.put(JSONObject().put("category",category.selectedItem.toString()).put("captured_at_ms",System.currentTimeMillis()).put("text",output.text.toString())); output.setText(""); status.text = "${scans.length()} scans in deze sessie" } }
  button("JSON delen") { val data = JSONObject().put("schema_version",1).put("scans",scans).toString(2); startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,data) },"Deel accountgegevens")) }
  setContentView(layout)
 }
 override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) { super.onActivityResult(requestCode,resultCode,data); if(requestCode == 1 && resultCode == RESULT_OK) data?.data?.let { scan(it) } }
 private fun scan(uri: Uri) { status.text = "Tekst herkennen…"; try { recognizer.process(InputImage.fromFilePath(this,uri)).addOnSuccessListener { output.setText(it.text); status.text = "Controleer tekst en voeg scan toe." }.addOnFailureListener { status.text = "Scan mislukt: ${it.message}" } } catch(e: Exception) { status.text = "Afbeelding openen mislukt: ${e.message}" } }
 override fun onDestroy() { recognizer.close(); super.onDestroy() }
}
