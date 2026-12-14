package com.fox.vpn.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.fox.vpn.model.Profile
import com.fox.vpn.model.VpnProtocol
import com.fox.vpn.vm.MainViewModel

@Composable
fun EditProfileScreen(
    navController: NavHostController,
    viewModel: MainViewModel,
    profileId: String?,
) {
    val existing = profileId?.let { viewModel.getProfile(it) }
    var protocol by remember { mutableStateOf(existing?.protocol ?: VpnProtocol.VLESS) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var port by remember { mutableStateOf(existing?.port?.toString() ?: "443") }
    var secret by remember { mutableStateOf(existing?.secret ?: "") }
    var method by remember { mutableStateOf(existing?.method ?: "aes-256-gcm") }
    var network by remember { mutableStateOf(existing?.network ?: Profile.NETWORK_WS) }
    var security by remember { mutableStateOf(existing?.security ?: Profile.SECURITY_TLS) }
    var sni by remember { mutableStateOf(existing?.sni ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var path by remember { mutableStateOf(existing?.path ?: "") }
    var serviceName by remember { mutableStateOf(existing?.serviceName ?: "") }
    var fingerprint by remember { mutableStateOf(existing?.fingerprint ?: "") }
    var flow by remember { mutableStateOf(existing?.flow ?: "") }
    var publicKey by remember { mutableStateOf(existing?.publicKey ?: "") }
    var shortId by remember { mutableStateOf(existing?.shortId ?: "") }
    var allowInsecure by remember { mutableStateOf(existing?.allowInsecure ?: false) }

    val valid = address.isNotBlank() && (port.toIntOrNull() ?: 0) in 1..65535 &&
        (protocol == VpnProtocol.SHADOWSOCKS || secret.isNotBlank())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (existing == null) "Новый сервер" else "Изменить сервер",
            style = MaterialTheme.typography.titleLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VpnProtocol.entries.forEach { p ->
                FilterChip(
                    selected = protocol == p,
                    onClick = { protocol = p },
                    label = { Text(p.name) },
                )
            }
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Адрес (IP или домен)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Порт") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (protocol == VpnProtocol.SHADOWSOCKS) {
            OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Метод шифрования") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        OutlinedTextField(
            value = secret,
            onValueChange = { secret = it },
            label = { Text(if (protocol == VpnProtocol.SHADOWSOCKS) "Пароль" else "UUID / пароль") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Profile.NETWORK_TCP, Profile.NETWORK_WS, Profile.NETWORK_GRPC, Profile.NETWORK_HTTP).forEach { n ->
                FilterChip(selected = network == n, onClick = { network = n }, label = { Text(n) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Profile.SECURITY_TLS, Profile.SECURITY_NONE, Profile.SECURITY_REALITY).forEach { s ->
                FilterChip(selected = security == s, onClick = { security = s }, label = { Text(s) })
            }
        }
        if (security != Profile.SECURITY_NONE) {
            OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (protocol != VpnProtocol.SHADOWSOCKS) {
                OutlinedTextField(value = fingerprint, onValueChange = { fingerprint = it }, label = { Text("Fingerprint (fp), напр. chrome") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
            if (security == Profile.SECURITY_REALITY) {
                OutlinedTextField(value = publicKey, onValueChange = { publicKey = it }, label = { Text("Reality public key (pbk)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = shortId, onValueChange = { shortId = it }, label = { Text("Reality short id (sid)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
            TextButton(onClick = { allowInsecure = !allowInsecure }) {
                Text(if (allowInsecure) "allowInsecure: включён" else "allowInsecure: выключен")
            }
        }
        if (network == Profile.NETWORK_WS || network == Profile.NETWORK_HTTP) {
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host (заголовок)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Path") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        if (network == Profile.NETWORK_GRPC) {
            OutlinedTextField(value = serviceName, onValueChange = { serviceName = it }, label = { Text("gRPC serviceName") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        if (protocol == VpnProtocol.VLESS) {
            OutlinedTextField(value = flow, onValueChange = { flow = it }, label = { Text("Flow (xtls-rprx-vision)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val profile = (existing ?: Profile(name = "", protocol = protocol, address = "", port = 1, secret = ""))
                    .copy(
                        protocol = protocol,
                        name = name,
                        address = address.trim(),
                        port = port.toIntOrNull() ?: 443,
                        secret = secret.trim(),
                        method = method.trim(),
                        network = network,
                        security = security,
                        sni = sni.trim(),
                        host = host.trim(),
                        path = path.trim(),
                        serviceName = serviceName.trim(),
                        fingerprint = fingerprint.trim(),
                        flow = flow.trim(),
                        publicKey = publicKey.trim(),
                        shortId = shortId.trim(),
                        allowInsecure = allowInsecure,
                    )
                viewModel.saveProfile(profile)
                navController.popBackStack()
            },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Сохранить")
        }
        Spacer(Modifier.height(24.dp))
    }
}
