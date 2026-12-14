package io.github.flaxoos.ktor.client.plugins.circuitbreaker

import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.ClientPluginBuilder
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.util.AttributeKey
import io.ktor.util.collections.ConcurrentMap

internal val CIRCUIT_BREAKER_NAME_GLOBAL = CircuitBreakerName("KTOR_GLOBAL_CIRCUIT_BREAKER")

internal val CircuitBreakerInstancesRegistryKey =
    AttributeKey<ConcurrentMap<CircuitBreakerName, CircuitBreaker>>("CircuitBreakerInstancesRegistryKey")
internal val CircuitBreakerNameKey =
    AttributeKey<CircuitBreakerName>("CircuitBreakerInstancesRegistryKey")

val CircuitBreaking =
    createClientPlugin("CircuitBreaker", ::CircuitBreakerConfig) {
        val global = pluginConfig.global
        val instances =
            pluginConfig.circuitBreakers.apply {
                if (global != null) {
                    put(CIRCUIT_BREAKER_NAME_GLOBAL, global)
                }
            }
        require(instances.isNotEmpty() || pluginConfig.onDemand != null) {
            "The client sets no circuit breaker: no global, registered or on-demand one"
        }
        client.circuitBreakerRegistry().putAll(instances)
        circuitBreakerPluginBuilder()
    }

internal fun HttpClient.circuitBreakerRegistry(): ConcurrentMap<CircuitBreakerName, CircuitBreaker> =
    attributes.computeIfAbsent(CircuitBreakerInstancesRegistryKey) { ConcurrentMap() }

internal fun ClientPluginBuilder<CircuitBreakerConfig>.circuitBreakerPluginBuilder() {
    val instanceRegistry = client.circuitBreakerRegistry()
    val onDemand = pluginConfig.onDemand

    on(Send) { request ->
        val circuitBreakerName = request.attributes.getOrNull(CircuitBreakerNameKey)
        when (val circuitBreaker = circuitBreakerName?.let { instanceRegistry.resolve(it, onDemand) }) {
            null -> proceed(request)
            else -> circuitBreaker.protect { proceed(request) }
        }
    }
}

/**
 * The circuit breaker registered under a request's name, or one created on demand and registered under it.
 *
 * @param name the name the request gives.
 * @param onDemand the configuration a circuit breaker for an unregistered name is created from, if the client sets one.
 * @throws IllegalStateException where no circuit breaker is registered under the name and there is no on-demand
 * configuration.
 */
private fun ConcurrentMap<CircuitBreakerName, CircuitBreaker>.resolve(
    name: CircuitBreakerName,
    onDemand: CircuitBreakerConfig.CircuitBreakerBuilder?,
): CircuitBreaker =
    this[name] ?: computeIfAbsent(name) {
        CircuitBreaker(name, onDemand ?: error(missingCircuitBreakerMessage(name)))
    }

private fun missingCircuitBreakerMessage(name: CircuitBreakerName): String =
    when (name) {
        CIRCUIT_BREAKER_NAME_GLOBAL -> {
            "The request names no circuit breaker, and the client sets no global or on-demand one"
        }

        else -> {
            "No circuit breaker named '${name.value}' is registered, and the client sets no on-demand one"
        }
    }
