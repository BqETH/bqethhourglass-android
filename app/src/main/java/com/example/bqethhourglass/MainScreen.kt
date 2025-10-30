package com.example.bqethhourglass

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun MainScreen(
    viewModel: HourglassViewModel,
    activity: ComponentActivity,
    onAddressInputClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    var showMenu by remember { mutableStateOf(false) }
    
    val pullRefreshState = rememberPullRefreshState(
        refreshing = ui.isLoading,
        onRefresh = { viewModel.fetch() }
    )
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("BqETH Hourglass") },
                actions = {
                    IconButton(onClick = { showMenu = !showMenu }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = modifier
                .padding(paddingValues)
                .pullRefresh(pullRefreshState)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Company Logo - Clickable to visit website
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://bqeth.com"))
                            activity.startActivity(intent)
                        },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.bqeth_logo_black),
                            contentDescription = "BqETH Logo",
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
                
                // Main content based on state
                when {
                    ui.isLoading -> {
                        LoadingCard()
                    }
                    ui.hasSavedAddress && ui.status is HourglassStatus.Active -> {
                        val activeStatus = ui.status as HourglassStatus.Active
                        ActiveHourglassCard(
                            status = activeStatus,
                            onChangeAddress = onAddressInputClick
                        )
                    }
                    ui.hasSavedAddress && ui.status is HourglassStatus.Inactive -> {
                        InactiveHourglassCard(
                            onChangeAddress = onAddressInputClick
                        )
                    }
                    else -> {
                        WelcomeCard(
                            onEnterAddress = onAddressInputClick,
                            onOpenFullApp = {
                                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://BqETH.xyz"))
                                activity.startActivity(intent)
                            }
                        )
                    }
                }
                
                // Error message
                ui.errorMessage?.let { error ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text(
                            text = "Error: $error",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
            
            // Dropdown menu
            if (showMenu) {
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (ui.hasSavedAddress) {
                        DropdownMenuItem(
                            text = { Text("Change Address") },
                            onClick = {
                                showMenu = false
                                onAddressInputClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Address") },
                            onClick = {
                                showMenu = false
                                viewModel.clearAddress()
                            }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Enter Address") },
                            onClick = {
                                showMenu = false
                                onAddressInputClick()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Visit Website") },
                        onClick = {
                            showMenu = false
                            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://bqeth.com"))
                            activity.startActivity(intent)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Open Full App") },
                        onClick = {
                            showMenu = false
                            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://BqETH.xyz"))
                            activity.startActivity(intent)
                        }
                    )
                }
            }
            
            PullRefreshIndicator(
                refreshing = ui.isLoading,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

@Composable
fun LoadingCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text("Loading hourglass status...")
        }
    }
}

@Composable
fun ActiveHourglassCard(
    status: HourglassStatus.Active,
    onChangeAddress: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (status.isTestMode) 
                MaterialTheme.colorScheme.tertiaryContainer 
            else 
                MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hourglass visual
            AnimatedHourglassVisualization(
                percentComplete = status.percentComplete,
                isTestMode = status.isTestMode,
                modifier = Modifier.size(200.dp)
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = if (status.isTestMode) "Test Mode Hourglass" else "Hourglass Active",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
//            val started = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(status.startDateMillis))
//            val started = SimpleDateFormat("MM-dd-yyyy HH:mm").format(Date(status.startDateMillis))
//            Text(text = "Started: $started", style = MaterialTheme.typography.bodyMedium)
            
//            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Completion: ${status.percentComplete}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Time left: ${status.estimatedDaysLeft}d ${status.estimatedHoursLeft}h",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Button(
                onClick = onChangeAddress,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Change Address")
            }
        }
    }
}

@Composable
fun InactiveHourglassCard(
    onChangeAddress: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "No Active Hourglass",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "This address doesn't have an active hourglass",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Button(
                onClick = onChangeAddress,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Change Address")
            }
        }
    }
}

@Composable
fun WelcomeCard(
    onEnterAddress: () -> Unit,
    onOpenFullApp: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Welcome to BqETH Hourglass",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "Enter your Ethereum address to view your hourglass status. Tap the logo above to visit our website.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onEnterAddress,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enter Address")
                }
                
                OutlinedButton(
                    onClick = onOpenFullApp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Full Application")
                }
            }
        }
    }
}
