
package com.sasuke.ai

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private val bg = Color.rgb(9, 10, 18)
    private val panel = Color.rgb(22, 23, 35)
    private val red = Color.rgb(255, 51, 79)

    private lateinit var messages: LinearLayout
    private lateinit var input: EditText
    private lateinit var tts: TextToSpeech

    private val prefs by lazy {
        getSharedPreferences("sasuke_data", MODE_PRIVATE)
    }

    private val history = mutableListOf<Pair<String, String>>()

    private val notes = mutableListOf<String>()
    private val tasks = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        notes.addAll(
            prefs.getString("notes", "")!!
                .split("\n").filter { it.isNotBlank() }
        )

        tasks.addAll(
            prefs.getString("tasks", "")!!
                .split("\n").filter { it.isNotBlank() }
        )

        buildScreen()
        addMessage("SASUKE", "I'm online! Welcome back.")
    }

    private fun buildScreen() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 12)
            setBackgroundColor(bg)
        }

        val title = TextView(this).apply {
            text = "S A S U K E   A I"
            textSize = 24f
            setTextColor(red)
            setPadding(4, 12, 4, 4)
        }

        outer.addView(title)

        val subtitle = TextView(this).apply {
            text = "YOUR PERSONAL ANDROID ASSISTANT"
            textSize = 10f
            setTextColor(Color.LTGRAY)
        }

        outer.addView(subtitle)

        val scroll = ScrollView(this)
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 16, 0, 12)
        }

        scroll.addView(messages)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        listOf("Tools", "Notes", "Tasks", "AI").forEach { name ->
            val button = Button(this).apply {
                text = name
                setOnClickListener { openSection(name) }
            }
            tools.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        }

        outer.addView(tools)

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        input = EditText(this).apply {
            hint = "Message Sasuke..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setSingleLine(true)
            setBackgroundColor(panel)
        }

        composer.addView(input, LinearLayout.LayoutParams(0, 55, 1f))

        val mic = Button(this).apply {
            text = "🎙"
            setOnClickListener { listen() }
        }

        composer.addView(mic)

        val send = Button(this).apply {
            text = "SEND"
            setTextColor(Color.WHITE)
            setBackgroundColor(red)
            setOnClickListener { sendMessage() }
        }

        composer.addView(send)
        outer.addView(composer)

        setContentView(outer)
    }

    private fun addMessage(who: String, message: String): TextView {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 10, 14, 10)
            setBackgroundColor(panel)
        }

        val heading = TextView(this).apply {
            text = who
            textSize = 11f
            setTextColor(red)
        }

        val body = TextView(this).apply {
            text = message
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 6, 0, 0)
        }

        card.addView(heading)
        card.addView(body)

        val params = LinearLayout.LayoutParams(-1, -2)
        params.bottomMargin = 10
        messages.addView(card, params)
        return body
    }

    private fun sendMessage() {
        val question = input.text.toString().trim()
        if (question.isEmpty()) return

        input.setText("")
        addMessage("YOU", question)

        val local = respond(question)
        if (local != null) {
            addMessage("SASUKE", local)
            speak(local)
        } else if (prefs.getString("ai_key", "").isNullOrBlank()) {
            val msg = "I can't answer that offline. Tap AI at the bottom and add your free Gemini API key to turn on my AI brain."
            addMessage("SASUKE", msg)
            speak(msg)
        } else {
            val body = addMessage("SASUKE", "Thinking...")
            askGemini(question) { reply ->
                body.text = reply
                speak(reply)
            }
        }

        val keyboard = getSystemService(
            Context.INPUT_METHOD_SERVICE
        ) as InputMethodManager

        keyboard.hideSoftInputFromWindow(input.windowToken, 0)
    }

    private fun respond(raw: String): String? {
        val q = raw.lowercase(Locale.getDefault())

        return when {
            q in listOf("hi", "hello", "hey", "wake up sasuke") ->
                "I'm here. What should we do?"

            "time" in q ->
                "The time is " +
                SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())

            "date" in q ->
                "Today is " +
                SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()).format(Date())

            q == "help" ->
                "Try time, date, calculate 12*8, open notes, open tasks or open tools."

            q.startsWith("calculate ") || q.startsWith("calc ") ->
                calculate(raw.substringAfter(" ").trim())
                    ?: "Try a simple calculation like 12*8."

            q.startsWith("save note ") -> {
                notes.add(raw.substringAfter("save note "))
                saveData()
                "Your note has been saved."
            }

            "open notes" in q -> {
                openSection("Notes")
                "Opening notes."
            }

            "open tasks" in q -> {
                openSection("Tasks")
                "Opening tasks."
            }

            "open tools" in q -> {
                openSection("Tools")
                "Opening tools."
            }

            else -> null
        }
    }

    private fun speak(text: String) {
        if (::tts.isInitialized) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply")
        }
    }

    private fun askGemini(question: String, onDone: (String) -> Unit) {
        val key = prefs.getString("ai_key", "").orEmpty().trim()
        val model = prefs.getString("ai_model", DEFAULT_MODEL).orEmpty().trim()
            .ifBlank { DEFAULT_MODEL }

        history.add("user" to question)
        while (history.size > 12) {
            history.removeAt(0)
            history.removeAt(0)
        }
        val turns = history.toList()

        Thread {
            var reply: String
            var ok = false
            try {
                val contents = JSONArray()
                turns.forEachIndexed { i, (role, text) ->
                    val sent = if (i == 0) PERSONA + "\n\n" + text else text
                    contents.put(
                        JSONObject()
                            .put("role", role)
                            .put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", sent))
                            )
                    )
                }
                val payload = JSONObject().put("contents", contents).toString()

                val conn = URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/" +
                        model + ":generateContent"
                ).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 15000
                conn.readTimeout = 40000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                conn.outputStream.use { it.write(payload.toByteArray()) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()

                if (code in 200..299) {
                    val parts = JSONObject(raw).getJSONArray("candidates")
                        .getJSONObject(0).getJSONObject("content")
                        .getJSONArray("parts")
                    val sb = StringBuilder()
                    for (i in 0 until parts.length()) {
                        sb.append(parts.getJSONObject(i).optString("text"))
                    }
                    reply = sb.toString().trim()
                    if (reply.isEmpty()) {
                        reply = "I got an empty answer. Try rephrasing."
                    } else {
                        ok = true
                    }
                } else {
                    val detail = try {
                        JSONObject(raw).getJSONObject("error").getString("message")
                    } catch (e: Exception) {
                        ""
                    }
                    reply = when (code) {
                        400, 401, 403 ->
                            "Google rejected the request. Check your API key and model name in AI settings. $detail"
                        404 ->
                            "That model name wasn't found. Check the model name in AI settings."
                        429 ->
                            "Free-tier limit reached. Wait a bit and try again."
                        else -> "AI error ($code). $detail"
                    }.trim()
                }
            } catch (e: Exception) {
                reply = "I couldn't reach the AI. Check your internet connection."
            }

            runOnUiThread {
                if (ok) {
                    history.add("model" to reply)
                } else if (history.isNotEmpty() && history.last().first == "user") {
                    history.removeAt(history.size - 1)
                }
                onDone(reply)
            }
        }.start()
    }

    private fun showAiSettings() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 0)
        }
        val hasKey = !prefs.getString("ai_key", "").isNullOrBlank()

        val keyField = EditText(this).apply {
            hint = if (hasKey) "Key saved. Paste a new one to replace" else "Paste Gemini API key"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val modelField = EditText(this).apply {
            hint = "Model name"
            setText(prefs.getString("ai_model", DEFAULT_MODEL))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setSingleLine(true)
        }
        box.addView(keyField)
        box.addView(modelField)

        AlertDialog.Builder(this)
            .setTitle("AI brain (Gemini)")
            .setMessage("Get a free key at aistudio.google.com. It is stored only on this phone.")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val editor = prefs.edit()
                val k = keyField.text.toString().trim()
                if (k.isNotEmpty()) editor.putString("ai_key", k)
                val m = modelField.text.toString().trim()
                editor.putString("ai_model", m.ifBlank { DEFAULT_MODEL })
                editor.apply()
                addMessage("SASUKE", "AI settings saved.")
            }
            .setNeutralButton("Remove key") { _, _ ->
                prefs.edit().remove("ai_key").apply()
                history.clear()
                addMessage("SASUKE", "API key removed.")
            }
            .setNegativeButton("Close", null)
            .show()
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        const val PERSONA =
            "You are SASUKE, a concise, helpful personal assistant on an Android phone. " +
                "Keep answers short and easy to read aloud."
    }

    private fun calculate(expression: String): String? {
        val match = Regex(
            """^(-?\d+(?:\.\d+)?)([+\-*/])(-?\d+(?:\.\d+)?)$"""
        ).matchEntire(expression.replace(" ", "")) ?: return null

        val a = match.groupValues[1].toDouble()
        val b = match.groupValues[3].toDouble()

        val result = when (match.groupValues[2]) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b == 0.0) return "Cannot divide by zero." else a / b
            else -> return null
        }

        return "Answer: $result"
    }

    private fun listen() {
        try {
            val intent = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    Locale.getDefault()
                )
                putExtra(
                    RecognizerIntent.EXTRA_PROMPT,
                    "Speak to Sasuke"
                )
            }

            startActivityForResult(intent, 101)

        } catch (e: Exception) {
            addMessage("SASUKE", "Speech recognition is unavailable.")
        }
    }

    @Deprecated("Compatibility with older Android versions")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 101 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS
            )?.firstOrNull()

            if (!spoken.isNullOrBlank()) {
                input.setText(spoken)
                sendMessage()
            }
        }
    }

    private fun openSection(section: String) {
        when (section) {
            "Tools" -> AlertDialog.Builder(this)
                .setTitle("SASUKE TOOLS")
                .setItems(arrayOf("Time", "Date", "Study timer")) { _, which ->
                    val result = when (which) {
                        0 -> SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                        1 -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                        else -> "Set a 25-minute timer using your phone Clock app."
                    }
                    addMessage("SASUKE", result)
                }.show()

            "AI" -> showAiSettings()

            "Notes" -> showList("Notes", notes)
            "Tasks" -> showList("Tasks", tasks)
        }
    }

    private fun showList(title: String, list: MutableList<String>) {
        val field = EditText(this).apply {
            hint = "Add new item"
            setTextColor(Color.WHITE)
        }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(field)
            .setPositiveButton("Save") { _, _ ->
                val value = field.text.toString().trim()
                if (value.isNotEmpty()) {
                    list.add(value)
                    saveData()
                    addMessage("SASUKE", "$title item saved.")
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun saveData() {
        prefs.edit()
            .putString("notes", notes.joinToString("\n"))
            .putString("tasks", tasks.joinToString("\n"))
            .apply()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.getDefault()
        }
    }

    override fun onDestroy() {
        if (::tts.isInitialized) tts.shutdown()
        super.onDestroy()
    }
}
