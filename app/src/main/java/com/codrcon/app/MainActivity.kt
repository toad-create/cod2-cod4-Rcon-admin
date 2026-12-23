package com.codrcon.app

import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.charset.Charset
import java.util.Locale

data class ServerProfile(
    val name: String,
    val game: String,
    val ip: String,
    val port: String,
    val pass: String
)

data class MapEntry(
    val code: String,
    val displayName: String,
    val envTag: String,
    val primaryColor: Int,
    val accentColor: Int
)

class MainActivity : AppCompatActivity() {

    private lateinit var spServers: Spinner
    private lateinit var spGameType: Spinner
    private lateinit var etServerName: EditText
    private lateinit var etIp: EditText
    private lateinit var etPort: EditText
    private lateinit var etRconPass: EditText
    private lateinit var etCommand: EditText
    private lateinit var tvConsole: TextView
    private lateinit var playerListContainer: LinearLayout
    private lateinit var spMaps: Spinner
    private lateinit var spModes: Spinner
    private lateinit var ivMapPreview: ImageView

    private lateinit var btnLangHu: Button
    private lateinit var btnLangEn: Button
    private lateinit var btnDeleteServer: Button
    private lateinit var btnSave: Button
    private lateinit var btnStatus: Button
    private lateinit var btnRotate: Button
    private lateinit var btnFastRestart: Button
    private lateinit var btnMapRestart: Button
    private lateinit var tvMapSection: TextView
    private lateinit var btnSetMap: Button
    private lateinit var btnSetMode: Button
    private lateinit var tvPlayersHeader: TextView
    private lateinit var btnSend: Button

    private val serverProfiles = mutableListOf<ServerProfile>()
    private lateinit var serverAdapter: ArrayAdapter<String>
    private lateinit var mapAdapter: ArrayAdapter<String>
    private lateinit var modeAdapter: ArrayAdapter<String>

    private var currentLang = "hu"
    private var currentMapList = listOf<MapEntry>()

    private val cod2Maps = listOf(
        MapEntry("mp_toujane", "Toujane, Tunisia", "DESERT / URBAN", Color.parseColor("#8C6239"), Color.parseColor("#E6B87D")),
        MapEntry("mp_carentan", "Carentan, France", "NORMANDY TOWN", Color.parseColor("#4B5D44"), Color.parseColor("#A3B899")),
        MapEntry("mp_burgundy", "Burgundy, France", "VILLAGE", Color.parseColor("#5C4B3B"), Color.parseColor("#C7B299")),
        MapEntry("mp_matmata", "Matmata, Tunisia", "NORTH AFRICA", Color.parseColor("#9E7142"), Color.parseColor("#F2C98A")),
        MapEntry("mp_dawnville", "St. Mere Eglise", "NIGHT / TOWN", Color.parseColor("#2B3A4A"), Color.parseColor("#7FA3C7")),
        MapEntry("mp_trainstation", "Caen Trainstation", "RAILWAY", Color.parseColor("#3E444B"), Color.parseColor("#9AA5B1")),
        MapEntry("mp_breakout", "Villers-Bocage", "RUINS", Color.parseColor("#525848"), Color.parseColor("#B0B8A2"))
    )

    private val cod4Maps = listOf(
        MapEntry("mp_crash", "Crash", "HELI WRECK / DESERT", Color.parseColor("#7D5A3C"), Color.parseColor("#E0A96D")),
        MapEntry("mp_strike", "Strike", "MIDDLE EAST TOWN", Color.parseColor("#8A6B46"), Color.parseColor("#E8C48E")),
        MapEntry("mp_backlot", "Backlot", "CONSTRUCTION", Color.parseColor("#6E5844"), Color.parseColor("#D4B08C")),
        MapEntry("mp_crossfire", "Crossfire", "MAIN STREET", Color.parseColor("#7A6248"), Color.parseColor("#DFC09B")),
        MapEntry("mp_vacant", "Vacant", "RUSSIAN OFFICE", Color.parseColor("#394856"), Color.parseColor("#8DA7BE")),
        MapEntry("mp_shipment", "Shipment", "CONTAINERS", Color.parseColor("#2F4F4F"), Color.parseColor("#7FBFBF")),
        MapEntry("mp_overgrown", "Overgrown", "RURAL VALLEY", Color.parseColor("#3E5438"), Color.parseColor("#98BA8E")),
        MapEntry("mp_citystreets", "District", "MARKET STREETS", Color.parseColor("#6B533B"), Color.parseColor("#CFA87E"))
    )

