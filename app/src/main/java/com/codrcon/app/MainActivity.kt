package com.codrcon.app

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.charset.Charset

class MainActivity : AppCompatActivity() {

    private lateinit var etIp: EditText
    private lateinit var etPort: EditText
    private lateinit var etRconPass: EditText
    private lateinit var etSlotId: EditText
    private lateinit var etCommand: EditText
    private lateinit var tvConsole: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etIp = findViewById(R.id.etIp)
        etPort = findViewById(R.id.etPort)
        etRconPass = findViewById(R.id.etRconPass)
        etSlotId = findViewById(R.id.etSlotId)
        etCommand = findViewById(R.id.etCommand)
        tvConsole = findViewById(R.id.tvConsole)

        loadSettings()

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            saveSettings()
            Toast.makeText(this, "Szerver adatok elmentve", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStatus).setOnClickListener { runRcon("status") }
        findViewById<Button>(R.id.btnRotate).setOnClickListener { runRcon("map_rotate") }
        findViewById<Button>(R.id.btnFastRestart).setOnClickListener { runRcon("fast_restart") }
        findViewById<Button>(R.id.btnMapRestart).setOnClickListener { runRcon("map_restart") }

        findViewById<Button>(R.id.btnKick).setOnClickListener {
            val id = etSlotId.text.toString().trim()
            if (id.isNotEmpty()) runRcon("clientkick $id")
        }

        findViewById<Button>(R.id.btnBan).setOnClickListener {
            val id = etSlotId.text.toString().trim()
            if (id.isNotEmpty()) runRcon("banClient $id")
        }

        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val cmd = etCommand.text.toString().trim()
            if (cmd.isNotEmpty()) {
                runRcon(cmd)
                etCommand.text.clear()
            }
        }
    }

    private fun saveSettings() {
        val prefs = getSharedPreferences("cod_rcon_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("ip", etIp.text.toString().trim())
            .putString("port", etPort.text.toString().trim())
            .putString("pass", etRconPass.text.toString())
            .apply()
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("cod_rcon_prefs", Context.MODE_PRIVATE)
        etIp.setText(prefs.getString("ip", ""))
        etPort.setText(prefs.getString("port", "28960"))
        etRconPass.setText(prefs.getString("pass", ""))
    }

    private fun runRcon(command: String) {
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
            }
        }.start()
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
