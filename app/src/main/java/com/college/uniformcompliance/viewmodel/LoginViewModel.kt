
package com.college.uniformcompliance.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.college.uniformcompliance.auth.AuthRepository
import com.college.uniformcompliance.auth.UserProfile

data class LoginUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val profile: UserProfile? = null
)

class LoginViewModel(
    private val repository: AuthRepository
) : ViewModel() {

    private val _state = MutableLiveData(LoginUiState())
    val state: LiveData<LoginUiState> = _state

    fun login(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _state.value = LoginUiState(
                error = "Enter your username or phone number and password."
            )
            return
        }

        _state.value = LoginUiState(loading = true)

        repository.signIn(identifier, password) { result ->
            result.fold(
                onSuccess = { profile ->
                    _state.postValue(
                        LoginUiState(profile = profile)
                    )
                },
                onFailure = { error ->
                    _state.postValue(
                        LoginUiState(
                            error = error.message
                                ?: "Login failed. Please try again."
                        )
                    )
                }
            )
        }
    }

    class Factory(
        private val repository: AuthRepository
    ) : ViewModelProvider.Factory {

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(
            modelClass: Class<T>
        ): T {
            if (modelClass.isAssignableFrom(LoginViewModel::class.java)) {
                return LoginViewModel(repository) as T
            }

            throw IllegalArgumentException(
                "Unknown ViewModel class"
            )
        }
    }
}
