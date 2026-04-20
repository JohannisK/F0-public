package nl.johannisk.rest

import io.ktor.util.toLowerCasePreservingASCIIRules
import kotlinx.serialization.Serializable

@Serializable
data class DriverRequest (
    val driverNumber: Int,
    val driverName: String,
    val driverPass: String,
    val livery1: String,
    val livery2: String,
    val engine: Int,
    val breaks: Int,
    val steering: Int,
    val host: String
)

private val HEX_COLOR_PATTERN = Regex("^#[0-9A-Fa-f]{6}$")

fun validateRequest(driverRequest: DriverRequest): ValidationResult {
    val trimmedName = driverRequest.driverName.trim()
    if (!trimmedName.matches(Regex("^[a-zA-Z0-9]+$"))) {
        return ValidationResult.Error("Driver name must contain only alphanumeric characters (a-z, A-Z, 0-9)")
    }

    if (trimmedName.toLowerCasePreservingASCIIRules() == "admin") {
        return ValidationResult.Error("Driver name may not be \"admin\"")
    }

    if (trimmedName.length > 50) {
        return ValidationResult.Error("Driver name may not be longer then 50 characters")
    }

    if (trimmedName.length < 3) {
        return ValidationResult.Error("Driver name must be a least 3 characters")
    }

    if (driverRequest.driverPass.length > 255) {
        return ValidationResult.Error("Password may not be longer than 255 characters")
    }

    if (driverRequest.driverPass.length < 3) {
        return ValidationResult.Error("Password must be a least 3 characters")
    }

    if (driverRequest.driverNumber == 1) {
        return ValidationResult.Error("This is ONE you'll have to earn")
    }

    if (driverRequest.driverNumber !in 2..99) {
        return ValidationResult.Error("Driver number must be between 1 and 99")
    }

    if (!driverRequest.livery1.matches(HEX_COLOR_PATTERN)) {
        return ValidationResult.Error("Livery1 must be a valid hex color (e.g., #FF0000)")
    }

    if (!driverRequest.livery2.matches(HEX_COLOR_PATTERN)) {
        return ValidationResult.Error("Livery2 must be a valid hex color (e.g., #00FF00)")
    }

    val totalStats = driverRequest.engine + driverRequest.breaks + driverRequest.steering
    if (totalStats != 10) {
        return ValidationResult.Error("Engine, breaks, and steering must add up to 10 (currently: $totalStats)")
    }

    return ValidationResult.Success
}