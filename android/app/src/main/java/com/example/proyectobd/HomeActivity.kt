package com.example.proyectobd

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID

data class FilaSensor(
    val nombre: String,
    val valor: String = "—",
    val estado: String = "—",
    val cambio: String = "—"
)

class HomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val usuarioId = intent.getIntExtra("USUARIO_ID", 0)
        val nombreUsuario = intent.getStringExtra("NOMBRE_USUARIO") ?: "Usuario"

        setContent {
            MaterialTheme {
                HomeScreen(usuarioId = usuarioId, nombreUsuario = nombreUsuario)
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun HomeScreen(usuarioId: Int, nombreUsuario: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    //php donde se van a mandar los datos del monitoreo
    val urlGuardar = "http://localhost/Android_login/guardar_monitoreo.php"

    //para la conexión con el BT
    val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    val bluetoothManager = remember {
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    }
    val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    var bluetoothSocket by remember { mutableStateOf<BluetoothSocket?>(null) }
    var conectado by remember { mutableStateOf(false) }
    var nombreDispositivo by remember { mutableStateOf("Sin conectar") }
    var guardando by remember { mutableStateOf(false) }
    var ultimoJsonRecibido by remember { mutableStateOf<JSONObject?>(null) }

    var mostrarDialogoDispositivos by remember { mutableStateOf(false) }
    var dispositivosVinculados by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }

    var filasTabla by remember {
        mutableStateOf(
            listOf(
                FilaSensor("Humedad tierra"),
                FilaSensor("Temperatura"),
                FilaSensor("Humedad aire"),
                FilaSensor("Iluminación"),
                FilaSensor("Nivel de agua")
            )
        )
    }

    // Escucha continuamente los datos enviados por la ESP32 mientras esté conectada
    LaunchedEffect(conectado, bluetoothSocket) {
        val socket = bluetoothSocket
        if (conectado && socket != null) {
            withContext(Dispatchers.IO) {
                try {
                    val reader = BufferedReader(InputStreamReader(socket.inputStream))
                    while (isActive && socket.isConnected) {
                        val linea = reader.readLine() ?: break
                        if (linea.trim().startsWith("{")) {
                            val json = JSONObject(linea)
                            val nuevasFilas = listOf(
                                FilaSensor(
                                    "Humedad tierra",
                                    json.optString("humedad_suelo", "—"),
                                    json.optString("estado_suelo", "—"),
                                    json.optString("cambio_suelo", "—")
                                ),
                                FilaSensor(
                                    "Temperatura",
                                    json.optString("temperatura", "—"),
                                    json.optString("estado_temp", "—"),
                                    json.optString("cambio_temp", "—")
                                ),
                                FilaSensor(
                                    "Humedad aire",
                                    json.optString("humedad_aire", "—"),
                                    json.optString("estado_aire", "—"),
                                    json.optString("cambio_aire", "—")
                                ),
                                FilaSensor(
                                    "Iluminación",
                                    json.optString("luz", "—"),
                                    json.optString("estado_luz", "—"),
                                    json.optString("cambio_luz", "—")
                                ),
                                FilaSensor(
                                    "Nivel de agua",
                                    json.optString("nivel_agua", "—"),
                                    json.optString("estado_agua", "—"),
                                    json.optString("cambio_agua", "—")
                                )
                            )

                            withContext(Dispatchers.Main) {
                                ultimoJsonRecibido = json
                                filasTabla = nuevasFilas
                            }
                        }
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) {
                        conectado = false
                        nombreDispositivo = "Desconectado"
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                bluetoothSocket?.close()
            } catch (_: IOException) {
            }
        }
    }
//después de la lectura, se mandan los datos a la base
    fun guardarDatosEnBaseDeDatos() {
        val jsonActual = ultimoJsonRecibido
        if (jsonActual == null) {
            Toast.makeText(context, "Aún no se reciben datos de los sensores", Toast.LENGTH_SHORT).show()
            return
        }

        guardando = true
        val payload = JSONObject(jsonActual.toString()).apply {
            put("usuario_id", usuarioId)
        }

        val request = JsonObjectRequest(
            Request.Method.POST,
            urlGuardar,
            payload,
            { response ->
                guardando = false
                val mensaje = response.optString("mensaje", "Guardado")
                Toast.makeText(context, mensaje, Toast.LENGTH_SHORT).show()
            },
            { error ->
                guardando = false
                Toast.makeText(context, "Error al conectar con XAMPP: ${error.message}", Toast.LENGTH_LONG).show()
            }
        )
        Volley.newRequestQueue(context).add(request)
    }

    fun cargarDispositivosVinculados() {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            Toast.makeText(context, "Enciende el Bluetooth de tu celular", Toast.LENGTH_SHORT).show()
            return
        }
        dispositivosVinculados = bluetoothAdapter.bondedDevices?.toList() ?: emptyList()
        mostrarDialogoDispositivos = true
    }

    val permisoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permisos ->
        if (permisos.values.all { it }) cargarDispositivosVinculados()
    }

    fun solicitarPermisoYBuscar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val ok = ContextCompat.checkSelfPermission(
                context, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (ok) cargarDispositivosVinculados()
            else permisoLauncher.launch(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
            )
        } else {
            cargarDispositivosVinculados()
        }
    }

    fun conectarADispositivo(device: BluetoothDevice) {
        mostrarDialogoDispositivos = false
        Toast.makeText(context, "Conectando a ${device.name ?: "ESP32"}...", Toast.LENGTH_SHORT).show()

        scope.launch(Dispatchers.IO) {
            try {
                bluetoothSocket?.close()
                val socket = device.createRfcommSocketToServiceRecord(sppUuid)
                bluetoothAdapter?.cancelDiscovery()
                socket.connect()

                withContext(Dispatchers.Main) {
                    bluetoothSocket = socket
                    conectado = true
                    nombreDispositivo = device.name ?: device.address
                    Toast.makeText(context, "Conectado a $nombreDispositivo", Toast.LENGTH_SHORT).show()
                }
            } catch (e: IOException) {
                withContext(Dispatchers.Main) {
                    conectado = false
                    nombreDispositivo = "Sin conectar"
                    Toast.makeText(context, "Error al conectar: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "¡Bienvenido, $nombreUsuario!",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Bluetooth: $nombreDispositivo",
            color = if (conectado) Color(0xFF2E7D32) else Color.Gray,
            style = MaterialTheme.typography.bodyMedium
        )

        TextButton(onClick = { solicitarPermisoYBuscar() }) {
            Text(if (conectado) "Cambiar dispositivo Bluetooth" else "Conectar Bluetooth ESP32")
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tabla de datos recibidos en vivo
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.Gray)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(8.dp)
            ) {
                Text("Sensor", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1.1f))
                Text("Valores", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(0.8f))
                Text("Estado", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(0.8f))
                Text("Cambio", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1.3f))
            }

            filasTabla.forEach { fila ->
                HorizontalDivider(color = Color.Gray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(fila.nombre, fontWeight = FontWeight.Medium, fontSize = 12.sp, modifier = Modifier.weight(1.1f))
                    Text(fila.valor, fontSize = 12.sp, modifier = Modifier.weight(0.8f))
                    Text(fila.estado, fontSize = 12.sp, modifier = Modifier.weight(0.8f))
                    Text(fila.cambio, fontSize = 12.sp, modifier = Modifier.weight(1.3f))
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Botón "Monitoreo" para guardar los datos visibles en MySQL
        //al dar click, se mandan los datos
        Button(
            onClick = { guardarDatosEnBaseDeDatos() },
            enabled = !guardando,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (guardando) "Guardando..." else "Monitoreo")
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = {
                try {
                    bluetoothSocket?.close()
                } catch (_: IOException) {
                }
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                context.startActivity(intent)
                (context as? Activity)?.finish()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cerrar sesión")
        }
    }

    if (mostrarDialogoDispositivos) {
        AlertDialog(
            onDismissRequest = { mostrarDialogoDispositivos = false },
            title = { Text("Selecciona tu ESP32") },
            text = {
                if (dispositivosVinculados.isEmpty()) {
                    Text("No hay dispositivos vinculados. Vincula 'ESP32_MOVILES' desde Ajustes de Bluetooth.")
                } else {
                    Column {
                        dispositivosVinculados.forEach { device ->
                            Text(
                                text = "${device.name ?: "Desconocido"} (${device.address})",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { conectarADispositivo(device) }
                                    .padding(vertical = 12.dp)
                            )
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mostrarDialogoDispositivos = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}