    private val gameModes = listOf(
        "sd" to "Search & Destroy (sd)",
        "tdm" to "Team Deathmatch (tdm)",
        "dm" to "Free-for-All / DM (dm)",
        "ctf" to "Capture the Flag (ctf)",
        "dom" to "Domination (dom)",
        "hq" to "Headquarters (hq)",
        "sab" to "Sabotage (sab)"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupSpinners()
        loadLanguage()
        loadProfiles()
        applyLanguage()
        setupListeners()
    }

    private fun bindViews() {
        spServers = findViewById(R.id.spServers)
        spGameType = findViewById(R.id.spGameType)
        etServerName = findViewById(R.id.etServerName)
        etIp = findViewById(R.id.etIp)
        etPort = findViewById(R.id.etPort)
        etRconPass = findViewById(R.id.etRconPass)
        etCommand = findViewById(R.id.etCommand)
        tvConsole = findViewById(R.id.tvConsole)
        playerListContainer = findViewById(R.id.playerListContainer)
        spMaps = findViewById(R.id.spMaps)
        spModes = findViewById(R.id.spModes)
        ivMapPreview = findViewById(R.id.ivMapPreview)

        btnLangHu = findViewById(R.id.btnLangHu)
        btnLangEn = findViewById(R.id.btnLangEn)
        btnDeleteServer = findViewById(R.id.btnDeleteServer)
        btnSave = findViewById(R.id.btnSave)
        btnStatus = findViewById(R.id.btnStatus)
        btnRotate = findViewById(R.id.btnRotate)
        btnFastRestart = findViewById(R.id.btnFastRestart)
        btnMapRestart = findViewById(R.id.btnMapRestart)
        tvMapSection = findViewById(R.id.tvMapSection)
        btnSetMap = findViewById(R.id.btnSetMap)
        btnSetMode = findViewById(R.id.btnSetMode)
        tvPlayersHeader = findViewById(R.id.tvPlayersHeader)
        btnSend = findViewById(R.id.btnSend)
    }

    private fun setupSpinners() {
        serverAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, mutableListOf())
        serverAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spServers.adapter = serverAdapter

