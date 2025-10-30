package com.example.bqethhourglass

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import com.example.bqethhourglass.ui.theme.BqETHHourglassTheme
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// Test Address: 0x242331a4F5Ef4D6c581d7e415cc6De12d09bc8b3
class MainActivity : ComponentActivity() {
    private val addressInputLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val address = result.data?.getStringExtra("address")
            if (!address.isNullOrBlank()) {
                viewModel.saveAddress(address)
            }
        }
    }
    
    private lateinit var viewModel: HourglassViewModel
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        val repo = Web3HourglassRepository(
            rpcUrl = "https://polygon-mainnet.infura.io/v3/2M4A8YNyz0TpMiTdb8wQ8sSUavi", // http://195.35.8.77:8546/137
            contractAddress = "0x52f6fa85bb5bdb70898828af1d7098744ff62c57",
            testingNHex = "0x36da36ef00062a5b988efd0df129f8b8bd4a56d143dbbb3633e6729b7099238623f2115aaad348c64dec719cb66f99add07eea357a69f1867bdec91895e3c737fd8579b0598f660cf6ddd95426aab89afcc062e83fb5f5e43ef54f828c5ca1cefdc083b2497641b0ddfe3d5cc86bc84c7b47714c4cfe96e75b4d9d03cbaa4c9b017c20d28ddd796079f7c3c5de3916329be7fcee168c129180225ad8494520ce53348936dbd6060de15c994df2d8d47d26d1919fee4d405f42f0868962168a23912b3a198abf7b5b600c75868f3a66ae5bd61217867add8618e049992abe8a0464c5d9cad69c0c57a84d14912ebb22f393fdcba2ba0eaf02fb10329e38224ea3",
        )
        val preferencesManager = PreferencesManager(this)
        val factory = HourglassViewModelFactory(repo, preferencesManager)
        viewModel = ViewModelProvider(this, factory)[HourglassViewModel::class.java]
        
        setContent {
            BqETHHourglassTheme {
                MainScreen(
                    viewModel = viewModel, 
                    activity = this,
                    onAddressInputClick = {
                        val intent = Intent(this, AddressInputActivity::class.java)
                        addressInputLauncher.launch(intent)
                    }
                )
            }
        }
    }
}

@Composable
fun HourglassScreen(vm: HourglassViewModel, activity: ComponentActivity, modifier: Modifier = Modifier) {
    val ui by vm.uiState.collectAsState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            text = "Hourglass Status",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        
        TextField(
            value = ui.address,
            onValueChange = vm::setAddress,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Blockchain address") }
        )
        Spacer(Modifier.height(12.dp))
        
        Button(
            onClick = { vm.fetch() }, 
            enabled = !ui.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (ui.isLoading) "Fetching..." else "Fetch Status")
        }
        
        Spacer(Modifier.height(24.dp))
        
        when (val s = ui.status) {
            is HourglassStatus.NoAddress -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Enter an address to view hourglass status")
                    }
                }
            }
            is HourglassStatus.Inactive -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No active hourglass for this address")
                    }
                }
            }
            is HourglassStatus.Active -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (s.isTestMode) 
                            MaterialTheme.colorScheme.tertiaryContainer 
                        else 
                            MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Hourglass visual
                        HourglassVisual(
                            percentComplete = s.percentComplete,
                            isTestMode = s.isTestMode,
                            modifier = Modifier.size(120.dp)
                        )
                        
                        Spacer(Modifier.height(16.dp))
                        
                        Text(
                            text = if (s.isTestMode) "Test Mode Hourglass" else "Hourglass Active",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        
                        Spacer(Modifier.height(8.dp))
                        
                        val started = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(s.startDateMillis))
                        Text(text = "Started: $started", style = MaterialTheme.typography.bodyMedium)
                        
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Completion: ${s.percentComplete}%",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Time left: ${s.estimatedDaysLeft}d ${s.estimatedHoursLeft}h",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
        
        ui.errorMessage?.let { err ->
            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = "Error: $err",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
        
        Spacer(Modifier.height(24.dp))
        
        Button(
            onClick = {
                val url = "https://BqETH.xyz" 
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                activity.startActivity(intent)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Open Full Application")
        }
    }
}

@Composable
fun HourglassVisual(
    percentComplete: Int,
    isTestMode: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val centerX = width / 2f
            val centerY = height / 2f
            
            // Hourglass outline
            val path = Path().apply {
                // Top half (wider)
                moveTo(centerX - width * 0.3f, 0f)
                lineTo(centerX + width * 0.3f, 0f)
                lineTo(centerX + width * 0.15f, centerY)
                lineTo(centerX - width * 0.15f, centerY)
                close()
                
                // Bottom half (wider)
                moveTo(centerX - width * 0.3f, height)
                lineTo(centerX + width * 0.3f, height)
                lineTo(centerX + width * 0.15f, centerY)
                lineTo(centerX - width * 0.15f, centerY)
                close()
            }
            
            // Draw hourglass outline
            drawPath(
                path = path,
                color = if (isTestMode) Color(0xFF9C27B0) else Color(0xFF2196F3),
                style = Stroke(width = 4.dp.toPx())
            )
            
            // Draw sand level based on completion percentage
            val sandLevel = (100 - percentComplete) / 100f
            val sandColor = if (isTestMode) Color(0xFFE1BEE7) else Color(0xFFFFC107)
            
            if (sandLevel > 0.5f) {
                // Sand in top half
                val topSandHeight = (height * 0.5f) * (sandLevel - 0.5f) * 2f
                drawRect(
                    color = sandColor,
                    topLeft = Offset(centerX - width * 0.15f, 0f),
                    size = androidx.compose.ui.geometry.Size(width * 0.3f, topSandHeight)
                )
            }
            
            if (sandLevel < 0.5f) {
                // Sand in bottom half
                val bottomSandHeight = (height * 0.5f) * (0.5f - sandLevel) * 2f
                drawRect(
                    color = sandColor,
                    topLeft = Offset(centerX - width * 0.15f, height - bottomSandHeight),
                    size = androidx.compose.ui.geometry.Size(width * 0.3f, bottomSandHeight)
                )
            }
        }
    }
}

// Preview removed for now due to complexity