package com.networkai.assistant

/**
 * Vendor-neutral compatibility model.
 *
 * A router is controlled through the management interfaces it actually exposes,
 * not by assuming a particular brand or model. A protocol being detectable does
 * not automatically mean that configuration writes are safe or supported.
 */
enum class ManagementProtocol(val label: String) {
    HTTP("HTTP web interface"),
    HTTPS("HTTPS web interface"),
    SSH("SSH"),
    SNMP("SNMP"),
    UPNP("UPnP / IGD"),
    REST("Vendor or open REST API"),
    NETCONF("NETCONF"),
    TR069("TR-069 / CWMP")
}

enum class RouterCapability(val label: String) {
    IDENTIFY("Identify device"),
    OPEN_WEB_ADMIN("Open web administration"),
    READ_STATUS("Read status"),
    READ_WIFI("Read Wi-Fi configuration"),
    WRITE_WIFI("Change Wi-Fi configuration"),
    READ_WAN("Read WAN configuration"),
    WRITE_WAN("Change WAN configuration"),
    READ_DHCP("Read DHCP configuration"),
    WRITE_DHCP("Change DHCP configuration"),
    READ_FIREWALL("Read firewall configuration"),
    WRITE_FIREWALL("Change firewall configuration"),
    BACKUP("Create configuration backup"),
    ROLLBACK("Restore configuration")
}

data class RouterCompatibility(
    val gateway: String,
    val protocols: Set<ManagementProtocol>,
    val capabilities: Set<RouterCapability>,
    val adapterId: String,
    val adapterTitle: String,
    val note: String
) {
    fun supports(capability: RouterCapability): Boolean = capability in capabilities
}

/**
 * Vendor-neutral first-stage resolver.
 *
 * It reports only what the app has actually detected. HTTP(S) reachability grants
 * a browser link, not permission to read or modify settings. Additional vendor and
 * firmware adapters can be registered without changing the discovery UI.
 */
object RouterAdapterRegistry {
    fun resolve(gateway: String, endpoints: List<String>): RouterCompatibility {
        val protocols = endpoints.mapNotNull { endpoint ->
            when {
                endpoint.startsWith("https://", ignoreCase = true) -> ManagementProtocol.HTTPS
                endpoint.startsWith("http://", ignoreCase = true) -> ManagementProtocol.HTTP
                else -> null
            }
        }.toSet()

        val capabilities = buildSet {
            add(RouterCapability.IDENTIFY)
            if (protocols.isNotEmpty()) add(RouterCapability.OPEN_WEB_ADMIN)
        }

        val note = if (protocols.isEmpty()) {
            "Шлюз найден. Веб-панель не обнаружена на стандартных портах. Следующий этап — дополнительные методы обнаружения и адаптеры протоколов."
        } else {
            "Обнаружена веб-панель. Это пока подтверждает только доступность страницы входа; чтение и изменение параметров требуют подходящего адаптера и успешной авторизации."
        }

        return RouterCompatibility(
            gateway = gateway,
            protocols = protocols,
            capabilities = capabilities,
            adapterId = "generic-web-admin",
            adapterTitle = "Универсальный обнаружитель",
            note = note
        )
    }
}
