
package com.college.uniformcompliance

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.college.uniformcompliance.databinding.ActivityStudentDetailsBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class StudentDetailsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStudentDetailsBinding

    private val db by lazy {
        FirebaseFirestore.getInstance()
    }

    private var currentEnrollmentNumber = ""
    private var studentFound = false
    private var savingViolation = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityStudentDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupViolationDropdown()

        binding.manualEntrySection.visibility = View.GONE
        binding.recordViolationButton.isEnabled = false

        binding.backToScannerButton.setOnClickListener {
            finish()
        }

        currentEnrollmentNumber =
            intent.getStringExtra("enrollmentNumber")?.trim().orEmpty()

        if (currentEnrollmentNumber.isBlank()) {
            binding.studentStatusText.text =
                "No enrollment number received. Enter student details manually."
            showManualEntry("")
        } else {
            binding.studentEnrollText.text =
                "Enrollment No: $currentEnrollmentNumber"
            findStudent(currentEnrollmentNumber)
        }

        binding.recordViolationButton.setOnClickListener {
            recordViolation()
        }
    }

    private fun setupViolationDropdown() {
        val violationTypes = listOf(
            "Select violation type",
            "Incorrect uniform",
            "Missing ID card",
            "Improper footwear",
            "Uniform incomplete",
            "Other"
        )

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            violationTypes
        )

        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        binding.violationTypeSpinner.adapter = adapter
    }

    private fun readStudentField(
        document: DocumentSnapshot,
        vararg fieldNames: String
    ): String {
        for (fieldName in fieldNames) {
            val value = document.getString(fieldName)
            if (!value.isNullOrBlank()) {
                return value.trim()
            }
        }
        return ""
    }

    private fun findStudent(enrollmentNumber: String) {
        studentFound = false
        binding.studentStatusText.text = "Searching student record..."
        binding.recordViolationButton.isEnabled = false
        binding.manualEntrySection.visibility = View.GONE

        db.collection("students")
            .document(enrollmentNumber)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists()) {
                    val name = readStudentField(
                        document, "FULL NAME", "fullName", "name"
                    )

                    val department = readStudentField(
                        document, "DEPARTMENT", "department"
                    )

                    val sex = readStudentField(
                        document, "SEX", "sex"
                    )

                    studentFound = true

                    binding.studentNameText.text =
                        "Name: ${name.ifBlank { "Not available" }}"

                    binding.studentEnrollText.text =
                        "Enrollment No: $enrollmentNumber"

                    binding.studentDepartmentText.text =
                        "Department: ${department.ifBlank { "Not available" }}"

                    binding.studentSexText.text =
                        "Sex: ${sex.ifBlank { "Not available" }}"

                    binding.studentStatusText.text =
                        "Student record found."

                    binding.recordViolationButton.isEnabled = true

                } else {
                    studentFound = false

                    binding.studentStatusText.text =
                        "Student not found. Enter the details manually."

                    showManualEntry(enrollmentNumber)
                }
            }
            .addOnFailureListener { error ->
                studentFound = false
                binding.studentStatusText.text =
                    "Unable to load student: " +
                            (error.localizedMessage ?: "Please try again.")

                // A read error is not proof that the student is missing.
                binding.recordViolationButton.isEnabled = false
            }
    }

    private fun showManualEntry(enrollmentNumber: String) {
        studentFound = false

        binding.manualEntrySection.visibility = View.VISIBLE
        binding.manualEnrollmentInput.setText(enrollmentNumber)
        binding.manualStudentNameInput.text.clear()
        binding.manualDepartmentInput.text.clear()
        binding.manualSexInput.text.clear()

        binding.studentNameText.text = "Name: Enter manually"
        binding.studentDepartmentText.text = "Department: Enter manually"
        binding.studentSexText.text = "Sex: Enter manually"

        binding.recordViolationButton.isEnabled = true
    }

    private fun recordViolation() {
        if (savingViolation) return

        val selectedType =
            binding.violationTypeSpinner.selectedItem?.toString().orEmpty()

        if (selectedType.isBlank() ||
            selectedType == "Select violation type"
        ) {
            binding.studentStatusText.text =
                "Please select a violation type."
            return
        }

        val enrollmentNumber: String
        val enteredName: String
        val enteredDepartment: String
        val enteredSex: String

        if (studentFound) {
            enrollmentNumber = currentEnrollmentNumber

            enteredName = binding.studentNameText.text.toString()
                .removePrefix("Name: ").trim()

            enteredDepartment = binding.studentDepartmentText.text.toString()
                .removePrefix("Department: ").trim()

            enteredSex = binding.studentSexText.text.toString()
                .removePrefix("Sex: ").trim()

            if (enteredName.isBlank() || enteredName == "Not available") {
                binding.studentStatusText.text =
                    "The student's name is missing. Check the student record."
                return
            }

            if (enteredDepartment.isBlank() ||
                enteredDepartment == "Not available"
            ) {
                binding.studentStatusText.text =
                    "The student's department is missing. Check the student record."
                return
            }

        } else {
            enrollmentNumber =
                binding.manualEnrollmentInput.text.toString().trim()

            enteredName =
                binding.manualStudentNameInput.text.toString().trim()

            enteredDepartment =
                binding.manualDepartmentInput.text.toString().trim()

            enteredSex =
                binding.manualSexInput.text.toString().trim()

            if (enrollmentNumber.isBlank()) {
                binding.manualEnrollmentInput.error =
                    "Enter enrollment number"
                binding.manualEnrollmentInput.requestFocus()
                return
            }

            if (enteredName.isBlank()) {
                binding.manualStudentNameInput.error =
                    "Enter student name"
                binding.manualStudentNameInput.requestFocus()
                return
            }

            if (enteredDepartment.isBlank()) {
                binding.manualDepartmentInput.error =
                    "Enter department"
                binding.manualDepartmentInput.requestFocus()
                return
            }
        }

        val user = FirebaseAuth.getInstance().currentUser

        if (user == null) {
            binding.studentStatusText.text = "Please log in again."
            return
        }

        savingViolation = true
        binding.recordViolationButton.isEnabled = false
        binding.studentStatusText.text =
            "Saving student record and violation..."

        val studentRef = db.collection("students")
            .document(enrollmentNumber)

        val violationRef = db.collection("violations").document()

        /*
         * The transaction checks the shared student record first.
         * If it does not exist, the student and violation are created
         * together. If another guard has already registered the student,
         * the existing details are reused instead of creating a duplicate.
         */
        db.runTransaction { transaction ->

            val studentDocument = transaction.get(studentRef)
            val recordAlreadyExists = studentDocument.exists()

            if (!recordAlreadyExists && studentFound) {
                throw IllegalStateException(
                    "The student record is no longer available. " +
                            "Please go back and scan the barcode again."
                )
            }

            val finalName: String
            val finalDepartment: String
            val finalSex: String

            if (recordAlreadyExists) {
                finalName = readStudentField(
                    studentDocument, "FULL NAME", "fullName", "name"
                ).ifBlank { enteredName }

                finalDepartment = readStudentField(
                    studentDocument, "DEPARTMENT", "department"
                ).ifBlank { enteredDepartment }

                finalSex = readStudentField(
                    studentDocument, "SEX", "sex"
                ).ifBlank { enteredSex }

            } else {
                finalName = enteredName
                finalDepartment = enteredDepartment
                finalSex = enteredSex

                val studentData = hashMapOf<String, Any>(
                    "enrollmentNumber" to enrollmentNumber,
                    "FULL NAME" to finalName,
                    "fullName" to finalName,
                    "name" to finalName,
                    "DEPARTMENT" to finalDepartment,
                    "department" to finalDepartment,
                    "SEX" to finalSex,
                    "sex" to finalSex,
                    "createdByUid" to user.uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )

                transaction.set(studentRef, studentData)
            }

            if (finalName.isBlank() || finalDepartment.isBlank()) {
                throw IllegalStateException(
                    "Student name or department is missing. " +
                            "Please correct the student record."
                )
            }

            val violationData = hashMapOf<String, Any>(
                "enrollmentNumber" to enrollmentNumber,
                "studentName" to finalName,
                "department" to finalDepartment,
                "sex" to finalSex,
                "violationType" to selectedType,
                "guardUid" to user.uid,
                "studentFoundInDatabase" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )

            transaction.set(violationRef, violationData)

            hashMapOf<String, Any>(
                "studentName" to finalName,
                "department" to finalDepartment,
                "sex" to finalSex,
                "studentAlreadyExisted" to recordAlreadyExists
            )

        }.addOnSuccessListener { result ->

            currentEnrollmentNumber = enrollmentNumber
            studentFound = true

            val savedName = result["studentName"] as? String ?: enteredName
            val savedDepartment =
                result["department"] as? String ?: enteredDepartment
            val savedSex = result["sex"] as? String ?: enteredSex
            val studentAlreadyExisted =
                result["studentAlreadyExisted"] as? Boolean ?: false

            binding.studentNameText.text = "Name: $savedName"
            binding.studentEnrollText.text =
                "Enrollment No: $enrollmentNumber"
            binding.studentDepartmentText.text =
                "Department: $savedDepartment"
            binding.studentSexText.text =
                "Sex: ${savedSex.ifBlank { "Not available" }}"

            binding.manualEntrySection.visibility = View.GONE
            binding.studentStatusText.text =
                if (studentAlreadyExisted) {
                    "Existing student found. Violation recorded successfully."
                } else {
                    "Student saved for all guards. Violation recorded successfully."
                }

            Toast.makeText(
                this,
                "Student and violation saved successfully",
                Toast.LENGTH_LONG
            ).show()

        }.addOnFailureListener { error ->

            binding.studentStatusText.text =
                "Could not save student/violation: " +
                        (error.localizedMessage ?: "Please try again.")

            binding.recordViolationButton.isEnabled = true

        }.addOnCompleteListener {
            savingViolation = false
        }
    }
}
