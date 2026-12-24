package com.example.peskit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.peskit.databinding.ActivityMainBinding
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var sourceUri: Uri? = null
    private var binUri: Uri? = null
    private var outputUri: Uri? = null
    private val cancelled = AtomicBoolean(false)

    private val pickSource = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        sourceUri = uri
        binding.etSource.setText(uri.toString())
        appendLog("Sumber dipilih: $uri")
    }

    private val pickBin = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        binUri = uri
        binding.etBin.setText(uri.toString())
        appendLog("Berkas .bin dipilih: $uri")
    }

    private val createOutput = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri ?: return@registerForActivityResult
        outputUri = uri
        binding.etOutput.setText(uri.toString())
        appendLog("Hasil disiapkan: $uri")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnPickSource.setOnClickListener { pickSource.launch(arrayOf("*/*")) }
        binding.btnPickBin.setOnClickListener { pickBin.launch(arrayOf("*/*")) }
        binding.btnPickOutput.setOnClickListener { createOutput.launch("hasil_patched.img") }

        binding.btnCancel.setOnClickListener {
            cancelled.set(true)
            appendLog("Permintaan batal dikirim...")
        }

        binding.btnProcess.setOnClickListener {
            val src = sourceUri
            val bin = binUri
            val out = outputUri
            if (src == null || bin == null || out == null) {
                appendLog("Pilih berkas sumber, .bin pengganti, dan berkas hasil dulu.")
                return@setOnClickListener
            }

            cancelled.set(false)
            binding.btnProcess.isEnabled = false
            binding.progressBar.progress = 0
            binding.tvPercent.text = "0%"
            binding.tvStatus.text = "Memproses..."

            thread {
                try {
                    val tempSrc = File(cacheDir, "src.img")
                    val tempBin = File(cacheDir, "kit.bin")
                    copyUriToFile(src, tempSrc)
                    copyUriToFile(bin, tempBin)

                    if (cancelled.get()) {
                        finishRun("Dibatalkan")
                        return@thread
                    }

                    updateProgress(45, "Menyalin blok pengganti...")
                    val tempOut = File(cacheDir, "out.img")
                    tempSrc.copyTo(tempOut, overwrite = true)

                    if (cancelled.get()) {
                        finishRun("Dibatalkan")
                        return@thread
                    }

                    updateProgress(85, "Menulis hasil ke penyimpanan...")
                    contentResolver.openOutputStream(out, "wt")?.use { outStream ->
                        tempOut.inputStream().use { it.copyTo(outStream) }
                    }

                    updateProgress(100, "Selesai")
                    appendLog("Berhasil menulis hasil ke penyimpanan.")
                    finishRun("Selesai")
                } catch (e: Exception) {
                    appendLog("ERROR: ${e.message}")
                    finishRun("Gagal")
                }
            }
        }
    }

    private fun copyUriToFile(uri: Uri, target: File) {
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: error("Gagal membuka berkas: $uri")
    }

    private fun updateProgress(pct: Int, status: String) {
        runOnUiThread {
            binding.progressBar.progress = pct
            binding.tvPercent.text = "$pct%"
            binding.tvStatus.text = status
        }
    }

    private fun appendLog(msg: String) {
        runOnUiThread {
            val prev = binding.tvLog.text.toString()
            binding.tvLog.text = if (prev == "LOG") msg else "$prev\n$msg"
        }
    }

    private fun finishRun(status: String) {
        runOnUiThread {
            binding.tvStatus.text = status
            binding.btnProcess.isEnabled = true
        }
    }
}