        val gamesAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, listOf("CoD 2", "CoD 4"))
        gamesAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spGameType.adapter = gamesAdapter

        mapAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, mutableListOf())
        mapAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spMaps.adapter = mapAdapter

        modeAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, gameModes.map { it.second })
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spModes.adapter = modeAdapter

        updateMapsForGame("CoD 2")
    }

    private fun updateMapsForGame(game: String) {
        currentMapList = if (game == "CoD 4") cod4Maps else cod2Maps
        mapAdapter.clear()
        mapAdapter.addAll(currentMapList.map { "${it.displayName} (${it.code})" })
        mapAdapter.notifyDataSetChanged()
        if (currentMapList.isNotEmpty()) {
            spMaps.setSelection(0)
            drawMapThumbnail(currentMapList[0], game)
        }
    }

    private fun drawMapThumbnail(entry: MapEntry, gameLabel: String) {
        val w = 330
        val h = 216
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                entry.primaryColor, Color.parseColor("#10141D"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, 255, 255, 255)
            strokeWidth = 2f
        }
        for (x in 0..w step 36) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h.toFloat(), gridPaint)
        for (y in 0..h step 36) canvas.drawLine(0f, y.toFloat(), w.toFloat(), y.toFloat(), gridPaint)

        val radarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = entry.accentColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
            alpha = 130
        }
        canvas.drawCircle(w * 0.78f, h * 0.45f, 52f, radarPaint)
        canvas.drawCircle(w * 0.78f, h * 0.45f, 26f, radarPaint)

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = entry.accentColor
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("$gameLabel • ${entry.envTag}", 18f, 38f, tagPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(entry.displayName, 18f, h - 52f, titlePaint)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.LTGRAY
            textSize = 22f
            typeface = Typeface.MONOSPACE
        }
        canvas.drawText(entry.code, 18f, h - 20f, codePaint)

        ivMapPreview.setImageBitmap(bmp)
    }

    private fun setupListeners() {
        btnLangHu.setOnClickListener { setLanguage("hu") }
        btnLangEn.setOnClickListener { setLanguage("en") }

        spGameType.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (view as? TextView)?.setTextColor(Color.WHITE)
                val selectedGame = if (position == 1) "CoD 4" else "CoD 2"
                updateMapsForGame(selectedGame)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spMaps.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (view as? TextView)?.setTextColor(Color.WHITE)
                if (position in currentMapList.indices) {
                    val gameLabel = if (spGameType.selectedItemPosition == 1) "CoD4" else "CoD2"
                    drawMapThumbnail(currentMapList[position], gameLabel)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spModes.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (view as? TextView)?.setTextColor(Color.WHITE)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spServers.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (view as? TextView)?.setTextColor(Color.WHITE)
                if (position in serverProfiles.indices) {
                    val p = serverProfiles[position]
                    etServerName.setText(p.name)
                    etIp.setText(p.ip)
                    etPort.setText(p.port)
                    etRconPass.setText(p.pass)
                    spGameType.setSelection(if (p.game == "CoD 4") 1 else 0)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnSave.setOnClickListener { saveCurrentProfile() }
        btnDeleteServer.setOnClickListener { deleteCurrentProfile() }

        btnStatus.setOnClickListener { runRcon("status", parsePlayers = true) }
        btnRotate.setOnClickListener { runRcon("map_rotate") }
        btnFastRestart.setOnClickListener { runRcon("fast_restart") }
        btnMapRestart.setOnClickListener { runRcon("map_restart") }

        btnSetMap.setOnClickListener {
            val pos = spMaps.selectedItemPosition
            if (pos in currentMapList.indices) {
                runRcon("map ${currentMapList[pos].code}")
            }
        }

        btnSetMode.setOnClickListener {
            val pos = spModes.selectedItemPosition
            if (pos in gameModes.indices) {
                val modeCode = gameModes[pos].first
                runRcon("g_gametype $modeCode")
            }
        }

        btnSend.setOnClickListener {
            val cmd = etCommand.text.toString().trim()
            if (cmd.isNotEmpty()) {
                runRcon(cmd)
                etCommand.text.clear()
            }
        }
    }

    private fun loadLanguage() {
        val prefs = getSharedPreferences("cod_rcon_v3", Context.MODE_PRIVATE)
        val defaultLang = if (Locale.getDefault().language == "hu") "hu" else "en"
        currentLang = prefs.getString("lang", defaultLang) ?: defaultLang
    }

    private fun setLanguage(lang: String) {
        currentLang = lang
        getSharedPreferences("cod_rcon_v3", Context.MODE_PRIVATE).edit().putString("lang", lang).apply()
        applyLanguage()
    }

    private fun t(hu: String, en: String): String = if (currentLang == "hu") hu else en

    private fun applyLanguage() {
        btnLangHu.setBackgroundColor(if (currentLang == "hu") Color.parseColor("#2B7DE9") else Color.parseColor("#262D3D"))
        btnLangEn.setBackgroundColor(if (currentLang == "en") Color.parseColor("#2B7DE9") else Color.parseColor("#262D3D"))

        btnDeleteServer.text = t("Törlés", "Delete")
        etServerName.hint = t("Szerver neve (pl. CoD2 TDM)", "Server name (e.g. CoD4 Promod)")
        etIp.hint = t("IP cím", "IP address")
        etRconPass.hint = t("RCON Jelszó", "RCON Password")
        btnSave.text = t("Szerver mentése / frissítése", "Save / Update Server")
        btnStatus.text = t("Status + Játékosok", "Status + Players")
        tvMapSection.text = t("Pálya és játékmód beállítása:", "Map & Game Mode Settings:")
        btnSetMap.text = t("Pálya indítása", "Load Map")
        btnSetMode.text = t("Mód váltása", "Set Mode")
        tvPlayersHeader.text = t("Online játékosok:", "Online Players:")
        etCommand.hint = t("Egyéni parancs (pl. say Sziasztok)...", "Custom command (e.g. say Hello)...")
        btnSend.text = t("Küldés", "Send")
        refreshSpinner()
    }

    private fun loadProfiles() {
        val prefs = getSharedPreferences("cod_rcon_v3", Context.MODE_PRIVATE)
        val raw = prefs.getString("profiles", "[]") ?: "[]"
        serverProfiles.clear()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            serverProfiles.add(
                ServerProfile(
                    obj.optString("name", "Server ${i + 1}"),
                    obj.optString("game", "CoD 2"),
                    obj.optString("ip", ""),
                    obj.optString("port", "28960"),
                    obj.optString("pass", "")
                )
            )
        }
        refreshSpinner()
    }

    private fun persistProfiles() {
        val arr = JSONArray()
        for (p in serverProfiles) {
            val obj = JSONObject()
            obj.put("name", p.name)
            obj.put("game", p.game)
            obj.put("ip", p.ip)
            obj.put("port", p.port)
            obj.put("pass", p.pass)
            arr.put(obj)
        }
        getSharedPreferences("cod_rcon_v3", Context.MODE_PRIVATE)
            .edit()
            .putString("profiles", arr.toString())
            .apply()
    }

    private fun refreshSpinner() {
        serverAdapter.clear()
        if (serverProfiles.isEmpty()) {
            serverAdapter.add(t("Új szerver hozzáadása...", "Add new server..."))
        } else {
            serverAdapter.addAll(serverProfiles.map { "[${it.game}] ${it.name} (${it.ip}:${it.port})" })
        }
        serverAdapter.notifyDataSetChanged()
    }

    private fun saveCurrentProfile() {
        val name = etServerName.text.toString().trim().ifEmpty { "CoD Server" }
        val game = if (spGameType.selectedItemPosition == 1) "CoD 4" else "CoD 2"
        val ip = etIp.text.toString().trim()
        val port = etPort.text.toString().trim().ifEmpty { "28960" }
        val pass = etRconPass.text.toString()

        if (ip.isEmpty()) {
            Toast.makeText(this, t("Add meg az IP címet!", "Enter IP address!"), Toast.LENGTH_SHORT).show()
            return
        }

        val existingIdx = serverProfiles.indexOfFirst { it.name == name }
        val profile = ServerProfile(name, game, ip, port, pass)
        if (existingIdx >= 0) {
            serverProfiles[existingIdx] = profile
        } else {
            serverProfiles.add(profile)
        }
        persistProfiles()
        refreshSpinner()
        val newPos = serverProfiles.indexOfFirst { it.name == name }
        if (newPos >= 0) spServers.setSelection(newPos)
        Toast.makeText(this, t("Szerver elmentve", "Server saved"), Toast.LENGTH_SHORT).show()
    }

    private fun deleteCurrentProfile() {
        val pos = spServers.selectedItemPosition
        if (pos in serverProfiles.indices) {
            serverProfiles.removeAt(pos)
            persistProfiles()
            refreshSpinner()
            etServerName.text.clear()
            etIp.text.clear()
            etPort.setText("28960")
            etRconPass.text.clear()
            Toast.makeText(this, t("Szerver törölve", "Server deleted"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun runRcon(command: String, parsePlayers: Boolean = false) {
        val ip = etIp.text.toString().trim()
        val port = etPort.text.toString().trim().toIntOrNull() ?: 28960
        val password = etRconPass.text.toString()

        if (ip.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, t("Add meg az IP címet és az RCON jelszót!", "Enter IP and RCON password!"), Toast.LENGTH_SHORT).show()
            return
        }

        tvConsole.text = "> $command\n${t("Küldés...", "Sending...")}"

        Thread {
            val result = sendUdpRcon(ip, port, password, command)
            runOnUiThread {
                tvConsole.text = "> $command\n\n$result"
                if (parsePlayers) {
                    renderPlayersFromStatus(result)
                }
            }
        }.start()
    }

    private fun renderPlayersFromStatus(statusText: String) {
        playerListContainer.removeAllViews()
        val lineRegex = Regex("^\\s*(\\d+)\\s+(-?\\d+)\\s+(\\d+)\\s+(?:\\S+\\s+)?(.+?)\\s+\\d+\\s+\\d+\\.\\d+\\s+\\d+.*$")
        var count = 0

        for (line in statusText.lines()) {
            val match = lineRegex.find(line) ?: continue
            val slotId = match.groupValues[1]
            val score = match.groupValues[2]
            val ping = match.groupValues[3]
            val name = match.groupValues[4].trim()
            count++

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(Color.parseColor("#1C212C"))
                setPadding(16, 10, 16, 10)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 6
                layoutParams = lp
            }

            val tvInfo = TextView(this).apply {
                text = "#$slotId  $name  (Score: $score | Ping: $ping)"
                setTextColor(Color.WHITE)
                textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnKick = Button(this).apply {
                text = "Kick"
                setBackgroundColor(Color.parseColor("#E09132"))
                setTextColor(Color.WHITE)
                textSize = 11f
                setOnClickListener { runRcon("clientkick $slotId") }
            }

            val btnBan = Button(this).apply {
                text = "Ban"
                setBackgroundColor(Color.parseColor("#D9534F"))
                setTextColor(Color.WHITE)
                textSize = 11f
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.leftMargin = 8
                layoutParams = lp
                setOnClickListener { runRcon("banClient $slotId") }
            }

            row.addView(tvInfo)
            row.addView(btnKick)
            row.addView(btnBan)
            playerListContainer.addView(row)
        }

        if (count == 0) {
            val emptyTv = TextView(this).apply {
                text = t("Nincs online játékos (nyomj a Status + Játékosok gombra).", "No online players (press Status + Players).")
                setTextColor(Color.parseColor("#8892A6"))
                textSize = 12f
            }
            playerListContainer.addView(emptyTv)
        }
    }

    private fun sendUdpRcon(ip: String, port: Int, pass: String, cmd: String): String {
        val latin1 = Charset.forName("ISO-8859-1")
        var socket: DatagramSocket? = null

        return try {
            val address = InetAddress.getByName(ip)
            socket = DatagramSocket()
            socket.soTimeout = 1500

            val outStream = ByteArrayOutputStream()
            outStream.write(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
            outStream.write("rcon $pass $cmd".toByteArray(latin1))
            val payload = outStream.toByteArray()

            val sendPacket = DatagramPacket(payload, payload.size, address, port)
            socket.send(sendPacket)

            val responseBuilder = StringBuilder()
            val buffer = ByteArray(4096)

            while (true) {
                try {
                    val receivePacket = DatagramPacket(buffer, buffer.size)
                    socket.receive(receivePacket)
                    val raw = String(receivePacket.data, 0, receivePacket.length, latin1)
                    val cleaned = raw.replace("\u00FF\u00FF\u00FF\u00FFprint\n", "")
                        .replace("\u00FF\u00FF\u00FF\u00FFprint", "")
                    responseBuilder.append(cleaned)
                } catch (_: SocketTimeoutException) {
                    break
                }
            }

            val finalOutput = responseBuilder.toString().replace(Regex("\\^[0-9]"), "")
            finalOutput.ifEmpty { t("(Parancs elküldve, nem érkezett válasz)", "(Command sent, no text response)") }

        } catch (e: Exception) {
            "${t("Hiba", "Error")}: ${e.localizedMessage}"
        } finally {
            socket?.close()
        }
    }
}
