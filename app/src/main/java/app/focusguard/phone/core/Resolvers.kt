package app.focusguard.phone.core

/**
 * Public DNS servers that would skip the filter. Their traffic is sent into the tunnel and
 * dropped, so apps that hard-code them fall back to the phone's DNS (the filter).
 * The only place this list lives.
 */
object Resolvers {
    val IPV4 = listOf(
        "8.8.8.8", "8.8.4.4",                                   // Google
        "1.1.1.1", "1.0.0.1", "1.1.1.2", "1.0.0.2",             // Cloudflare (not 1.1.1.3: family)
        "9.9.9.9", "149.112.112.112", "9.9.9.10", "149.112.112.10", "9.9.9.11", "149.112.112.11", // Quad9
        "208.67.222.222", "208.67.220.220",                     // OpenDNS
        "94.140.14.14", "94.140.15.15", "94.140.14.140", "94.140.14.141", // AdGuard
        "45.90.28.0", "45.90.30.0",                             // NextDNS
        "76.76.2.0", "76.76.10.0",                              // ControlD
        "194.242.2.2", "194.242.2.3",                           // Mullvad
        "185.228.168.9", "185.228.169.9",                       // CleanBrowsing security (no adult filter)
        "185.222.222.222", "45.11.45.11",                       // DNS.SB
        "223.5.5.5", "223.6.6.6", "1.12.12.12", "120.53.53.53", // AliDNS, DNSPod
    )
    val IPV6 = listOf(
        "2001:4860:4860::8888", "2001:4860:4860::8844",
        "2606:4700:4700::1111", "2606:4700:4700::1001", "2606:4700:4700::1112", "2606:4700:4700::1002",
        "2620:fe::fe", "2620:fe::9", "2620:fe::10", "2620:fe::11",
        "2620:119:35::35", "2620:119:53::53",
        "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff",
        "2a07:a8c0::", "2a07:a8c1::", "2a07:e340::2",
        "2a0d:2a00:1::2", "2a0d:2a00:2::2",
    )
}
