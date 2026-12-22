package app.wraith.client.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wraith.client.Endpoint
import app.wraith.client.L
import app.wraith.client.PingInfo
import app.wraith.client.Subscriptions
import app.wraith.client.Tunnel
import app.wraith.client.TunnelStatus
import app.wraith.client.formatBytes
import app.wraith.client.formatDuration

private val PHRASES = listOf(
    "Тихо и незаметно" to "Quiet and unseen", "Призрак на связи" to "The ghost is online", "Сеть без границ" to "A web without borders",
    "Невидимка в деле" to "Invisible at work", "Свои пути" to "Your own roads", "Мимо фильтров" to "Past the filters",
    "Тень в сети" to "A shadow on the net", "Без следа" to "Without a trace", "Туннель готов" to "The tunnel is ready",
    "Дорога открыта" to "The road is open", "Ни одного лишнего глаза" to "No prying eyes", "Сквозь стены" to "Through the walls",
    "Скорость и тишина" to "Speed and silence", "Шифр на месте" to "The cipher holds", "Лёгкий как дым" to "Light as smoke",
    "Интернет как был" to "The internet as it was", "Сигнал чистый" to "The signal is clean", "Пакеты в пути" to "Packets on their way",
    "Здесь никого нет" to "Nobody here", "Ночной режим сети" to "The net after dark", "Свобода по умолчанию" to "Freedom by default",
    "Тише воды" to "Still waters", "Мир без замков" to "A world without locks", "Связь держится" to "The line holds",
    // Android-only easter egg: always English, even in the Russian UI.
    "Into the Unknown" to "Into the Unknown",
)

/** A short line for the home screen; another one every 30 minutes (the same on every Wraith). */
fun greeting(): String {
    val step = System.currentTimeMillis() / 1000 / 1800
    val i = ((step * -0x61c8864680b583ebL) ushr 32).rem(PHRASES.size.toLong()).toInt()
    return L.t(PHRASES[i].first, PHRASES[i].second)
}

@Composable
fun HomeScreen(m: AppModel) {
    val rev by m.revision.collectAsState()
    val status by Tunnel.status.collectAsState()
    val settings = remember(rev) { m.store.settings() }
    val selected = remember(rev) { m.store.selected() }
    val sub = remember(rev, selected) { selected?.optString("group")?.takeIf { it.isNotEmpty() }?.let { g -> m.store.subscriptions().firstOrNull { it.optString("id") == g } } }
    val name = settings.optString("greetName").trim()
    val state = status.state
    val subName = sub?.optString("name").orEmpty()

    // FloatingNav occupies 72 dp plus a 12 dp bottom margin above the system navigation bar.
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding().padding(bottom = 90.dp)) {
        val split = maxHeight < 380.dp && maxWidth >= 400.dp && maxWidth > maxHeight
        val compact = maxHeight < 520.dp || maxWidth < 360.dp || LocalDensity.current.fontScale > 1.3f
        val inset = if (compact) 14.dp else 22.dp
        val summary: @Composable ColumnScope.() -> Unit = {
            HomeHeader(m, compact)
            // Measure the actions and live data first. Only the greeting uses the remaining height.
            HomeGreeting(subName, name, Modifier.weight(1f, fill = false).fillMaxWidth()
                .padding(horizontal = inset, vertical = if (compact) 4.dp else 10.dp))
            HomeStatus(m, status, settings.optBoolean("showExitIp", true), compact, Modifier.padding(horizontal = inset))
        }
        val controls: @Composable ColumnScope.() -> Unit = {
            // Reserve the button even at the largest system text scale.
            ServerCard(m, selected, subName, compact, Modifier.weight(1f, fill = false))
            Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
            ConnectButton(state, enabled = state != Tunnel.STOPPING, rxRate = status.rxRate, txRate = status.txRate,
                modifier = Modifier.height(if (compact) 60.dp else 80.dp)) { m.toggleConnection() }
        }
        if (split) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.1f), content = summary)
                Column(Modifier.weight(1f).padding(end = inset), content = controls)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                summary()
                Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                Column(Modifier.padding(horizontal = inset), content = controls)
            }
        }
    }
}

