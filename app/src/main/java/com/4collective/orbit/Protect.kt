package com.fourcollective.orbit

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val vpns = listOf(
    Triple("Proton VPN", "Paket gratis tanpa batas kuota", "https://protonvpn.com/free-vpn"),
    Triple("Cloudflare WARP", "1.1.1.1, ringan dan cepat", "https://one.one.one.one/"),
    Triple("Windscribe", "Paket gratis berkuota", "https://windscribe.com/")
)

private val blockers = listOf(
    Triple("AdGuard", "Pemblokir iklan sistem", "https://adguard.com/"),
    Triple("Blokada", "Pemblokir iklan dan pelacak", "https://blokada.org/"),
    Triple("RethinkDNS", "Firewall dan DNS, open source", "https://rethinkdns.com/")
)

private val servers = listOf(
    "AdGuard DNS" to "dns.adguard-dns.com",
    "Cloudflare" to "one.one.one.one",
    "Cloudflare Family" to "family.cloudflare-dns.com",
    "Google" to "dns.google",
    "Quad9" to "dns.quad9.net"
)

@Composable
fun ProtectPage(browser: Browser, onBack: () -> Unit) {
    val context = LocalContext.current
    fun visit(url: String) {
        browser.open(url)
        onBack()
    }
    Page("Proteksi", onBack) {
        LazyColumn {
            item {
                Group("Orbit") {
                    Item(Icons.Default.Shield, Color(0xFF86EFAC), "Pemblokir iklan bawaan", if (browser.adblock) "Aktif" else "Mati", { browser.toggleAds() }) {
                        Switch(browser.adblock, { browser.toggleAds() })
                    }
                }
                Group("DNS (ketuk untuk salin)") {
                    servers.forEach { (name, host) ->
                        Item(Icons.Default.Dns, Color(0xFF93C5FD), name, host, { browser.copy(host) })
                    }
                    Item(Icons.Default.Settings, Color(0xFFCBD5E1), "Buka setelan jaringan", "Tempel di menu DNS Pribadi", {
                        context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                    })
                }
                Group("VPN gratis") {
                    vpns.forEach { (name, info, url) -> Item(Icons.Default.VpnKey, Color(0xFFD8B4FE), name, info, { visit(url) }) }
                }
                Group("Pemblokir iklan gratis") {
                    blockers.forEach { (name, info, url) -> Item(Icons.Default.Block, Color(0xFFFCA5A5), name, info, { visit(url) }) }
                }
            }
        }
    }
}
