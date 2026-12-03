package com.example.proyectobd

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                LoginScreen()
            }
        }
    }
}

//conexión con la base de datos de USUARIOS
@Composable
fun LoginScreen() {
    val context = LocalContext.current
    var correo by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val urlLogin = "http://localhost/Android_login/login.php"

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Iniciar Sesión", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = correo,
            onValueChange = { correo = it },
            label = { Text("Correo electrónico") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Contraseña") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(20.dp))

        //botón para ingresar con usuario
        Button(
            onClick = {
                if (correo.isBlank() || password.isBlank()) {
                    Toast.makeText(context, "Ingresa correo y contraseña", Toast.LENGTH_SHORT).show()
                    return@Button
                }

                val jsonBody = JSONObject().apply {
                    put("correo", correo.trim())
                    put("password", password)
                }

                val request = JsonObjectRequest(
                    Request.Method.POST, urlLogin, jsonBody,
                    { response ->
                        val success = response.optBoolean("success", false)
                        val mensaje = response.optString("mensaje", "")
                        Toast.makeText(context, mensaje, Toast.LENGTH_SHORT).show()

                        //al aceptar, se mandan los datos a la base de monitoreo
                        if (success) {
                            val usuarioID = response.optInt("id", 0)
                            val nombre = response.optString("nombre", "")
                            val intent = Intent(context, HomeActivity::class.java).apply {
                                putExtra("USUARIO_ID", usuarioID)
                                putExtra("NOMBRE_USUARIO", nombre)
                            }
                            context.startActivity(intent)
                        }
                    },
                    { error ->
                        Toast.makeText(context, "Error: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                )
                Volley.newRequestQueue(context).add(request)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Ingresar")
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = {
                context.startActivity(Intent(context, RegistroActivity::class.java))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Crear cuenta nueva")
        }
    }
}