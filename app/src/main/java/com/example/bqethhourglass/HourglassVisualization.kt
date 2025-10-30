package com.example.bqethhourglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

private fun DrawScope.drawRealisticHourglass(
    percentComplete: Int,
    isTestMode: Boolean,
    size: androidx.compose.ui.geometry.Size
) {
    val width = size.width
    val height = size.height
    val centerX = width / 2f
    val centerY = height / 2f
    
    // Colors based on the reference image
    val capColor = Color(0xFF4A90A4) // Teal caps/base
    val glassColor = Color(0xFF87CEEB) // Light blue glass tint
    val sandColor = Color(0xFFFFD700) // Golden sand
    var sandGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFD700), // Golden yellow
            Color(0xFFFFA500)  // Orange-yellow
        )
    )
    if (isTestMode) {
        sandGradient = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF7FFF00),  // Chartreuse
                Color(0xFF228B22) // Forest Green
            )
        )
    }
    
    // Hourglass dimensions based on the reference
    val capHeight = height * 0.08f
    val topChamberHeight = height * 0.35f
    val bottomChamberHeight = height * 0.35f
    val neckHeight = height * 0.14f
    val topChamberWidth = width * 0.6f
    val bottomChamberWidth = width * 0.6f
    val neckWidth = width * 0.12f
    
    // Calculate positions
    val topCapY = 0f
    val topChamberTop = topCapY + capHeight
    val topChamberBottom = topChamberTop + topChamberHeight
    val neckTop = topChamberBottom
    val neckBottom = neckTop + neckHeight
    val bottomChamberTop = neckBottom
    val bottomChamberBottom = bottomChamberTop + bottomChamberHeight
    val bottomCapY = bottomChamberBottom
    
    // Draw top cap
    drawRoundRect(
        color = capColor,
        topLeft = Offset(centerX - topChamberWidth/2 - 4.dp.toPx(), topCapY),
        size = androidx.compose.ui.geometry.Size(topChamberWidth + 8.dp.toPx(), capHeight),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
    )
    
    // Draw bottom cap
    drawRoundRect(
        color = capColor,
        topLeft = Offset(centerX - bottomChamberWidth/2 - 4.dp.toPx(), bottomCapY),
        size = androidx.compose.ui.geometry.Size(bottomChamberWidth + 8.dp.toPx(), capHeight),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
    )
    
    // Create hourglass glass outline with curved sides
    val glassPath = Path().apply {
        // Top chamber - curved sides
        moveTo(centerX - topChamberWidth/2, topChamberTop)
        lineTo(centerX + topChamberWidth/2, topChamberTop)
        lineTo(centerX + neckWidth/2, neckTop)
        lineTo(centerX - neckWidth/2, neckTop)
        close()
        
        // Bottom chamber - curved sides
        moveTo(centerX - bottomChamberWidth/2, bottomChamberBottom)
        lineTo(centerX + bottomChamberWidth/2, bottomChamberBottom)
        lineTo(centerX + neckWidth/2, neckBottom)
        lineTo(centerX - neckWidth/2, neckBottom)
        close()
    }
    
    // Draw glass outline with subtle blue tint
    drawPath(
        path = glassPath,
        color = glassColor,
        style = Stroke(width = 3.dp.toPx())
    )
    
    // Calculate sand distribution based on percentComplete
    // percentComplete: 0 = all sand in top, 100 = all sand in bottom
    val topSandAmount = (100 - percentComplete) / 100f
    val bottomSandAmount = percentComplete / 100f
    
    // Calculate total volume of each chamber for proper scaling
    val topChamberVolume = (topChamberWidth + neckWidth) * topChamberHeight / 2f
    val bottomChamberVolume = (bottomChamberWidth + neckWidth) * bottomChamberHeight / 2f
    val totalVolume = topChamberVolume + bottomChamberVolume
    
    // Scale sand amounts by volume, not height
    val topSandVolume = topChamberVolume * topSandAmount
    val bottomSandVolume = bottomChamberVolume * bottomSandAmount
    
    // Debug output for volume calculations
    println("DEBUG: Volume scaling - topChamberVolume: $topChamberVolume, bottomChamberVolume: $bottomChamberVolume, totalVolume: $totalVolume")
    println("DEBUG: Sand volumes - topSandVolume: $topSandVolume, bottomSandVolume: $bottomSandVolume, percentComplete: $percentComplete")
    
    // Draw sand in top chamber if there's any
    if (topSandAmount > 0.01f) {
        // Simplified volume-based height calculation
        // Use the ratio of desired volume to total chamber volume to scale height
        val topSandHeight = if (topSandVolume > 0f && topChamberVolume > 0f) {
            val volumeRatio = topSandVolume / topChamberVolume
            topChamberHeight * volumeRatio.coerceIn(0f, 1f)
        } else {
            topChamberHeight * topSandAmount // Fallback to height-based
        }
        val topSandY = topChamberBottom - topSandHeight
        
        // Calculate the sand width at the current level using trapezoid geometry
        // The sand width varies linearly from topChamberWidth at the top to neckWidth at the bottom
        val sandLevelFromTop = topSandY - topChamberTop
        val sandWidthAtLevel = topChamberWidth - (topChamberWidth - neckWidth) * (sandLevelFromTop / topChamberHeight)
        
        // Debug output to verify calculations
        println("DEBUG: Top sand - topSandHeight: $topSandHeight, topSandY: $topSandY, sandLevelFromTop: $sandLevelFromTop, sandWidthAtLevel: $sandWidthAtLevel")
        
        // Create sand pile that follows the trapezoid geometry
        val topSandPath = Path().apply {
            // Start from the top edge of sand pile with calculated width
            moveTo(centerX - sandWidthAtLevel/2, topSandY)
            lineTo(centerX + sandWidthAtLevel/2, topSandY)
            
            // Follow the right glass wall down to the neck
            lineTo(centerX + neckWidth/2, neckTop)
            
            // Follow the left glass wall up to the neck
            lineTo(centerX - neckWidth/2, neckTop)
            
            // Close the path back to start
            close()
        }
        
        // Draw the sand following the glass shape
        drawPath(
            path = topSandPath,
            brush = sandGradient
        )
    }
    
    // Draw sand in bottom chamber if there's any
    if (bottomSandAmount > 0.01f) {
        // Simplified volume-based height calculation
        // Use the ratio of desired volume to total chamber volume to scale height
        val bottomSandHeight = if (bottomSandVolume > 0f && bottomChamberVolume > 0f) {
            val volumeRatio = bottomSandVolume / bottomChamberVolume
            bottomChamberHeight * volumeRatio.coerceIn(0f, 1f)
        } else {
            bottomChamberHeight * bottomSandAmount // Fallback to height-based
        }
        val bottomSandY = bottomChamberBottom - bottomSandHeight
        
        // Calculate the sand width at the current level using trapezoid geometry
        // The sand width varies linearly from neckWidth at the top to bottomChamberWidth at the bottom
        val sandLevelFromBottom = bottomChamberBottom - bottomSandY
        val sandWidthAtLevel = neckWidth * (sandLevelFromBottom / bottomChamberHeight)
        
        // Debug output to verify calculations
        println("DEBUG: Bottom sand - bottomSandHeight: $bottomSandHeight, bottomSandY: $bottomSandY, sandLevelFromBottom: $sandLevelFromBottom, sandWidthAtLevel: $sandWidthAtLevel")
        
        // Create sand pile that follows the trapezoid geometry
        val bottomSandPath = Path().apply {
            // Start from the sand level with calculated width
            moveTo(centerX - sandWidthAtLevel/2, bottomSandY)
            lineTo(centerX + sandWidthAtLevel/2, bottomSandY)
            
            // Follow the right glass wall down to the bottom
            lineTo(centerX + bottomChamberWidth/2, bottomChamberBottom)
            
            // Follow the left glass wall up to the bottom
            lineTo(centerX - bottomChamberWidth/2, bottomChamberBottom)
            
            // Close the path back to start
            close()
        }
        
        // Draw the sand following the glass shape
        drawPath(
            path = bottomSandPath,
            brush = sandGradient
        )
    }
    
    // Draw falling sand stream if not complete
    if (percentComplete in 1..98) {
        val streamWidth = 1.5.dp.toPx()
        val streamX = centerX - streamWidth/2
        
        // Falling sand stream - more realistic and centered
        drawRect(
            color = sandColor,
            topLeft = Offset(streamX, neckTop + 1.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(streamWidth, neckHeight - 2.dp.toPx())
        )
        
        // Add some sand particles for realism
        for (i in 0..3) {
            val particleY = neckTop + (i * neckHeight / 4f)
            val particleX = centerX + (if (i % 2 == 0) -0.5f else 0.5f) * streamWidth
            drawCircle(
                color = sandColor,
                radius = 0.5.dp.toPx(),
                center = Offset(particleX, particleY)
            )
        }
    }
    
    // Add glass highlights for 3D effect
    val highlightPath = Path().apply {
        // Top chamber highlight
        moveTo(centerX - topChamberWidth/2 + 4.dp.toPx(), topChamberTop + 2.dp.toPx())
        lineTo(centerX - topChamberWidth/4, topChamberTop + 2.dp.toPx())
        lineTo(centerX - neckWidth/4, neckTop - 2.dp.toPx())
        lineTo(centerX - neckWidth/2 + 4.dp.toPx(), neckTop - 2.dp.toPx())
        close()
        
        // Bottom chamber highlight
        moveTo(centerX - bottomChamberWidth/2 + 4.dp.toPx(), bottomChamberBottom - 2.dp.toPx())
        lineTo(centerX - bottomChamberWidth/4, bottomChamberBottom - 2.dp.toPx())
        lineTo(centerX - neckWidth/4, neckBottom + 2.dp.toPx())
        lineTo(centerX - neckWidth/2 + 4.dp.toPx(), neckBottom + 2.dp.toPx())
        close()
    }
    
    drawPath(
        path = highlightPath,
        color = Color.White.copy(alpha = 0.3f)
    )
    
    // Add subtle shadow
    val shadowPath = Path().apply {
        // Top chamber shadow
        moveTo(centerX + topChamberWidth/2 - 2.dp.toPx(), topChamberTop)
        lineTo(centerX + topChamberWidth/4, topChamberTop)
        lineTo(centerX + neckWidth/4, neckTop)
        lineTo(centerX + neckWidth/2 - 2.dp.toPx(), neckTop)
        close()
        
        // Bottom chamber shadow
        moveTo(centerX + bottomChamberWidth/2 - 2.dp.toPx(), bottomChamberBottom)
        lineTo(centerX + bottomChamberWidth/4, bottomChamberBottom)
        lineTo(centerX + neckWidth/4, neckBottom)
        lineTo(centerX + neckWidth/2 - 2.dp.toPx(), neckBottom)
        close()
    }
    
    drawPath(
        path = shadowPath,
        color = Color.Black.copy(alpha = 0.1f)
    )
}

@Composable
fun AnimatedHourglassVisualization(
    percentComplete: Int,
    isTestMode: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRealisticHourglass(
                percentComplete = percentComplete,
                isTestMode = isTestMode,
                size = size
            )
        }
        
    }
}


