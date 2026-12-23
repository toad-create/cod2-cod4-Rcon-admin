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
import kotlin.math.abs

data class ServerProfile(
    val name: String,
    val game: String,
    val ip: String,
    val port: String,
    val pass: String,
    val cachedMaps: List<String> = emptyList()
)

data class MapEntry(
    val code: String,
    val displayName: String,
    val envTag: String,
    val primaryColor: Int,
    val accentColor: Int,
    val fromServer: Boolean = false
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
    private lateinit var btnFetchMaps: Button
    private lateinit var btnSetMap: Button
    private lateinit var btnSetMode: Button
    private lateinit var btnLaunchMapAndMode: Button
    private lateinit var tvPlayersHeader: TextView
    private lateinit var btnSend: Button

    private val serverProfiles = mutableListOf<ServerProfile>()
    private lateinit var serverAdapter: ArrayAdapter<String>
    private lateinit var mapAdapter: ArrayAdapter<String>
    private lateinit var modeAdapter: ArrayAdapter<String>

    private var currentLang = "hu"
    private var currentMapList = listOf<MapEntry>()

    private val knownMapMeta = mapOf(
        // CoD 2
        "mp_toujane" to MapEntry("mp_toujane", "Toujane, Tunisia", "DESERT / URBAN", Color.parseColor("#8C6239"), Color.parseColor("#E6B87D")),
        "mp_carentan" to MapEntry("mp_carentan", "Carentan, France", "NORMANDY TOWN", Color.parseColor("#4B5D44"), Color.parseColor("#A3B899")),
        "mp_burgundy" to MapEntry("mp_burgundy", "Burgundy, France", "VILLAGE", Color.parseColor("#5C4B3B"), Color.parseColor("#C7B299")),
        "mp_matmata" to MapEntry("mp_matmata", "Matmata, Tunisia", "NORTH AFRICA", Color.parseColor("#9E7142"), Color.parseColor("#F2C98A")),
        "mp_dawnville" to MapEntry("mp_dawnville", "St. Mere Eglise", "NIGHT / TOWN", Color.parseColor("#2B3A4A"), Color.parseColor("#7FA3C7")),
        "mp_trainstation" to MapEntry("mp_trainstation", "Caen Trainstation", "RAILWAY", Color.parseColor("#3E444B"), Color.parseColor("#9AA5B1")),
        "mp_breakout" to MapEntry("mp_breakout", "Villers-Bocage", "RUINS", Color.parseColor("#525848"), Color.parseColor("#B0B8A2")),
        "mp_decoy" to MapEntry("mp_decoy", "El Alamein", "DESERT BASE", Color.parseColor("#8A6D43"), Color.parseColor("#E0C088")),
        "mp_downtown" to MapEntry("mp_downtown", "Moscow Downtown", "WINTER CITY", Color.parseColor("#3B4A59"), Color.parseColor("#9BB4CC")),
        "mp_farmhouse" to MapEntry("mp_farmhouse", "Beltot, France", "COUNTRYSIDE", Color.parseColor("#48593E"), Color.parseColor("#9EB590")),
        "mp_harbor" to MapEntry("mp_harbor", "Rostov Harbor", "DOCKS / WINTER", Color.parseColor("#334452"), Color.parseColor("#8CA6BD")),
        "mp_leningrad" to MapEntry("mp_leningrad", "Leningrad", "CITY RUINS", Color.parseColor("#444950"), Color.parseColor("#A2AAB5")),
        "mp_railyard" to MapEntry("mp_railyard", "Stalingrad Railyard", "INDUSTRIAL", Color.parseColor("#4A4642"), Color.parseColor("#B3ABA3")),
        "mp_rhine" to MapEntry("mp_rhine", "Wallendar, Germany", "RHINE RIVER", Color.parseColor("#3D4F49"), Color.parseColor("#91B0A6")),
        // CoD 4
        "mp_crash" to MapEntry("mp_crash", "Crash", "HELI WRECK / DESERT", Color.parseColor("#7D5A3C"), Color.parseColor("#E0A96D")),
        "mp_crash_snow" to MapEntry("mp_crash_snow", "Winter Crash", "WINTER / HOLIDAY", Color.parseColor("#2F485E"), Color.parseColor("#99C7EB")),
        "mp_strike" to MapEntry("mp_strike", "Strike", "MIDDLE EAST TOWN", Color.parseColor("#8A6B46"), Color.parseColor("#E8C48E")),
        "mp_backlot" to MapEntry("mp_backlot", "Backlot", "CONSTRUCTION", Color.parseColor("#6E5844"), Color.parseColor("#D4B08C")),
        "mp_crossfire" to MapEntry("mp_crossfire", "Crossfire", "MAIN STREET", Color.parseColor("#7A6248"), Color.parseColor("#DFC09B")),
        "mp_vacant" to MapEntry("mp_vacant", "Vacant", "RUSSIAN OFFICE", Color.parseColor("#394856"), Color.parseColor("#8DA7BE")),
        "mp_shipment" to MapEntry("mp_shipment", "Shipment", "CONTAINERS", Color.parseColor("#2F4F4F"), Color.parseColor("#7FBFBF")),
        "mp_overgrown" to MapEntry("mp_overgrown", "Overgrown", "RURAL VALLEY", Color.parseColor("#3E5438"), Color.parseColor("#98BA8E")),
        "mp_citystreets" to MapEntry("mp_citystreets", "District", "MARKET STREETS", Color.parseColor("#6B533B"), Color.parseColor("#CFA87E")),
        "mp_bog" to MapEntry("mp_bog", "Bog", "NIGHT SWAMP", Color.parseColor("#29382E"), Color.parseColor("#7AA387")),
        "mp_bloc" to MapEntry("mp_bloc", "Bloc", "PRIPYAT APARTMENTS", Color.parseColor("#3E454D"), Color.parseColor("#98A4B3")),
        "mp_broadcast" to MapEntry("mp_broadcast", "Broadcast", "TV STATION", Color.parseColor("#3B4D5E"), Color.parseColor("#8FB3D4")),
        "mp_cargoship" to MapEntry("mp_cargoship", "Wet Work", "RAIN / SHIP", Color.parseColor("#26394A"), Color.parseColor("#78A2C7")),
        "mp_convoy" to MapEntry("mp_convoy", "Ambush", "DESERT HIGHWAY", Color.parseColor("#856642"), Color.parseColor("#E3BF91")),
        "mp_countdown" to MapEntry("mp_countdown", "Countdown", "LAUNCH PAD", Color.parseColor("#424A52"), Color.parseColor("#9BA8B5")),
        "mp_creek" to MapEntry("mp_creek", "Creek", "FOREST RAVINE", Color.parseColor("#364D35"), Color.parseColor("#8AB588")),
        "mp_farm" to MapEntry("mp_farm", "Downpour", "RAINY FARM", Color.parseColor("#35473A"), Color.parseColor("#85A88F")),
        "mp_killhouse" to MapEntry("mp_killhouse", "Killhouse", "TRAINING WAREHOUSE", Color.parseColor("#594E3E"), Color.parseColor("#C4B299")),
        "mp_pipeline" to MapEntry("mp_pipeline", "Pipeline", "RAIL FACTORY", Color.parseColor("#3D464F"), Color.parseColor("#96A7B8")),
        "mp_showdown" to MapEntry("mp_showdown", "Showdown", "DESERT ARENA", Color.parseColor("#8C6843"), Color.parseColor("#E8C092"))
    )

    private val defaultCod2Codes = listOf("mp_toujane", "mp_carentan", "mp_burgundy", "mp_matmata", "mp_dawnville", "mp_trainstation", "mp_breakout")
    private val defaultCod4Codes = listOf("mp_crash", "mp_strike", "mp_backlot", "mp_crossfire", "mp_vacant", "mp_shipment", "mp_overgrown", "mp_citystreets")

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
        btnFetchMaps = findViewById(R.id.btnFetchMaps)
        btnSetMap = findViewById(R.id.btnSetMap)
        btnSetMode = findViewById(R.id.btnSetMode)
        btnLaunchMapAndMode = findViewById(R.id.btnLaunchMapAndMode)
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

        setMapCodes(defaultCod2Codes, fromServer = false)
    }

    private fun buildMapEntry(code: String, fromServer: Boolean): MapEntry {
        val cleanCode = code.lowercase(Locale.ROOT).trim()
        val known = knownMapMeta[cleanCode]
        if (known != null) {
            return known.copy(fromServer = fromServer)
        }
        val prettyName = cleanCode.removePrefix("mp_")
            .split("_")
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercaseChar() } }
            .ifEmpty { cleanCode }

        val hash = abs(cleanCode.hashCode())
        val hue = (hash % 360).toFloat()
        val primary = Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.48f))
        val accent = Color.HSVToColor(floatArrayOf(hue, 0.35f, 0.88f))

        return MapEntry(
            code = cleanCode,
            displayName = prettyName,
            envTag = if (fromServer) "SERVER / CUSTOM MAP" else "CUSTOM MAP",
            primaryColor = primary,
            accentColor = accent,
            fromServer = fromServer
        )
    }

    private fun setMapCodes(codes: List<String>, fromServer: Boolean) {
        currentMapList = codes.distinct().map { buildMapEntry(it, fromServer) }
        mapAdapter.clear()
        val prefix = if (fromServer) "* " else ""
        mapAdapter.addAll(currentMapList.map { "$prefix${it.displayName} (${it.code})" })
        mapAdapter.notifyDataSetChanged()
        if (currentMapList.isNotEmpty()) {
            spMaps.setSelection(0)
            val gameLabel = if (spGameType.selectedItemPosition == 1) "CoD4" else "CoD2"
            drawMapThumbnail(currentMapList[0], gameLabel)
        }
    }

    private fun drawMapThumbnail(entry: MapEntry, gameLabel: String) {
        val w = 345
        val h = 228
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
            alpha = 135
        }
        canvas.drawCircle(w * 0.78f, h * 0.45f, 52f, radarPaint)
        canvas.drawCircle(w * 0.78f, h * 0.45f, 26f, radarPaint)

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = entry.accentColor
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val sourceTag = if (entry.fromServer) "SERVER" else gameLabel
        canvas.drawText("$sourceTag - ${entry.envTag}", 18f, 38f, tagPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(entry.displayName, 18f, h - 54f, titlePaint)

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
                val serverPos = spServers.selectedItemPosition
                val cached = if (serverPos in serverProfiles.indices) serverProfiles[serverPos].cachedMaps else emptyList()
                if (cached.isNotEmpty()) {
                    setMapCodes(cached, fromServer = true)
                } else {
                    val defaults = if (position == 1) defaultCod4Codes else defaultCod2Codes
                    setMapCodes(defaults, fromServer = false)
                }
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
                    if (p.cachedMaps.isNotEmpty()) {
                        setMapCodes(p.cachedMaps, fromServer = true)
                    } else {
                        setMapCodes(if (p.game == "CoD 4") defaultCod4Codes else defaultCod2Codes, fromServer = false)
                    }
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

        btnFetchMaps.setOnClickListener { fetchMapsFromServer() }

        btnSetMap.setOnClickListener {
            val pos = spMaps.selectedItemPosition
            if (pos in currentMapList.indices) {
                runRcon("map ${currentMapList[pos].code}")
            }
        }

        btnSetMode.setOnClickListener {
            val pos = spModes.selectedItemPosition
            if (pos in gameModes.indices) {
                runRcon("g_gametype ${gameModes[pos].first}")
            }
        }

        btnLaunchMapAndMode.setOnClickListener {
            val mapPos = spMaps.selectedItemPosition
            val modePos = spModes.selectedItemPosition
            if (mapPos in currentMapList.indices && modePos in gameModes.indices) {
                val mapCode = currentMapList[mapPos].code
                val modeCode = gameModes[modePos].first
                runRconSequence(listOf("g_gametype $modeCode", "map $mapCode"))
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

    private fun runRconSequence(commands: List<String>) {
        val ip = etIp.text.toString().trim()
        val port = etPort.text.toString().trim().toIntOrNull() ?: 28960
        val password = etRconPass.text.toString()

        if (ip.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, t("Add meg az IP címet és az RCON jelszót!", "Enter IP and RCON password!"), Toast.LENGTH_SHORT).show()
            return
        }

        tvConsole.text = "> ${commands.joinToString(" ; ")}\n${t("Küldés...", "Sending...")}"

        Thread {
            val logs = StringBuilder()
            for (cmd in commands) {
                val res = sendUdpRcon(ip, port, password, cmd)
                logs.append("> $cmd\n$res\n\n")
                Thread.sleep(250)
            }
            runOnUiThread {
                tvConsole.text = logs.toString().trim()
            }
        }.start()
    }

    private fun fetchMapsFromServer() {
        val ip = etIp.text.toString().trim()
        val port = etPort.text.toString().trim().toIntOrNull() ?: 28960
        val password = etRconPass.text.toString()

        if (ip.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, t("Add meg az IP címet és az RCON jelszót!", "Enter IP and RCON password!"), Toast.LENGTH_SHORT).show()
            return
        }

        tvConsole.text = t("Pályák kiolvasása a szerverből (sv_mapRotation + dir maps/mp)...", "Fetching maps from server (sv_mapRotation + dir maps/mp)...")

        Thread {
            val rotResp = sendUdpRcon(ip, port, password, "sv_mapRotation")
            val rotCurrentResp = sendUdpRcon(ip, port, password, "sv_mapRotationCurrent")
            val dirResp = sendUdpRcon(ip, port, password, "dir maps/mp")

            val combined = "$rotResp\n$rotCurrentResp\n$dirResp"
            val mapRegex = Regex("\\b(mp_[a-zA-Z0-9_-]+)\\b")
            val foundMaps = mapRegex.findAll(combined)
                .map { it.groupValues[1].lowercase(Locale.ROOT) }
                .distinct()
                .toList()

            runOnUiThread {
                if (foundMaps.isNotEmpty()) {
                    setMapCodes(foundMaps, fromServer = true)
                    val srvPos = spServers.selectedItemPosition
                    if (srvPos in serverProfiles.indices) {
                        serverProfiles[srvPos] = serverProfiles[srvPos].copy(cachedMaps = foundMaps)
                        persistProfiles()
                    }
                    tvConsole.text = "${t("Beolvasott pályák", "Fetched maps")} (${foundMaps.size}):\n${foundMaps.joinToString(", ")}\n\n--- RCON ---\n$rotResp\n$dirResp"
                    Toast.makeText(this, "${foundMaps.size} ${t("pálya betöltve a szerverről!", "maps loaded from server!")}", Toast.LENGTH_SHORT).show()
                } else {
                    tvConsole.text = "${t("Nem sikerült pályát kiolvasni. Szerver válasza:", "No maps detected. Server response:")}\n\n$combined"
                    Toast.makeText(this, t("Nem található pálya a válaszban", "No maps found in response"), Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun loadLanguage() {
        val prefs = getSharedPreferences("cod_rcon_v6", Context.MODE_PRIVATE)
        val defaultLang = if (Locale.getDefault().language == "hu") "hu" else "en"
        currentLang = prefs.getString("lang", defaultLang) ?: defaultLang
    }

    private fun setLanguage(lang: String) {
        currentLang = lang
        getSharedPreferences("cod_rcon_v6", Context.MODE_PRIVATE).edit().putString("lang", lang).apply()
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
        tvMapSection.text = t("Pályák és játékmód:", "Maps & Game Mode:")
        btnFetchMaps.text = t("Pályák lekérése", "Fetch Maps")
        btnSetMap.text = t("Csak pálya indítása", "Load Map Only")
        btnSetMode.text = t("Csak mód", "Mode Only")
        btnLaunchMapAndMode.text = t("Mód + Pálya indítása együtt", "Launch Mode + Map Together")
        tvPlayersHeader.text = t("Online játékosok:", "Online Players:")
        etCommand.hint = t("Egyéni parancs (pl. say Sziasztok)...", "Custom command (e.g. say Hello)...")
        btnSend.text = t("Küldés", "Send")
        refreshSpinner()
    }

    private fun loadProfiles() {
        val prefs = getSharedPreferences("cod_rcon_v6", Context.MODE_PRIVATE)
        val raw = prefs.getString("profiles", "[]") ?: "[]"
        serverProfiles.clear()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val mapsArr = obj.optJSONArray("cachedMaps")
            val cached = mutableListOf<String>()
            if (mapsArr != null) {
                for (m in 0 until mapsArr.length()) {
                    cached.add(mapsArr.getString(m))
                }
            }
            serverProfiles.add(
                ServerProfile(
                    obj.optString("name", "Server ${i + 1}"),
                    obj.optString("game", "CoD 2"),
                    obj.optString("ip", ""),
                    obj.optString("port", "28960"),
                    obj.optString("pass", ""),
                    cached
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
            val mapsArr = JSONArray()
            p.cachedMaps.forEach { mapsArr.put(it) }
            obj.put("cachedMaps", mapsArr)
            arr.put(obj)
        }
        getSharedPreferences("cod_rcon_v6", Context.MODE_PRIVATE)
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
        val existingMaps = if (existingIdx >= 0) serverProfiles[existingIdx].cachedMaps else emptyList()
        val profile = ServerProfile(name, game, ip, port, pass, existingMaps)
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
