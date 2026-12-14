package com.fox.vpn.core

import com.fox.vpn.model.Profile
import com.fox.vpn.model.VpnProtocol
import com.fox.vpn.store.Settings
import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * Builds an Xray-core JSON configuration for VPN (TUN) mode.
 *
 * The layout mirrors the TUN template shipped with Xray clients:
 * a tun inbound whose file descriptor is provided by Android via the
 * `xray.tun.fd` environment variable, a socks inbound for local apps,
 * a proxy outbound built from the selected profile, plus direct and
 * blackhole outbounds for private ranges.
 */
object XrayConfigBuilder {

    private const val TUN_TAG = "tun"
    private const val PROXY_TAG = "proxy"
    private const val DIRECT_TAG = "direct"
    private const val BLOCK_TAG = "block"

    private val PRIVATE_CIDRS = listOf(
        "10.0.0.0/8",
        "172.16.0.0/12",
        "192.168.0.0/16",
        "127.0.0.0/8",
        "169.254.0.0/16",
        "224.0.0.0/4",
        "255.255.255.255/32",
        "::1/128",
        "fe80::/10",
    )

    fun build(profile: Profile, settings: Settings, mtu: Int = 1500): String {
        val root = JsonObject()

        root.add("log", JsonObject().apply { addProperty("loglevel", "warning") })

        root.add("stats", JsonObject())

        root.add("policy", buildPolicy())

        root.add("inbounds", buildInbounds(mtu))

        root.add("outbounds", buildOutbounds(profile, settings))

        root.add("routing", buildRouting())

        root.add("dns", buildDns(settings))

        return root.toString()
    }

    private fun buildPolicy(): JsonObject {
        val level = JsonObject().apply {
            addProperty("handshake", 4)
            addProperty("connIdle", 300)
            addProperty("uplinkOnly", 1)
            addProperty("downlinkOnly", 1)
        }
        val system = JsonObject().apply {
            addProperty("statsOutboundUplink", true)
            addProperty("statsOutboundDownlink", true)
        }
        val levels = JsonObject().apply { add("8", level) }
        return JsonObject().apply {
            add("levels", levels)
            add("system", system)
        }
    }

    private fun buildInbounds(mtu: Int): JsonArray {
        val tun = JsonObject().apply {
            addProperty("tag", TUN_TAG)
            addProperty("protocol", "tun")
            add("settings", JsonObject().apply {
                addProperty("name", "xrtun0")
                addProperty("MTU", mtu)
                addProperty("userLevel", 8)
            })
            add("sniffing", sniffing())
        }
        val socks = JsonObject().apply {
            addProperty("tag", "socks")
            addProperty("port", 10808)
            addProperty("protocol", "socks")
            add("settings", JsonObject().apply {
                addProperty("auth", "noauth")
                addProperty("udp", true)
                addProperty("userLevel", 8)
            })
            add("sniffing", sniffing())
        }
        return JsonArray().apply {
            add(tun)
            add(socks)
        }
    }

    private fun sniffing(): JsonObject = JsonObject().apply {
        addProperty("enabled", true)
        add("destOverride", JsonArray().apply {
            add("http")
            add("tls")
            add("quic")
        })
    }

    private fun buildOutbounds(profile: Profile, settings: Settings): JsonArray {
        val proxy = JsonObject().apply {
            addProperty("tag", PROXY_TAG)
            when (profile.protocol) {
                VpnProtocol.VLESS -> buildVlessOutbound(this, profile)
                VpnProtocol.VMESS -> buildVmessOutbound(this, profile)
                VpnProtocol.SHADOWSOCKS -> buildSsOutbound(this, profile)
                VpnProtocol.TROJAN -> buildTrojanOutbound(this, profile)
            }
            add("streamSettings", buildStreamSettings(profile))
            add("mux", JsonObject().apply {
                addProperty("enabled", settings.muxEnabled && profile.protocol != VpnProtocol.SHADOWSOCKS)
                addProperty("concurrency", -1)
            })
        }
        val direct = JsonObject().apply {
            addProperty("tag", DIRECT_TAG)
            addProperty("protocol", "freedom")
            add("streamSettings", JsonObject().apply {
                add("sockopt", JsonObject().apply {
                    addProperty("domainStrategy", "UseIP")
                })
            })
        }
        val block = JsonObject().apply {
            addProperty("tag", BLOCK_TAG)
            addProperty("protocol", "blackhole")
            add("settings", JsonObject().apply {
                add("response", JsonObject().apply { addProperty("type", "http") })
            })
        }
        return JsonArray().apply {
            add(proxy)
            add(direct)
            add(block)
        }
    }

