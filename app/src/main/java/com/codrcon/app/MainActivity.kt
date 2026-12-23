package com.codrcon.app

import android.content.Context
import android.graphics.Color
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

data class ServerProfile(
    val name: String,
    val ip: String,
    val port: String,
    val pass: String
)

class MainActivity : AppCompatActivity() {

    private lateinit var spServers: Spinner
    private lateinit var etServerName: EditText
    private lateinit var etIp: EditText
    private lateinit var etPort: EditText
    private lateinit var etRconPass: EditText
    private lateinit var etCommand: EditText
    private lateinit var tvConsole: TextView
    private lateinit var playerListContainer: LinearLayout

    private val serverProfiles = mutableListOf<ServerProfile>()
    private lateinit var spinnerAdapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        spServers = findViewById(R.id.spServers)
        etServerName = findViewById(R.id.etServerName)
        etIp = findViewById(R.id.etIp)
        etPort = findViewById(R.id.etPort)
        etRconPass = findViewById(R.id.etRconPass)
        etCommand = findViewById(R.id.etCommand)
        tvConsole = findViewById(R.id.tvConsole)
        playerListContainer = findViewById(R.id.playerListContainer)

        spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, mutableListOf())
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spServers.adapter = spinnerAdapter

        loadProfiles()

        spServers.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (view as? TextView)?.setTextColor(Color.WHITE)
                if (position in serverProfiles.indices) {
                    val p = serverProfiles[position]
                    etServerName.setText(p.name)
                    etIp.setText(p.ip)
                    etPort.setText(p.port)
                    etRconPass.setText(p.pass)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener { saveCurrentProfile() }
        findViewById<Button>(R.id.btnDeleteServer).setOnClickListener { deleteCurrentProfile() }

        findViewById<Button>(R.id.btnStatus).setOnClickListener { runRcon("status", parsePlayers = true) }
        findViewById<Button>(R.id.btnRotate).setOnClickListener { runRcon("map_rotate") }
        findViewById<Button>(R.id.btnFastRestart).setOnClickListener { runRcon("fast_restart") }
        findViewById<Button>(R.id.btnMapRestart).setOnClickListener { runRcon("map_restart") }

        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val cmd = etCommand.text.toString().trim()
            if (cmd.isNotEmpty()) {
                runRcon(cmd)
                etCommand.text.clear()
            }
        }
    }

    private fun loadProfiles() {
        val prefs = getSharedPreferences("cod_rcon_multi", Context.MODE_PRIVATE)
        val raw = prefs.getString("profiles", "[]") ?: "[]"
        serverProfiles.clear()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            serverProfiles.add(
                ServerProfile(
                    obj.optString("name", "Szerver ${i + 1}"),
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
            obj.put("ip", p.ip)
            obj.put("port", p.port)
            obj.put("pass", p.pass)
            arr.put(obj)
        }
        getSharedPreferences("cod_rcon_multi", Context.MODE_PRIVATE)
            .edit()
            .putString("profiles", arr.toString())
            .apply()
    }

    private fun refreshSpinner() {
        spinnerAdapter.clear()
        if (serverProfiles.isEmpty()) {
            spinnerAdapter.add("Új szerver...")
        } else {
            spinnerAdapter.addAll(serverProfiles.map { "${it.name} (${it.ip}:${it.port})" })
        }
        spinnerAdapter.notifyDataSetChanged()
    }

    private fun saveCurrentProfile() {
        val name = etServerName.text.toString().trim().ifEmpty { "CoD Szerver" }
        val ip = etIp.text.toString().trim()
        val port = etPort.text.toString().trim().ifEmpty { "28960" }
        val pass = etRconPass.text.toString()

        if (ip.isEmpty()) {
            Toast.makeText(this, "Add meg az IP címet!", Toast.LENGTH_SHORT).show()
            return
        }

        val existingIdx = serverProfiles.indexOfFirst { it.name == name }
        val profile = ServerProfile(name, ip, port, pass)
        if (existingIdx >= 0) {
            serverProfiles[existingIdx] = profile
        } else {
            serverProfiles.add(profile)
        }
        persistProfiles()
        refreshSpinner()
        val newPos = serverProfiles.indexOfFirst { it.name == name }
        if (newPos >= 0) spServers.setSelection(newPos)
        Toast.makeText(this, "Szerver mentve", Toast.LENGTH_SHORT).show()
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
            Toast.makeText(this, "Szerver törölve", Toast.LENGTH_SHORT).show()
        }
    }

    private fun runRcon(command: String, parsePlayers: Boolean = false) {
        val ip = etIp.text.toString().trim()
        val port = etPort.text.toString().trim().toIntOrNull() ?: 28960
        val password = etRconPass.text.toString()

        if (ip.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Add meg az IP címet és az RCON jelszót!", Toast.LENGTH_SHORT).show()
            return
        }

        tvConsole.text = "> $command\nKüldés..."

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
                text = "Nincs online játékos (vagy nincs érvényes status válasz)."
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
            finalOutput.ifEmpty { "(Parancs elküldve, nem érkezett szöveges válasz)" }

        } catch (e: Exception) {
            "Hiba: ${e.localizedMessage}"
        } finally {
            socket?.close()
        }
    }
}
