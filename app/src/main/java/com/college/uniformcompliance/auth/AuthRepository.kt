
package com.college.uniformcompliance.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class AuthRepository {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private fun createLoginEmail(identifier: String): String {
        val value = identifier.trim()

        val isPhone = value.startsWith("+") ||
                value.all {
                    it.isDigit() || it.isWhitespace() ||
                            it == '-' || it == '(' || it == ')'
                }

        if (isPhone) {
            var digits = value.filter { it.isDigit() }

            // Accept Indian mobile numbers with or without +91.
            if (digits.length == 10) {
                digits = "91$digits"
            } else if (
                digits.length == 11 && digits.startsWith("0")
            ) {
                digits = "91${digits.drop(1)}"
            }

            require(
                digits.length in 8..15 &&
                        !digits.startsWith("0")
            ) {
                "Enter a valid phone number."
            }

            return "${digits}@guard.uniformcompliance.test"
        }

        val username = value.lowercase(Locale.ROOT)

        require(
            username.matches(Regex("[a-z0-9._-]{3,30}"))
        ) {
            "Enter a valid username or phone number."
        }

        return "${username}@admin.uniformcompliance.test"
    }

    fun signIn(
        identifier: String,
        password: String,
        callback: (Result<UserProfile>) -> Unit
    ) {
        if (identifier.isBlank() || password.isBlank()) {
            callback(
                Result.failure(
                    IllegalArgumentException(
                        "Enter your username or phone number and password."
                    )
                )
            )
            return
        }

        val email = try {
            createLoginEmail(identifier)
        } catch (exception: Exception) {
            callback(
                Result.failure(
                    IllegalArgumentException(
                        "Enter a valid username or phone number."
                    )
                )
            )
            return
        }

        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->

                val user = result.user

                if (user == null) {
                    auth.signOut()
                    callback(
                        Result.failure(
                            Exception("Unable to sign in. Contact Admin.")
                        )
                    )
                    return@addOnSuccessListener
                }

                db.collection("users")
                    .document(user.uid)
                    .get()
                    .addOnSuccessListener { document ->

                        val role = document.getString("role")
                        val active = document.getBoolean("active") == true

                        if (
                            !document.exists() ||
                            !active ||
                            role !in listOf("admin", "guard")
                        ) {
                            auth.signOut()
                            callback(
                                Result.failure(
                                    Exception(
                                        "Access denied. Contact Admin."
                                    )
                                )
                            )
                            return@addOnSuccessListener
                        }

                        val profile = UserProfile(
                            uid = user.uid,
                            displayName = document.getString("displayName")
                                ?: "User",
                            role = role!!,
                            phoneNumber = document.getString("phoneNumber")
                                ?: ""
                        )

                        callback(Result.success(profile))
                    }
                    .addOnFailureListener {
                        auth.signOut()
                        callback(
                            Result.failure(
                                Exception(
                                    "Unable to verify access. Try again."
                                )
                            )
                        )
                    }
            }
            .addOnFailureListener {
                callback(
                    Result.failure(
                        Exception(
                            "Login failed. Check your details or contact Admin."
                        )
                    )
                )
            }
    }

    fun signOut() {
        auth.signOut()
    }
}