    private fun buildVlessOutbound(out: JsonObject, p: Profile) {
        out.addProperty("protocol", "vless")
        val user = JsonObject().apply {
            addProperty("id", p.secret)
            addProperty("encryption", "none")
            if (p.flow.isNotBlank()) addProperty("flow", p.flow)
            addProperty("level", 8)
        }
        val vnext = JsonObject().apply {
            addProperty("address", p.address)
            addProperty("port", p.port)
            add("users", JsonArray().apply { add(user) })
        }
        out.add("settings", JsonObject().apply {
            add("vnext", JsonArray().apply { add(vnext) })
        })
    }

    private fun buildVmessOutbound(out: JsonObject, p: Profile) {
        out.addProperty("protocol", "vmess")
        val user = JsonObject().apply {
            addProperty("id", p.secret)
            addProperty("alterId", p.alterId)
            addProperty("security", p.method.ifBlank { "auto" })
            addProperty("level", 8)
        }
        val vnext = JsonObject().apply {
            addProperty("address", p.address)
            addProperty("port", p.port)
            add("users", JsonArray().apply { add(user) })
        }
        out.add("settings", JsonObject().apply {
            add("vnext", JsonArray().apply { add(vnext) })
        })
    }

    private fun buildTrojanOutbound(out: JsonObject, p: Profile) {
        out.addProperty("protocol", "trojan")
        val server = JsonObject().apply {
            addProperty("address", p.address)
            addProperty("port", p.port)
            addProperty("password", p.secret)
            addProperty("level", 8)
        }
        out.add("settings", JsonObject().apply {
            add("servers", JsonArray().apply { add(server) })
        })
    }

    private fun buildSsOutbound(out: JsonObject, p: Profile) {
        out.addProperty("protocol", "shadowsocks")
        val server = JsonObject().apply {
            addProperty("address", p.address)
            addProperty("port", p.port)
            addProperty("method", p.method)
            addProperty("password", p.secret)
            addProperty("ota", false)
            addProperty("level", 8)
        }
        out.add("settings", JsonObject().apply {
            add("servers", JsonArray().apply { add(server) })
        })
    }

    private fun buildStreamSettings(p: Profile): JsonObject {
        val stream = JsonObject().apply {
            addProperty("network", p.network)
            addProperty("security", p.security)
        }
        when (p.security) {
            Profile.SECURITY_TLS -> stream.add("tlsSettings", JsonObject().apply {
                addProperty("serverName", p.sni.ifBlank { p.host.ifBlank { p.address } })
                addProperty("allowInsecure", p.allowInsecure)
                if (p.fingerprint.isNotBlank()) addProperty("fingerprint", p.fingerprint)
                if (p.network == Profile.NETWORK_HTTP) {
                    add("alpn", JsonArray().apply { add("http/1.1") })
                }
            })
            Profile.SECURITY_REALITY -> stream.add("realitySettings", JsonObject().apply {
                addProperty("serverName", p.sni.ifBlank { p.host.ifBlank { p.address } })
                addProperty("fingerprint", p.fingerprint.ifBlank { "chrome" })
                addProperty("publicKey", p.publicKey)
                addProperty("shortId", p.shortId)
                addProperty("show", false)
            })
        }
        when (p.network) {
            Profile.NETWORK_WS -> stream.add("wsSettings", JsonObject().apply {
                addProperty("path", p.path.ifBlank { "/" })
                if (p.host.isNotBlank()) {
                    add("headers", JsonObject().apply { addProperty("Host", p.host) })
                }
            })
            Profile.NETWORK_GRPC -> stream.add("grpcSettings", JsonObject().apply {
                addProperty("serviceName", p.serviceName)
            })
            Profile.NETWORK_HTTP -> stream.add("httpSettings", JsonObject().apply {
                add("host", JsonArray().apply {
                    add(p.host.ifBlank { p.address })
                })
                addProperty("path", p.path.ifBlank { "/" })
            })
        }
        return stream
    }

    private fun buildRouting(): JsonObject {
        val directRule = JsonObject().apply {
            addProperty("type", "field")
            add("ip", JsonArray().apply { PRIVATE_CIDRS.forEach { add(it) } })
            addProperty("outboundTag", DIRECT_TAG)
        }
        val proxyRule = JsonObject().apply {
            addProperty("type", "field")
            add("inboundTag", JsonArray().apply { add(TUN_TAG) })
            addProperty("outboundTag", PROXY_TAG)
        }
        val socksRule = JsonObject().apply {
            addProperty("type", "field")
            add("inboundTag", JsonArray().apply { add("socks") })
            addProperty("outboundTag", PROXY_TAG)
        }
        return JsonObject().apply {
            addProperty("domainStrategy", "AsIs")
            add("rules", JsonArray().apply {
                add(directRule)
                add(socksRule)
                add(proxyRule)
            })
        }
    }

    private fun buildDns(settings: Settings): JsonObject = JsonObject().apply {
        addProperty("queryStrategy", "UseIP")
        add("servers", JsonArray().apply {
            add(settings.remoteDns)
            add("8.8.8.8")
        })
    }
}
