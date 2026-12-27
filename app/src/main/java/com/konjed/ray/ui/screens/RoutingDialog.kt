package com.konjed.ray.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.konjed.ray.data.GeoFile
import com.konjed.ray.ui.AppViewModel
import com.konjed.ray.ui.I18n
import com.konjed.ray.ui.t
import com.konjed.ray.ui.theme.Grotesk
import com.konjed.ray.ui.theme.LocalPalette
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutingDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val store by vm.store.collectAsState()
    val files by vm.geoFiles.collectAsState()
    val busy by vm.geoBusy.collectAsState()
    val error by vm.geoError.collectAsState()
    var chosen by rememberSaveable { mutableStateOf(ArrayList(store.settings.directRoutes)) }
    var query by rememberSaveable { mutableStateOf("") }
    var onlyChosen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadGeoFiles() }
    val lang = I18n.lang
    val labels = remember(files, lang) {
        files.values.flatMap { it.groups }.associateWith { key ->
            val code = key.substringAfter(':')
            if (key.startsWith("geoip:") && code.length == 2) {
                val country = Locale("", code.uppercase()).getDisplayCountry(Locale.forLanguageTag(lang))
                "$key · $country"
            } else key
        }
    }
    val visible = remember(labels, query, chosen, onlyChosen) {
        (if (onlyChosen) chosen else labels.keys + chosen).filter {
            (labels[it] ?: it).contains(query.trim(), ignoreCase = true)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.card,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(0.94f).navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Routing"), Modifier.weight(1f), fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Button(enabled = !busy, onClick = {
                    vm.updateSettings { it.copy(directRoutes = chosen.sorted()) }
                    onDismiss()
                }) { Text(t("Save")) }
            }
            LazyColumn(Modifier.weight(1f)) {
                item {
                    Text("Xray · Loyalsoldier", fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                    GeoFile.entries.forEach { file ->
                        val index = files[file]
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(file.label + ".dat", fontWeight = FontWeight.SemiBold)
                                if (index != null && index.installed > 0) {
                                    Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(index.installed)), fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(onClick = { vm.loadGeoFiles(file) }, enabled = !busy) {
                                Text(t(if (index == null || index.installed == 0L) "Download" else "Update"))
                            }
                        }
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Text(t("Direct routes"), fontWeight = FontWeight.Bold)
                    Text(t("Selected destinations bypass the proxy and see your real IP."), fontSize = 13.sp)
                    OutlinedTextField(query, { query = it }, singleLine = true,
                        label = { Text(t("Search groups or countries")) }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(onlyChosen, { onlyChosen = !onlyChosen }, { Text(t("%d direct", chosen.size)) })
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { chosen = arrayListOf(); onlyChosen = false }, enabled = chosen.isNotEmpty()) {
                            Text(t("Clear selection"))
                        }
                    }
                    if (!busy && visible.isEmpty()) Text(t(if (labels.isEmpty()) "Download a file to choose routes" else "No matches"))
                }
                items(visible, key = { it }) { key ->
                    val checked = key in chosen
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(checked, role = Role.Checkbox) { on ->
                            chosen = ArrayList(if (on) chosen + key else chosen - key)
                        }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = null)
                        Text(labels[key] ?: key, Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}
