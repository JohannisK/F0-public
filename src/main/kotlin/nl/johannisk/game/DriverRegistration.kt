package nl.johannisk.game

import kotlinx.coroutines.sync.withLock
import nl.johannisk.game.weekend.Weekend
import nl.johannisk.game.world.Car
import nl.johannisk.game.world.DriveStats
import nl.johannisk.game.world.Driver
import nl.johannisk.game.world.WeekendStats
import nl.johannisk.game.world.World
import nl.johannisk.rest.DriverRequest
import nl.johannisk.rest.ValidationResult
import nl.johannisk.rest.validateRequest
import org.slf4j.LoggerFactory
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException

private val log = LoggerFactory.getLogger("nl.johannisk.game.DriverRegistration")

suspend fun registerDriver(driverRequest: DriverRequest, sourceAddress: String): ValidationResult {
    val validation = validateRequest(driverRequest)
    if (validation is ValidationResult.Error) {
        log.warn("Validation failed for driver '{}': {}", driverRequest.driverName, validation.message)
        return validation
    }

    return World.mutex.withLock {
        val existingDriver = World.drivers.find { it.name == driverRequest.driverName }
        val existingNumber = World.drivers.find { it.name != driverRequest.driverName && it.number == driverRequest.driverNumber }
        if (existingNumber != null) {
            return ValidationResult.Error("That number has been taken")
        }
        if (existingDriver != null) {
            updateDriver(existingDriver, driverRequest, sourceAddress)
        } else {
            registerNewDriver(driverRequest, sourceAddress)
        }
    }
}

internal fun updateDriver(
    existingDriver: Driver,
    driverRequest: DriverRequest,
    sourceAddress: String
): ValidationResult {
    return if (driverRequest.driverPass != existingDriver.pass) {
        ValidationResult.Error("Can't go sneaking into another mans garage")
    } else if (!Weekend.current.canModifyCar && (driverRequest.driverNumber != existingDriver.number ||
        driverRequest.livery1 != existingDriver.car.livery1 ||
        driverRequest.livery2 != existingDriver.car.livery2 ||
        driverRequest.engine != existingDriver.car.engine ||
        driverRequest.steering != existingDriver.car.steering ||
        driverRequest.breaks != existingDriver.car.breaks)) {
        ValidationResult.Error("You can't modify the car anymore")
    } else {
        existingDriver.host = driverRequest.host
        existingDriver.number = driverRequest.driverNumber
        existingDriver.car.driverNumber = driverRequest.driverNumber
        existingDriver.car.engine = driverRequest.engine
        existingDriver.car.steering = driverRequest.steering
        existingDriver.car.breaks = driverRequest.breaks
        existingDriver.sourceAddress = sourceAddress
        existingDriver.resolvedIps = resolveHostIps(driverRequest.host)
        ValidationResult.Success
    }
}

internal fun registerNewDriver(driverRequest: DriverRequest, sourceAddress: String): ValidationResult {
    return if (!Weekend.current.canRegister) {
        ValidationResult.Error("Your entry is a little late")
    } else {
        val newCar = Car(
            driverRequest.driverNumber,
            driverRequest.livery1,
            driverRequest.livery2,
            driverRequest.engine,
            driverRequest.breaks,
            driverRequest.steering,
            DriveStats(),
            WeekendStats()

        )
        val newDriver = Driver(
            driverRequest.driverNumber,
            driverRequest.driverName,
            driverRequest.driverPass,
            driverRequest.host,
            sourceAddress,
            resolveHostIps(driverRequest.host),
            newCar
        )
        World.driversInPit.add(newDriver)
        ValidationResult.Success
    }
}

internal fun resolveHostIps(hostUrl: String): List<String> {
    val hostname = runCatching { URI(hostUrl).host }.getOrNull() ?: hostUrl
    return try {
        val ips = InetAddress.getAllByName(hostname).map { it.hostAddress }
        log.info("DNS lookup for host '{}' resolved to: {}", hostname, ips.joinToString(", "))
        ips
    } catch (e: UnknownHostException) {
        log.warn("DNS lookup failed for host '{}': {}", hostname, e.message)
        emptyList()
    }
}
