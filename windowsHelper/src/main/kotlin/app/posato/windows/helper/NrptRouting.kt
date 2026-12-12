package app.posato.windows.helper

import com.sun.jna.platform.win32.Advapi32
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.ptr.IntByReference

/**
 * Posato's NRPT rule (PLATFORM-007): a volatile registry key, so a restart of Windows removes it, that sends every
 * name to the resolver on [NrptPlan.OWN_ADDRESS] and then to the system's servers ([NrptPlan.ruleServers]), so Windows
 * fails over when the resolver is gone. Windows applies it and its removal at once; the service's failure action
 * deletes it with [RECOVERY_DELETE] before the service restarts. Nothing else in the
 * person's DNS configuration is written; the rest is only read, for [NrptPlan].
 */
internal object NrptRouting {
    private const val PARAMETERS = "SYSTEM\\CurrentControlSet\\Services\\Dnscache\\Parameters"
    private const val LOCAL_RULES = "$PARAMETERS\\DnsPolicyConfig"
    private const val RULE = "PosatoResolver"

    /** The `reg.exe` arguments that delete the rule, for the service's failure action. */
    const val RECOVERY_DELETE = "delete \"HKLM\\$LOCAL_RULES\\$RULE\" /f"
    private const val POLICY = "SOFTWARE\\Policies\\Microsoft\\Windows NT\\DNSClient"
    private const val POLICY_RULES = "$POLICY\\DnsPolicyConfig"
    private const val INTERFACES = "SYSTEM\\CurrentControlSet\\Services\\Dnscache\\InterfaceSpecificParameters"
    private const val REG_OPTION_VOLATILE = 1
    private const val GENERIC_DNS_SERVERS = 0x8
    private const val RULE_VERSION = 2
    private const val AUTO_DOH_UPGRADE = 2
    private val DOH_POLICIES = setOf(2, 3)
    private val HKLM = WinReg.HKEY_LOCAL_MACHINE

    val installed: Boolean
        get() = exists("$LOCAL_RULES\\$RULE")

    /**
     * The parent key is opened or created persistent first: a volatile parent would refuse the persistent rules a VPN
     * client or an administrator adds later. A missing parent stays behind empty, which changes nothing.
     */
    fun install(servers: String): Boolean {
        if (!exists(LOCAL_RULES) && !runCatching { Advapi32Util.registryCreateKey(HKLM, LOCAL_RULES) }.getOrDefault(false) &&
            !exists(LOCAL_RULES)
        ) {
            return false
        }
        val key = WinReg.HKEYByReference()
        val created = Advapi32.INSTANCE.RegCreateKeyEx(
            HKLM,
            "$LOCAL_RULES\\$RULE",
            0,
            null,
            REG_OPTION_VOLATILE,
            WinNT.KEY_READ or WinNT.KEY_WRITE,
            null,
            key,
            IntByReference(),
        )
        if (created != 0) return false
        return try {
            runCatching {
                Advapi32Util.registrySetStringArray(key.value, "Name", arrayOf("."))
                Advapi32Util.registrySetStringValue(key.value, "GenericDNSServers", servers)
                Advapi32Util.registrySetIntValue(key.value, "ConfigOptions", GENERIC_DNS_SERVERS)
                Advapi32Util.registrySetIntValue(key.value, "Version", RULE_VERSION)
                Advapi32Util.registrySetStringValue(key.value, "IPSECCARestriction", "")
                Advapi32Util.registrySetStringValue(key.value, "DisplayName", "Posato")
                Advapi32Util.registrySetStringValue(key.value, "Comment", "Posato")
            }.isSuccess.also { DnsNative.flushCache() }
        } finally {
            Advapi32Util.registryCloseKey(key.value)
        }
    }

    fun remove() {
        if (!installed) return
        runCatching { Advapi32Util.registryDeleteKey(HKLM, LOCAL_RULES, RULE) }
        DnsNative.flushCache()
    }

    fun environment(): NrptEnvironment {
        val otherRoot = keys(LOCAL_RULES).filter { it != RULE }.any { rule ->
            runCatching { "." in Advapi32Util.registryGetStringArray(HKLM, "$LOCAL_RULES\\$rule", "Name") }.getOrDefault(true)
        }
        return NrptEnvironment(policyRules = keys(POLICY_RULES).isNotEmpty(), otherRootRule = otherRoot, encryptedDns = encryptedDns())
    }

    /** Automatic upgrade, a policy that allows or requires DNS over HTTPS, or a server with DNS over HTTPS on an adapter. */
    private fun encryptedDns(): Boolean {
        val auto = intValue(PARAMETERS, "EnableAutoDoh") == AUTO_DOH_UPGRADE
        val policy = intValue(POLICY, "DoHPolicy") in DOH_POLICIES
        val adapters = keys(INTERFACES).any { adapter ->
            listOf("Doh", "Doh6").any { family -> keys("$INTERFACES\\$adapter\\DohInterfaceSettings\\$family").isNotEmpty() }
        }
        return auto || policy || adapters
    }

    private fun exists(path: String) = runCatching { Advapi32Util.registryKeyExists(HKLM, path) }.getOrDefault(false)

    private fun keys(path: String): List<String> {
        if (!exists(path)) return emptyList()
        return runCatching { Advapi32Util.registryGetKeys(HKLM, path).toList() }.getOrDefault(emptyList())
    }

    private fun intValue(
        path: String,
        name: String,
    ): Int? {
        return runCatching {
            if (Advapi32Util.registryValueExists(HKLM, path, name)) Advapi32Util.registryGetIntValue(HKLM, path, name) else null
        }.getOrNull()
    }
}
