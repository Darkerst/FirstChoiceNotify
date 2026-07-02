package com.firstchoice.notify

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipData
import android.content.ClipboardManager
import androidx.core.content.getSystemService

private val IndigoPrimary = Color(0xFF3F51B5)
private val IndigoDark = Color(0xFF303F9F)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        CrashHandler.install(this)
        super.onCreate(savedInstanceState)

        val lastCrash = CrashHandler.getLastCrash(this)

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(primary = IndigoPrimary)
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (lastCrash != null) {
                        CrashScreen(
                            trace = lastCrash,
                            onDismiss = {
                                CrashHandler.clearLastCrash(this@MainActivity)
                                recreate()
                            }
                        )
                    } else {
                        NotifyScreen()
                    }
                }
            }
        }
    }
}

private const val SIGNATURE = "First Choice Computers"

private val PRESET_MESSAGES = listOf(
    "Uw computer is Klaar!",
    "Uw Laptop is klaar!",
    "Bestelling ligt klaar!"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotifyScreen() {
    val context = LocalContext.current

    var phone by remember { mutableStateOf("+31") }
    var message by remember { mutableStateOf(SIGNATURE) }

    val attachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            sendAttachmentViaWhatsApp(context, uri, message)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("First Choice Notify") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = IndigoPrimary,
                    titleContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Telefoonnummer") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )

            PRESET_MESSAGES.forEach { preset ->
                Button(
                    onClick = { message = "$preset\n\n$SIGNATURE" },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE0E0E0),
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(preset)
                }
            }

            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("Bericht") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { sendViaWhatsApp(context, phone, message) },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoDark)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
                    Text(" Ok", color = Color.White, fontWeight = FontWeight.Medium)
                }

                Button(
                    onClick = { attachmentLauncher.launch("*/*") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE0E0E0),
                        contentColor = Color.Black
                    )
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null)
                    Text(" Bijlage")
                }
            }
        }
    }
}

/**
 * Opens WhatsApp with the given phone number and message pre-filled,
 * using WhatsApp's "click to chat" web endpoint. The user still has to
 * tap Send inside WhatsApp themselves.
 */
private fun sendViaWhatsApp(context: android.content.Context, phone: String, message: String) {
    val digitsOnly = phone.filter { it.isDigit() }
    if (digitsOnly.isBlank()) {
        Toast.makeText(context, "Vul een geldig telefoonnummer in", Toast.LENGTH_SHORT).show()
        return
    }

    val url = "https://api.whatsapp.com/send?phone=$digitsOnly&text=${Uri.encode(message)}"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Kan WhatsApp niet openen", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Shares a picked file to WhatsApp directly (if installed), with the
 * current message as accompanying text. Falls back to the system share
 * sheet if WhatsApp isn't installed. Note: unlike the text-only flow,
 * WhatsApp's share intent can't target a specific phone number, so the
 * user picks the chat manually inside WhatsApp.
 */
private fun sendAttachmentViaWhatsApp(context: android.content.Context, uri: Uri, message: String) {
    val mimeType = context.contentResolver.getType(uri) ?: "*/*"

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, message)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setPackage("com.whatsapp")
    }

    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(fallback, "Bijlage delen"))
    }
}

@Composable
private fun CrashScreen(trace: String, onDismiss: () -> Unit) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "De app is gecrasht. Je kunt de foutmelding hieronder selecteren en kopiëren:",
            modifier = Modifier.padding(bottom = 8.dp)
        )

        SelectionContainer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
        ) {
            Text(
                text = trace,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Button(onClick = {
                val clipboard = context.getSystemService<ClipboardManager>()
                clipboard?.setPrimaryClip(ClipData.newPlainText("Crash trace", trace))
                Toast.makeText(context, "Foutmelding gekopieerd", Toast.LENGTH_SHORT).show()
            }) {
                Text("Kopiëren")
            }
            Button(onClick = onDismiss) {
                Text("OK, opnieuw proberen")
            }
        }
    }
}
