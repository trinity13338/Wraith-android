package app.wraith.client

import android.content.Context
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.Network
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * A DNS endpoint on loopback.
 *
 * [viaTunnel] (Xray's DNS module, i.e. the phone's apps and routing): every query goes encrypted
 * *through the tunnel*: DNS-over-TLS to the phone's Private DNS host when one is set (never to 1.1.1.1
 * then), otherwise DNS-over-HTTPS to 1.1.1.1 / 1.0.0.1 (port 443: many servers block DoT's 853 to
 * public resolvers). Nothing leaves the phone directly, so it works behind white lists, where only the
 * tunnel's server is reachable.
 *
 * Direct (libXray's SetDNS: the server's own name before there is a tunnel, and latency probes): through
 * the phone's real network, the only way there is. Private DNS when set, otherwise DoT to 1.1.1.1; when
 * that is unreachable, the network's own DNS.
 */
class LocalDns private constructor(private val context: Context, private val viaTunnel: Boolean, private val udp: DatagramSocket, private val tcp: ServerSocket) {
    val endpoint: String get() = "127.0.0.1:${udp.localPort}"
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "wraith-dns").apply { isDaemon = true } }
    @Volatile private var closed = false
    /** Open DoT connections, reused for a short while: (socket, "ip|name", when it was last used). */
    private val idle = java.util.ArrayDeque<Triple<SSLSocket, String, Long>>()
    /** Share concurrent lookups, never answers across networks, DNS settings or tunnels. */
    private data class Query(val network: Network?, val host: String?, val wire: ByteBuffer)
    private val pending = ConcurrentHashMap<Query, FutureTask<ByteArray>>()
    private val resolving = ConcurrentHashMap<Pair<Network, String>, FutureTask<InetAddress?>>()
    @Volatile private var hostIp: Triple<Pair<Network, String>, InetAddress, Long>? = null
    @Volatile private var preferred: Pair<Network?, String>? = null

    private fun start(): LocalDns {
        pool.execute {
            val buf = ByteArray(4096)
            while (!closed) try {
                val p = DatagramPacket(buf, buf.size); udp.receive(p)
                val query = p.data.copyOfRange(p.offset, p.offset + p.length); val from = p.socketAddress
                pool.execute {
                    val answer = forUdp(query, answer(query) ?: return@execute)
                    try { udp.send(DatagramPacket(answer, answer.size, from)) } catch (_: Exception) {}
                }
            } catch (e: Exception) { if (!closed) Log.w(TAG, "udp", e) }
        }
        pool.execute {
            while (!closed) try { val s = tcp.accept(); pool.execute { serve(s) } } catch (e: Exception) { if (!closed) Log.w(TAG, "tcp", e) }
        }
        return this
    }

    /** DNS over TCP: two-byte length, then the message; Go falls back to it for truncated answers. */
    private fun serve(s: Socket) = try {
        s.use {
            s.soTimeout = 15_000
            val input = DataInputStream(s.getInputStream()); val output = DataOutputStream(s.getOutputStream().buffered())
            while (!closed) {
                val query = ByteArray(input.readUnsignedShort()); input.readFully(query)
                val answer = answer(query) ?: break
                output.writeShort(answer.size); output.write(answer); output.flush()
            }
        }
    } catch (_: Exception) {}

    fun close() {
        closed = true
        try { udp.close() } catch (_: Exception) {}
        try { tcp.close() } catch (_: Exception) {}
        synchronized(idle) { idle.forEach { try { it.first.close() } catch (_: Exception) {} }; idle.clear() }
        pool.shutdownNow()
    }

    /** The first worker does the lookup; followers wait on that worker without spawning more. */
    private fun <K : Any, V> share(map: ConcurrentHashMap<K, FutureTask<V>>, key: K, lookup: () -> V): V {
        val task = FutureTask<V> { lookup() }
        map.putIfAbsent(key, task)?.let { return it.get() }
        try { task.run(); return task.get() } finally { map.remove(key, task) }
    }

    private fun answer(query: ByteArray): ByteArray? {
        if (closed || query.size < 12) return null
        val network = Networks.physical(context)
        val host = network?.let { privateHost(it) }
        fun resolve() = if (viaTunnel) throughTunnel(network, host, query)
            else if (network != null) direct(network, host, query) else failure(query)
        return try {
            // Go can dial the same server many times on a cold start. Only the transaction ID
            // differs. Keep the question, record type, EDNS options and flags in the key.
            if (viaTunnel || query[2].toInt() and 0xf8 != 0) return resolve()
            val key = Query(network, host, ByteBuffer.wrap(query, 2, query.size - 2))
            val reply = share(pending, key) {
                val r = resolve()
                if (r.size >= 12 && r[0] == query[0] && r[1] == query[1]) r else failure(query)
            }
            if (reply[0] == query[0] && reply[1] == query[1]) reply
            else reply.copyOf().also { it[0] = query[0]; it[1] = query[1] }
        } catch (_: InterruptedException) { null }
        catch (e: Exception) { if (!closed) Log.w(TAG, "lookup", e); failure(query) }
    }

    /** Sockets that are not bound to a network belong to Wraith's own VPN, so they enter the tunnel. */
    private fun throughTunnel(network: Network?, host: String?, query: ByteArray): ByteArray {
        if (host != null && network != null) {
            val ip = privateHostIp(network, host) ?: return failure(query)
            return try { dot(null, ip, host, query) } catch (e: Exception) { Log.w(TAG, "DoT $host via tunnel", e); failure(query) }
        }
        // Try the other IP before retrying a dead keep-alive. Retain the longer timeout on
        // the second pass for slow links. Never fall back to physical DNS for an app.
        val servers = serversFor(network)
        repeat(2) { pass ->
            for (server in servers) try {
                if (closed) return failure(query)
                // Allow the two bootstrap connects (2 × 1.5 s) plus time to bring up the tunnel.
                val answer = doh(server, query, if (pass == 0) 4000 else 6000)
                preferred = network to server
                return answer
            } catch (e: Exception) { Log.w(TAG, "DoH $server via tunnel", e) }
        }
        return failure(query)
    }

    private fun serversFor(network: Network?): List<String> {
        val last = preferred
        return if (last != null && last.first == network && last.second != DOT_SERVERS.first()) DOT_SERVERS.asReversed() else DOT_SERVERS
    }

    /** One query over DNS-over-HTTPS (RFC 8484); HttpURLConnection keeps the connection alive between queries. */
    private fun doh(server: String, query: ByteArray, timeout: Int): ByteArray {
        val c = java.net.URL("https://$server/dns-query").openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = timeout; c.readTimeout = timeout; c.useCaches = false; c.instanceFollowRedirects = false
            c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/dns-message"); c.setRequestProperty("Accept", "application/dns-message")
            c.setFixedLengthStreamingMode(query.size)
            c.outputStream.use { it.write(query) }
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }.also { if (it.size < 12) throw java.io.IOException("short answer") }
        } catch (e: Exception) { c.disconnect(); throw e }
    }

    private fun direct(network: Network, host: String?, query: ByteArray): ByteArray {
        if (host == null) {
            for (server in serversFor(network)) try {
                if (closed) return failure(query)
                val answer = dot(network, InetAddress.getByName(server), DOT_NAME, query)
                preferred = network to server
                return answer
            } catch (e: Exception) { Log.w(TAG, "DoT $server", e) }
        } else system(network, query)?.let { return it }
        return plain(network, query) ?: failure(query)
    }

    /** The Private DNS host set for this network («Частный DNS-сервер: имя хоста»), or null. */
    private fun privateHost(network: android.net.Network): String? {
        if (Build.VERSION.SDK_INT < 28) return null
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        return cm.getLinkProperties(network)?.privateDnsServerName?.takeIf { it.isNotEmpty() }
    }

    /**
     * The Private DNS host's own address. Its name can only be looked up outside the tunnel (to reach it
     * through the tunnel its address is needed first): the network's DNS, else Android's resolver.
     */
    private fun privateHostIp(network: Network, host: String): InetAddress? {
        val key = network to host
        hostIp?.let { (saved, ip, until) -> if (saved == key && SystemClock.elapsedRealtime() < until) return ip }
        return share(resolving, key) {
            val ip = lookupA(network, host) ?: try { network.getAllByName(host).firstOrNull { it is java.net.Inet4Address } } catch (_: Exception) { null }
            if (ip != null) hostIp = Triple(key, ip, SystemClock.elapsedRealtime() + 10 * 60_000L) else Log.w(TAG, "no address for $host")
            ip
        }
    }

    /** An A record from the network's own DNS (plain DNS, only for the Private DNS host name). */
    private fun lookupA(network: android.net.Network, host: String): InetAddress? {
        val q = java.io.ByteArrayOutputStream()
        val id = (System.nanoTime() and 0xffff).toInt()
        q.write(id shr 8); q.write(id); q.write(1); q.write(0); q.write(0); q.write(1); repeat(6) { q.write(0) }
        for (label in host.trimEnd('.').split('.')) { val b = label.toByteArray(); q.write(b.size); q.write(b) }
        q.write(0); q.write(0); q.write(1); q.write(0); q.write(1)
        val r = plain(network, q.toByteArray()) ?: return null
        try {
            fun u16(i: Int) = ((r[i].toInt() and 0xff) shl 8) or (r[i + 1].toInt() and 0xff)
            if (u16(0) != id || r[3].toInt() and 0x0f != 0) return null
            var p = 12
            fun skipName() { while (true) { val n = r[p].toInt() and 0xff; if (n == 0) { p++; return }; if (n >= 0xc0) { p += 2; return }; p += n + 1 } }
            repeat(u16(4)) { skipName(); p += 4 }
            repeat(u16(6)) {
                skipName(); val type = u16(p); val len = u16(p + 8); p += 10
                if (type == 1 && len == 4) return InetAddress.getByAddress(r.copyOfRange(p, p + 4))
                p += len
            }
        } catch (_: Exception) {}
        return null
    }

    /** One query over DNS-over-TLS (RFC 7858), on a reused connection when one is fresh. */
    private fun dot(network: android.net.Network?, ip: InetAddress, name: String, query: ByteArray): ByteArray {
        val key = (if (network == null) "t|" else "d${network.networkHandle}|") + ip.hostAddress + "|" + name
        while (true) {
            if (closed) throw java.io.IOException("DNS closed")
            val now = SystemClock.elapsedRealtime()
            val reused = synchronized(idle) {
                val it = idle.iterator(); var found: SSLSocket? = null
                while (it.hasNext()) {
                    val c = it.next()
                    if (now - c.third > IDLE_MS) { it.remove(); try { c.first.close() } catch (_: Exception) {} }
                    else if (found == null && c.second == key) { it.remove(); found = c.first }
                }
                found
            }
            val s = reused ?: openDot(network, ip, name)
            try {
                val out = DataOutputStream(s.outputStream.buffered(query.size + 2)); out.writeShort(query.size); out.write(query); out.flush()
                val input = DataInputStream(s.inputStream); val answer = ByteArray(input.readUnsignedShort()); input.readFully(answer)
                synchronized(idle) { if (!closed && idle.size < 6) idle.addLast(Triple(s, key, SystemClock.elapsedRealtime())) else s.close() }
                return answer
            } catch (e: java.io.IOException) {
                try { s.close() } catch (_: Exception) {}
                if (reused == null) throw e // a fresh connection failed; a stale reused one is simply replaced
            }
        }
    }

    private fun openDot(network: android.net.Network?, ip: InetAddress, name: String): SSLSocket {
        val raw = network?.socketFactory?.createSocket() ?: Socket()
        try {
            // On a network blocking port 853, two six-second connects outlive the core's
            // bootstrap query. Only shorten direct DoT, never the user's in-tunnel Private DNS.
            val timeout = if (network != null) 1500 else 6000
            raw.connect(InetSocketAddress(ip, 853), timeout)
            val s = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, name, 853, true) as SSLSocket
            s.soTimeout = timeout; s.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(name, s.session)) { s.close(); throw javax.net.ssl.SSLPeerUnverifiedException(name) }
            return s
        } catch (e: Exception) { try { raw.close() } catch (_: Exception) {}; throw e }
    }

    /** Android's own resolver on the physical network (Private DNS when set), Android 10+. */
    private fun system(network: android.net.Network, query: ByteArray): ByteArray? {
        if (Build.VERSION.SDK_INT < 29) return null
        return try {
            val result = CompletableFuture<ByteArray>()
            DnsResolver.getInstance().rawQuery(network, query, DnsResolver.FLAG_EMPTY, Runnable::run, CancellationSignal(), object : DnsResolver.Callback<ByteArray> {
                override fun onAnswer(answer: ByteArray, rcode: Int) { result.complete(answer) }
                override fun onError(error: DnsResolver.DnsException) { result.completeExceptionally(error) }
            })
            result.get(8, TimeUnit.SECONDS)
        } catch (e: Exception) { Log.w(TAG, "system resolver", e); null }
    }

    /** Plain DNS to the network's own resolvers (the provider's), bound to the physical network. */
    private fun plain(network: android.net.Network, query: ByteArray): ByteArray? {
        for (server in DnsChoice.read(context, network)) try {
            if (closed) return null
            DatagramSocket().use { sock ->
                network.bindSocket(sock); sock.soTimeout = 1000
                sock.send(DatagramPacket(query, query.size, InetSocketAddress(InetAddress.getByName(server), 53)))
                val buf = ByteArray(65_535); val p = DatagramPacket(buf, buf.size); sock.receive(p)
                return buf.copyOf(p.length)
            }
        } catch (e: Exception) { Log.w(TAG, "plain $server", e) }
        return null
    }

    companion object {
        private const val TAG = "WraithDns"
        /** Settings key the tunnel puts the through-the-tunnel endpoint under while building the core configuration. */
        const val KEY = "_localDns"
        private val DOT_SERVERS = listOf("1.1.1.1", "1.0.0.1")
        private const val DOT_NAME = "cloudflare-dns.com"
        private const val IDLE_MS = 20_000L
        /** What Go's resolver reads over UDP; anything longer is answered with the truncation bit set. */
        private const val UDP_LIMIT = 1232

        /** UDP and TCP on the same loopback port, since the core dials the one endpoint for both. */
        fun open(context: Context, viaTunnel: Boolean = false): LocalDns {
            val loopback = InetAddress.getByName("127.0.0.1")
            repeat(20) {
                val udp = DatagramSocket(InetSocketAddress(loopback, 0))
                try { return LocalDns(context.applicationContext, viaTunnel, udp, ServerSocket(udp.localPort, 32, loopback)).start() }
                catch (_: java.io.IOException) { udp.close() }
            }
            throw java.io.IOException(L.t("Не удалось открыть локальный DNS.", "Could not open the local DNS."))
        }

        /** The header and question of the query, with the given flags and no records. */
        private fun reply(query: ByteArray, flags: Int): ByteArray {
            var end = 12
            while (end < query.size) { val n = query[end].toInt() and 0xff; if (n == 0) { end++; break }; end += if (n >= 0xc0) 2 else n + 1 }
            end = minOf(query.size, end + 4)
            val out = query.copyOf(end)
            out[2] = (flags shr 8).toByte(); out[3] = flags.toByte()
            out[4] = 0; out[5] = 1; for (i in 6 until 12) out[i] = 0
            return out
        }

        /** SERVFAIL, keeping the query's opcode and RD bit. */
        private fun failure(query: ByteArray) = reply(query, 0x8000 or ((query[2].toInt() and 0x79) shl 8) or 0x80 or 2)

        private fun forUdp(query: ByteArray, answer: ByteArray): ByteArray =
            if (answer.size <= UDP_LIMIT) answer else reply(query, 0x8000 or ((query[2].toInt() and 0x79) shl 8) or 0x0200 or 0x80)
    }
}
