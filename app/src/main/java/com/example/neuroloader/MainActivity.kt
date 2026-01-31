package com.example.neuroloader

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class MainActivity : AppCompatActivity() {
    private val client = OkHttpClient()

    private lateinit var apiUrlInput: EditText
    private lateinit var selectedFileText: TextView
    private lateinit var statusText: TextView

    private val pickModelLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedFileText.text = getFileName(uri)
            uploadModel(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        apiUrlInput = findViewById(R.id.apiUrlInput)
        selectedFileText = findViewById(R.id.selectedFileText)
        statusText = findViewById(R.id.statusText)

        val selectButton: Button = findViewById(R.id.selectModelButton)
        selectButton.setOnClickListener {
            pickModelLauncher.launch(arrayOf("*/*"))
        }
    }

    private fun uploadModel(uri: Uri) {
        val apiUrl = apiUrlInput.text.toString().trim()
        if (apiUrl.isBlank()) {
            statusText.text = "${getString(R.string.status_failed)} Укажите API URL."
            return
        }

        statusText.text = getString(R.string.status_uploading)
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { performUpload(apiUrl, uri) }
                    .getOrElse { "${getString(R.string.status_failed)} ${it.message}" }
            }
            statusText.text = result
        }
    }

    private fun performUpload(apiUrl: String, uri: Uri): String {
        val fileName = getFileName(uri)
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return "${getString(R.string.status_failed)} Не удалось прочитать файл."

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "model",
                fileName,
                bytes.toRequestBody("application/octet-stream".toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url(apiUrl)
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            return if (response.isSuccessful) {
                getString(R.string.status_success)
            } else {
                "${getString(R.string.status_failed)} ${response.code} ${response.message}"
            }
        }
    }

    private fun getFileName(uri: Uri): String {
        var name = "model.bin"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }
}
