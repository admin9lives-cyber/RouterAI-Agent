package com.networkai.assistant

data class FixProposal(val title: String, val evidence: String, val action: String, val risk: String, val reversible: Boolean)

/** Rule-based, read-only first-stage diagnostics. It never changes router settings. */
object AutoFix {
    fun analyze(symptoms: String): List<FixProposal> {
        val s = symptoms.lowercase()
        val out = mutableListOf<FixProposal>()
        if (listOf("медленно", "slow", "ozon", "http3", "quic", "udp/443").any(s::contains)) {
            out += FixProposal("Проверить QUIC / HTTP/3", "Если HTTP/3 медленный, а HTTP/2 работает нормально, возможна проблема на пути UDP/443, CDN или маршрутизации. Это ещё не доказывает неисправность роутера.",
                "Сравнить один и тот же адрес через HTTP/3 и HTTP/2, повторить тест на другом устройстве и временно проверить блокировку UDP/443 только для тестового клиента, если роутер это умеет.",
                "Средний: глобальная блокировка UDP/443 может нарушить работу других приложений.", true)
        }
        if (listOf("dns", "не открывается домен", "name resolution").any(s::contains)) {
            out += FixProposal("Проверить DNS", "Сбой разрешения имён может выглядеть как недоступность отдельных сайтов.",
                "Сравнить ответы двух DNS-серверов и проверить тот же домен через независимую сеть. Не менять DNS до фиксации исходных результатов.", "Низкий на этапе диагностики.", true)
        }
        if (listOf("mtu", "pppoe", "частично открывается", "загрузка зависает").any(s::contains)) {
            out += FixProposal("Проверить MTU и фрагментацию", "Симптомы могут быть связаны с MTU/PMTUD, но требуется измерение.",
                "Выполнить серию DF-тестов с постепенным уменьшением размера пакета и сравнить результат по IPv4/IPv6. Не менять MTU наугад.", "Средний при изменении WAN MTU.", true)
        }
        if (out.isEmpty()) out += FixProposal("Собрать исходные данные", "Пока недостаточно симптомов для обоснованного вывода.",
            "Запустить проверку шлюза, DNS, потерь пакетов, задержки и доступности IPv4/IPv6; указать модель и прошивку роутера.", "Низкий: только чтение.", true)
        return out
    }
}
