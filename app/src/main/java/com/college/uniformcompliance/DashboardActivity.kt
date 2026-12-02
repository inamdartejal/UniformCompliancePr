package com.college.uniformcompliance

import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.firestore.FirebaseFirestore
import java.io.BufferedReader
import java.io.InputStreamReader
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.college.uniformcompliance.auth.AuthRepository
import com.college.uniformcompliance.databinding.ActivityDashboardBinding
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class DashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDashboardBinding
    private val db by lazy {
        FirebaseFirestore.getInstance()
    }

    private val csvPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                importStudentsCsv(uri)
            }
        }

    companion object {
        private const val WORKER_URL =
            "https://uniform-compliance-api.priyankapopat20.workers.dev/createGuard"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupPasswordVisibility()
        setupDashboard()
        setupClickListeners()
    }


    private fun setupPasswordVisibility() {
        var passwordVisible = false

        binding.guardPasswordVisibilityButton.setOnClickListener {
            passwordVisible = !passwordVisible

            if (passwordVisible) {
                binding.guardInitialPasswordInput.transformationMethod =
                    HideReturnsTransformationMethod.getInstance()

                binding.guardPasswordVisibilityButton.setImageResource(
                    R.drawable.ic_visibility_off
                )

                binding.guardPasswordVisibilityButton.contentDescription =
                    "Hide password"
            } else {
                binding.guardInitialPasswordInput.transformationMethod =
                    PasswordTransformationMethod.getInstance()

                binding.guardPasswordVisibilityButton.setImageResource(
                    R.drawable.ic_visibility
                )

                binding.guardPasswordVisibilityButton.contentDescription =
                    "Show password"
            }

            binding.guardInitialPasswordInput.setSelection(
                binding.guardInitialPasswordInput.text?.length ?: 0
            )
        }
    }

    private fun setupDashboard() {
        val name = intent.getStringExtra("displayName") ?: "User"
        val role = intent.getStringExtra("role") ?: ""

        binding.welcomeText.text = "Welcome, $name"

        binding.roleText.text =
            "Role: ${role.replaceFirstChar { it.uppercase() }}"

        when (role.lowercase()) {
            "admin" -> {
                binding.dashboardInfoText.text =
                    "Manage Guard access and student compliance."

                binding.guardManagementSection.visibility = View.VISIBLE
                binding.scanStudentButton.visibility = View.GONE
            }

            "guard" -> {
                binding.dashboardInfoText.text =
                    "Guard dashboard: scan student barcodes and record uniform violations."

                binding.guardManagementSection.visibility = View.GONE
                binding.scanStudentButton.visibility = View.VISIBLE
            }

            else -> {
                binding.dashboardInfoText.text =
                    "Your account role could not be identified."

                binding.guardManagementSection.visibility = View.GONE
                binding.scanStudentButton.visibility = View.GONE
            }
        }
    }

    private fun setupClickListeners() {

        binding.createGuardButton.setOnClickListener {
            createGuard()
        }
        binding.importStudentsButton.setOnClickListener {
            csvPicker.launch(
                arrayOf(
                    "text/*",
                    "application/vnd.ms-excel",
                    "application/octet-stream"
                )
            )
        }

        binding.scanStudentButton.setOnClickListener {
            startActivity(
                Intent(this, ScannerActivity::class.java)
            )
        }

        binding.logoutButton.setOnClickListener {
            AuthRepository().signOut()

            val logoutIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
            }

            startActivity(logoutIntent)
            finish()
        }
    }

    private fun createGuard() {
        val name = binding.guardNameInput.text.toString().trim()
        val phone = binding.guardPhoneInput.text.toString().trim()
        val password = binding.guardInitialPasswordInput.text.toString()

        val digitsOnly = phone.filter { it.isDigit() }

        // Validate Guard name
        if (name.length < 2) {
            binding.guardResultText.text =
                "Enter a name with at least 2 characters."
            return
        }

        // Validate Indian mobile number
        if (
            digitsOnly.length != 10 ||
            !digitsOnly.matches(Regex("^[6-9][0-9]{9}$"))
        ) {
            binding.guardResultText.text =
                "Enter a valid 10-digit Indian mobile number."
            return
        }

        // Validate initial password
        if (password.length < 10) {
            binding.guardResultText.text =
                "Password must contain at least 10 characters."
            return
        }

        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser == null) {
            binding.guardResultText.text =
                "Your session has expired. Please log in again."
            return
        }

        binding.createGuardButton.isEnabled = false
        binding.guardResultText.text =
            "Verifying Admin and creating Guard..."

        currentUser.getIdToken(false)
            .addOnSuccessListener { tokenResult ->

                val adminToken = tokenResult.token

                if (adminToken.isNullOrBlank()) {
                    binding.guardResultText.text =
                        "Unable to obtain the Admin login token."

                    binding.createGuardButton.isEnabled = true
                    return@addOnSuccessListener
                }

                Thread {
                    var connection: HttpURLConnection? = null

                    try {
                        val url = URL(WORKER_URL)

                        connection =
                            url.openConnection() as HttpURLConnection

                        connection.requestMethod = "POST"
                        connection.connectTimeout = 15000
                        connection.readTimeout = 30000
                        connection.doOutput = true

                        connection.setRequestProperty(
                            "Authorization",
                            "Bearer $adminToken"
                        )

                        connection.setRequestProperty(
                            "Content-Type",
                            "application/json"
                        )

                        val requestBody = JSONObject().apply {
                            put("fullName", name)
                            put("phoneNumber", digitsOnly)
                            put("password", password)
                        }

                        connection.outputStream.use { output ->
                            output.write(
                                requestBody.toString()
                                    .toByteArray(Charsets.UTF_8)
                            )
                        }

                        val status = connection.responseCode

                        val stream = if (status in 200..299) {
                            connection.inputStream
                        } else {
                            connection.errorStream
                        }

                        val responseText =
                            stream?.bufferedReader()?.use {
                                it.readText()
                            }.orEmpty()

                        val json = try {
                            JSONObject(responseText)
                        } catch (_: Exception) {
                            JSONObject()
                        }

                        runOnUiThread {
                            if (
                                status in 200..299 &&
                                json.optBoolean("success", false)
                            ) {
                                val savedName =
                                    json.optString("displayName", name)

                                binding.guardResultText.text =
                                    "Guard account created successfully for $savedName."

                                binding.guardNameInput.text?.clear()
                                binding.guardPhoneInput.text?.clear()
                                binding.guardInitialPasswordInput.text?.clear()

                                Toast.makeText(
                                    this,
                                    "Guard account created successfully",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                val errorMessage = json.optString(
                                    "error",
                                    "Unable to create Guard account. HTTP $status"
                                )

                                binding.guardResultText.text =
                                    "$errorMessage (HTTP $status)"
                            }

                            binding.createGuardButton.isEnabled = true
                        }

                    } catch (e: Exception) {
                        runOnUiThread {
                            binding.guardResultText.text =
                                "Request failed: ${
                                    e.localizedMessage
                                        ?: "Check your internet connection."
                                }"

                            binding.createGuardButton.isEnabled = true
                        }
                    } finally {
                        connection?.disconnect()
                    }
                }.start()
            }
            .addOnFailureListener { error ->
                binding.guardResultText.text =
                    "Unable to verify your Admin session: " +
                            (error.localizedMessage
                                ?: "Please log in again.")

                binding.createGuardButton.isEnabled = true
            }
    }

    private data class StudentCsvRow(
        val name: String,
        val enrollmentNumber: String,
        val department: String,
        val sex: String,
        val chipNumber: String
    )

    private fun importStudentsCsv(uri: Uri) {
        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser == null) {
            Toast.makeText(
                this,
                "Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        binding.importStudentsButton.isEnabled = false
        binding.dashboardInfoText.text = "Checking Admin access..."

        db.collection("users")
            .document(currentUser.uid)
            .get()
            .addOnSuccessListener { profile ->
                val isAdmin =
                    profile.getString("role")
                        ?.equals("admin", ignoreCase = true) == true &&
                            profile.getBoolean("active") == true

                if (!isAdmin) {
                    binding.importStudentsButton.isEnabled = true
                    binding.dashboardInfoText.text =
                        "Only an active Admin can import students."
                    return@addOnSuccessListener
                }

                try {
                    val rows = readStudentCsv(uri)

                    if (rows.isEmpty()) {
                        throw IllegalArgumentException(
                            "The CSV file contains no student records."
                        )
                    }

                    binding.dashboardInfoText.text =
                        "Importing ${rows.size} student records..."

                    uploadStudentBatch(rows, 0, 0)

                } catch (e: Exception) {
                    binding.importStudentsButton.isEnabled = true
                    binding.dashboardInfoText.text =
                        "Import failed: ${e.localizedMessage ?: "Invalid CSV file"}"
                }
            }
            .addOnFailureListener { error ->
                binding.importStudentsButton.isEnabled = true
                binding.dashboardInfoText.text =
                    "Unable to verify Admin access: " +
                            (error.localizedMessage ?: "Check your connection.")
            }
    }

    private fun readStudentCsv(uri: Uri): List<StudentCsvRow> {
        val input = contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open the selected file.")

        val records = input.bufferedReader(Charsets.UTF_8).use {
            parseCsv(it.readText())
        }

        if (records.isEmpty()) {
            throw IllegalArgumentException("The CSV file is empty.")
        }

        val headers = records.first().mapIndexed { index, value ->
            val cleaned = value.trim()
                .removePrefix("\uFEFF")
                .uppercase()
            cleaned to index
        }.toMap()

        val requiredHeaders = listOf(
            "FULL NAME",
            "ENROLL NO",
            "DEPARTMENT",
            "SEX",
            "CHIP NUMBER"
        )

        val missing = requiredHeaders.filter { it !in headers }

        if (missing.isNotEmpty()) {
            throw IllegalArgumentException(
                "Missing CSV columns: ${missing.joinToString(", ")}"
            )
        }

        val result = mutableListOf<StudentCsvRow>()
        val seenEnrollmentNumbers = mutableSetOf<String>()

        records.drop(1).forEachIndexed { index, record ->
            if (record.all { it.isBlank() }) return@forEachIndexed

            fun field(header: String): String {
                return record.getOrNull(headers.getValue(header))
                    ?.trim()
                    .orEmpty()
            }

            val name = field("FULL NAME")
            val enrollment = field("ENROLL NO")
            val department = field("DEPARTMENT")
            val sex = field("SEX")
            val chip = field("CHIP NUMBER")

            if (name.isBlank() || enrollment.isBlank()) {
                throw IllegalArgumentException(
                    "Missing student name or enrollment number at CSV row ${index + 2}."
                )
            }

            if (!seenEnrollmentNumbers.add(enrollment)) {
                throw IllegalArgumentException(
                    "Duplicate enrollment number '$enrollment' in the CSV file."
                )
            }

            result.add(
                StudentCsvRow(
                    name = name,
                    enrollmentNumber = enrollment,
                    department = department,
                    sex = sex,
                    chipNumber = chip
                )
            )
        }

        return result
    }

    /**
     * Handles quoted CSV fields, commas inside quoted values,
     * escaped quotes, and line breaks inside quoted fields.
     */
    private fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val c = text[i]

            when {
                c == '"' && inQuotes &&
                        i + 1 < text.length && text[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }

                c == '"' -> {
                    inQuotes = !inQuotes
                }

                c == ',' && !inQuotes -> {
                    row.add(field.toString())
                    field.clear()
                }

                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r' && i + 1 < text.length &&
                        text[i + 1] == '\n'
                    ) {
                        i++
                    }

                    row.add(field.toString())
                    field.clear()

                    if (row.any { it.isNotBlank() }) {
                        rows.add(row.toList())
                    }

                    row.clear()
                }

                else -> field.append(c)
            }

            i++
        }

        if (inQuotes) {
            throw IllegalArgumentException(
                "A quoted CSV field was not closed."
            )
        }

        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row.toList())
        }

        return rows
    }

    private fun uploadStudentBatch(
        students: List<StudentCsvRow>,
        startIndex: Int,
        importedCount: Int
    ) {
        if (startIndex >= students.size) {
            binding.importStudentsButton.isEnabled = true
            binding.dashboardInfoText.text =
                "Student import completed: $importedCount records imported."

            Toast.makeText(
                this,
                "$importedCount students imported successfully.",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        // Firestore permits up to 500 writes per batch.
        // Use 400 to stay below that limit.
        val endIndex = minOf(startIndex + 400, students.size)
        val batch = db.batch()

        students.subList(startIndex, endIndex).forEach { student ->
            val document = db.collection("students")
                .document(student.enrollmentNumber)

            val data = hashMapOf(
                "enrollmentNumber" to student.enrollmentNumber,
                "name" to student.name,
                "fullName" to student.name,
                "department" to student.department,
                "sex" to student.sex,
                "chipNumber" to student.chipNumber,

                // Preserve compatibility with StudentDetailsActivity.
                "FULL NAME" to student.name,
                "ENROLL NO" to student.enrollmentNumber,
                "DEPARTMENT" to student.department,
                "SEX" to student.sex,
                "CHIP NUMBER" to student.chipNumber
            )

            batch.set(document, data)
        }

        batch.commit()
            .addOnSuccessListener {
                uploadStudentBatch(
                    students = students,
                    startIndex = endIndex,
                    importedCount = importedCount + (endIndex - startIndex)
                )
            }
            .addOnFailureListener { error ->
                binding.importStudentsButton.isEnabled = true
                binding.dashboardInfoText.text =
                    "Import stopped after $importedCount records. " +
                            "Error: ${error.localizedMessage ?: "Firestore write failed"}"
            }
    }

}