@Composable
private fun HomeHeader(m: AppModel, compact: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = if (compact) 14.dp else 20.dp, vertical = if (compact) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("WRAITH", Modifier.weight(1f), color = W.text.copy(alpha = 0.9f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconBtn(Ic.Refresh, L.t("Обновить подписки", "Update subscriptions")) {
            m.task(L.t("Обновляем подписки…", "Updating subscriptions…")) {
                Subscriptions.updateAll(m.ctx, false)
                val failed = m.store.subscriptions().count { it.has("error") }
                if (failed == 0) L.t("Подписки обновлены", "Subscriptions updated") else L.t("Не обновлено: ", "Not updated: ") + failed
            }
        }
        Spacer(Modifier.width(10.dp))
        IconBtn(Ic.Plus, L.t("Добавить", "Add")) { m.importText = "" }
    }
}

@Composable
private fun HomeGreeting(subName: String, name: String, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val type = MaterialTheme.typography
        val density = LocalDensity.current
        val lines = if (name.isEmpty()) 2 else 3
        val titleHeight = with(density) { type.titleMedium.lineHeight.toDp() } + 6.dp
        val showTitle = maxHeight >= titleHeight + with(density) { type.titleLarge.lineHeight.toDp() } * lines
        val room = if (showTitle) maxHeight - titleHeight else maxHeight
        val style = when {
            maxWidth >= 316.dp && room >= with(density) { type.displayLarge.lineHeight.toDp() } * lines -> type.displayLarge
            room >= with(density) { type.headlineMedium.lineHeight.toDp() } * lines -> type.headlineMedium
            else -> type.titleLarge
        }
        Column {
            // Cap the decorative space at its original size, and give it up before losing any text.
            Spacer(Modifier.weight(1f, fill = false).height(140.dp))
            if (showTitle) {
                Text(subName.ifEmpty { "Wraith · Xray" }, color = W.accent, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
            }
            if (room >= with(density) { style.lineHeight.toDp() }) {
                Text(greeting() + if (name.isNotEmpty()) ",\n$name" else "", color = W.text, style = style,
                    maxLines = lines + 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun HomeStatus(m: AppModel, status: TunnelStatus, shown: Boolean, compact: Boolean, modifier: Modifier) {
    // Both states share a slot so that an outgoing animation cannot push the controls off-screen.
    Box(modifier) {
        AnimatedVisibility(status.state == Tunnel.CONNECTED) {
            val gap = if (compact) 6.dp else 8.dp
            val hidden = L.t("Скрыто", "Hidden")
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Chip(formatDuration(((m.now - status.since) / 1000).coerceAtLeast(0)), Ic.Clock, compact = compact, modifier = Modifier.weight(1f))
                    Chip(if (!shown) hidden else m.exit.ip.ifEmpty { "—" }, Ic.Globe, tint = if (shown) W.text else W.muted, compact = compact, modifier = Modifier.weight(1.7f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Chip(if (!shown) hidden else (if (m.exit.delay > 0) "${m.exit.delay}" else "—") + " " + L.t("мс", "ms"), tint = if (shown && m.exit.delay > 0) latencyColor(m.exit.delay) else W.muted, compact = compact, modifier = Modifier.weight(0.7f))
                    Chip("↓ " + formatBytes(status.rxRate) + L.t("/с", "/s"), compact = compact, modifier = Modifier.weight(1.15f))
                    Chip("↑ " + formatBytes(status.txRate) + L.t("/с", "/s"), compact = compact, modifier = Modifier.weight(1.15f))
                }
            }
        }
        AnimatedVisibility(status.state == Tunnel.OFF && status.error.isNotEmpty()) {
            Text(status.error, color = W.bad, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ServerCard(m: AppModel, selected: org.json.JSONObject?, subName: String, compact: Boolean, modifier: Modifier) {
    val badge = if (compact) 44.dp else 52.dp
    val source = remember { MutableInteractionSource() }
    val press = rememberGlassPress(source)
    Glass(modifier.fillMaxWidth().scale(1f + 0.02f * press.amount).clickable(source, null) { if (selected == null) m.importText = "" else m.tab = 1 },
        RoundedCornerShape(26.dp), press = press) {
        Row(Modifier.padding(if (compact) 10.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected == null) {
                Box(Modifier.size(badge), contentAlignment = Alignment.Center) { Icon(Ic.Plus, null, Modifier.size(26.dp), tint = W.accent) }
            } else {
                val n = selected.optString("name")
                FlagBadge(PingInfo.countryCode(n), PingInfo.firstEmoji(n).ifEmpty { n.take(1).uppercase() }, badge)
            }
            Spacer(Modifier.width(if (compact) 10.dp else 14.dp))
            Column(Modifier.weight(1f)) {
                if (subName.isNotEmpty() && (!compact || LocalDensity.current.fontScale <= 1.3f)) Text("$subName  →", color = W.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Text(selected?.let { PingInfo.displayName(it.optString("name")) } ?: L.t("Сервер не выбран", "No server selected"),
                    color = W.text, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val ping = selected?.let { m.pingResults[it.optString("id")] }
                Text(selected?.let { Endpoint.label(it.optJSONObject("outbound")) + (ping?.takeIf { p -> p.ms > 0 }?.let { p -> " · ${p.ms} " + L.t("мс", "ms") } ?: "") }
                    ?: L.t("Нажмите, чтобы добавить", "Tap to add"), color = W.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Icon(Ic.Chevron, null, Modifier.size(20.dp), tint = W.faint)
        }
    }
}
