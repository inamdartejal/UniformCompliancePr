
package com.college.uniformcompliance

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.college.uniformcompliance.auth.AuthRepository

class MainActivity : AppCompatActivity() {

    private lateinit var identifierInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var loginButton: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var messageText: TextView

    private val authRepository = AuthRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        identifierInput = findViewById(R.id.identifierInput)
        passwordInput = findViewById(R.id.passwordInput)
        loginButton = findViewById(R.id.loginButton)
        progressBar = findViewById(R.id.progressBar)
        messageText = findViewById(R.id.messageText)

        loginButton.setOnClickListener {
            loginUser()
        }
    }

    private fun loginUser() {
        val identifier = identifierInput.text.toString().trim()
        val password = passwordInput.text.toString()

        messageText.text = ""

        if (identifier.isBlank() || password.isBlank()) {
            messageText.text = "Please enter your username or phone number and password."
            return
        }

        setLoading(true)

        authRepository.signIn(identifier, password) { result ->
            runOnUiThread {
                setLoading(false)

                result.onSuccess { profile ->
                    val dashboardIntent = Intent(
                        this,
                        DashboardActivity::class.java
                    ).apply {
                        putExtra("displayName", profile.displayName)
                        putExtra("role", profile.role)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }

                    startActivity(dashboardIntent)
                    finish()
                }

                result.onFailure { error ->
                    messageText.text =
                        error.localizedMessage ?: "Login failed. Please try again."
                }
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility =
            if (loading) View.VISIBLE else View.GONE

        loginButton.isEnabled = !loading
        identifierInput.isEnabled = !loading
        passwordInput.isEnabled = !loading
    }
}
