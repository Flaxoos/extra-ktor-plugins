package io.github.flaxoos.ktor.client.plugins.circuitbreaker

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.util.collections.ConcurrentMap

/**
 * Register a [CircuitBreaker] with a given name
 */
fun CircuitBreakerConfig.register(
    name: CircuitBreakerName,
    config: CircuitBreakerConfig.CircuitBreakerBuilder.() -> Unit,
) {
    circuitBreakers.addCircuitBreaker(name, config)
}

/**
 * Registers a global [CircuitBreaker] that is applied to the whole client
 */
fun CircuitBreakerConfig.global(config: CircuitBreakerConfig.CircuitBreakerBuilder.() -> Unit) {
    global =
        CircuitBreaker(
            CIRCUIT_BREAKER_NAME_GLOBAL,
            CircuitBreakerConfig.CircuitBreakerBuilder().apply(config),
        )
}

/**
 * Sets the configuration of the [CircuitBreaker]s created on demand.
 *
 * A request naming a circuit breaker that isn't registered gets one created from this configuration, under that name,
 * the first time the name is used. Every later request naming it shares that circuit breaker, so a client can keep one
 * circuit breaker per host or service without knowing them when it is built.
 *
 * Where the client sets no [global] circuit breaker, requests that name none share one created from this
 * configuration too.
 */
fun CircuitBreakerConfig.onDemand(config: CircuitBreakerConfig.CircuitBreakerBuilder.() -> Unit) {
    onDemand = CircuitBreakerConfig.CircuitBreakerBuilder().apply(config)
}

/**
 * Apply the [CircuitBreaker] with the given [CircuitBreakerName] to the request or the global one if no name is given
 */
fun HttpRequestBuilder.withCircuitBreaker(name: CircuitBreakerName = CIRCUIT_BREAKER_NAME_GLOBAL) {
    setAttributes {
        this.put(CircuitBreakerNameKey, name)
    }
}

/**
 * Make a request with the [CircuitBreaker] with the given [CircuitBreakerName]
 */
suspend fun HttpClient.requestWithCircuitBreaker(
    name: CircuitBreakerName = CIRCUIT_BREAKER_NAME_GLOBAL,
    block: HttpRequestBuilder.() -> Unit,
): HttpResponse =
    request {
        withCircuitBreaker(name)
        block()
    }

/**
 * Adds a [CircuitBreaker] to a [ConcurrentMap]
 */
internal fun ConcurrentMap<CircuitBreakerName, CircuitBreaker>.addCircuitBreaker(
    name: CircuitBreakerName,
    config: CircuitBreakerConfig.CircuitBreakerBuilder.() -> Unit,
) {
    require(!containsKey(name)) {
        "Circuit Breaker with name $name is already registered"
    }
    put(name, CircuitBreaker(name, CircuitBreakerConfig.CircuitBreakerBuilder().apply(config)))
}
