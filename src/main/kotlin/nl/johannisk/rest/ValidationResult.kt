package nl.johannisk.rest

sealed interface ValidationResult {
    object Success : ValidationResult
    data class Error(val message: String) : ValidationResult
}