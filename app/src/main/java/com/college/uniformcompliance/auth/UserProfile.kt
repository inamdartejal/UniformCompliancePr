
package com.college.uniformcompliance.auth

data class UserProfile(
    val uid: String,
    val displayName: String,
    val role: String,
    val phoneNumber: String = ""
)
