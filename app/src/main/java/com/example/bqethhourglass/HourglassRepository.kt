package com.example.bqethhourglass

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.FunctionReturnDecoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.Address
import org.web3j.abi.datatypes.Bool
import org.web3j.abi.datatypes.DynamicArray
import org.web3j.abi.datatypes.DynamicBytes
import org.web3j.abi.datatypes.DynamicStruct
import org.web3j.abi.datatypes.Function
import org.web3j.abi.datatypes.StaticStruct
import org.web3j.abi.datatypes.Type
import org.web3j.abi.datatypes.Utf8String
import org.web3j.abi.datatypes.generated.Bytes32
import org.web3j.abi.datatypes.generated.Uint128
import org.web3j.abi.datatypes.generated.Uint256
import org.web3j.crypto.Credentials
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.request.Transaction
import org.web3j.protocol.core.methods.response.EthCall
import org.web3j.protocol.http.HttpService
import java.math.BigInteger
import java.util.*

// Define the puzzle struct to match the ABI
class PuzzleTuple(
    val creator: Address,
    val t: Uint128,
    val reward: Uint128,
    val sdate: Uint256,
    val h3: Bytes32,
    val x: DynamicBytes
) : StaticStruct(creator, t, reward, sdate, h3, x) {
    constructor(values: List<Type<*>>) : this(
        values[0] as Address,
        values[1] as Uint128,
        values[2] as Uint128,
        values[3] as Uint256,
        values[4] as Bytes32,
        values[5] as DynamicBytes
    )
}

sealed class HourglassStatus {
    data object NoAddress : HourglassStatus()
    data class Active(
        val isTestMode: Boolean,
        val startDateMillis: Long,
        val percentComplete: Int,
        val estimatedDaysLeft: Int,
        val estimatedHoursLeft: Int,
    ) : HourglassStatus()
    data object Inactive : HourglassStatus() // Entered address, but no active hourglass (never had one or expired)
}

interface HourglassRepository {
    suspend fun fetchStatusFor(address: String): HourglassStatus
}

class Web3HourglassRepository(
    private val rpcUrl: String,
    private val contractAddress: String,
    private val testingNHex: String? = null,
) : HourglassRepository {

    private val web3j = Web3j.build(HttpService(rpcUrl))
    private val credentials = Credentials.create("0x0000000000000000000000000000000000000000000000000000000000000000") // Dummy credentials for read-only calls

    override suspend fun fetchStatusFor(address: String): HourglassStatus = withContext(Dispatchers.IO) {
        if (address.isBlank()) return@withContext HourglassStatus.NoAddress

        try {
            val normalizedAddress = address.trim().lowercase()
            println("DEBUG: Checking hourglass for address: $normalizedAddress")
            
            // Check if user has an active puzzle
            val hasNoActivePuzzle = callContractFunction(
                "hasNoActivePuzzleForPayload",
                listOf(Address(normalizedAddress)),
                listOf(object : TypeReference<Bytes32>() {})
            )
            
            val hasNoActivePuzzleValue = if (hasNoActivePuzzle.isNotEmpty()) {
                val bytes = hasNoActivePuzzle[0].value as ByteArray
                val hexString = "0x" + bytes.joinToString("") { "%02x".format(it) }
//                println("DEBUG: hasNoActivePuzzle result: $hexString")
                hexString
            } else {
//                println("DEBUG: hasNoActivePuzzle result: empty")
                "empty"
            }
            
            // If hasNoActivePuzzle returns a non-zero hash, it means there's NO active puzzle
            // If it returns all zeros (0x0000000000000000000000000000000000000000000000000000000000000000), there IS an active puzzle
            if (hasNoActivePuzzleValue != "0x0000000000000000000000000000000000000000000000000000000000000000") {
                println("DEBUG: No active puzzle found (non-zero hash), returning Inactive")
                return@withContext HourglassStatus.Inactive
            }

            // Get active puzzle details
            println("DEBUG: Calling getActivePuzzle...")
            val puzzleResult = callContractFunction(
                "getActivePuzzle",
                listOf(Address(normalizedAddress)),
                listOf(
                    object : TypeReference<Uint256>() {},
                    object : TypeReference<Address>() {},
                    object : TypeReference<org.web3j.abi.datatypes.DynamicBytes>() {},
                    object : TypeReference<org.web3j.abi.datatypes.DynamicBytes>() {},
                    object : TypeReference<Uint256>() {},
                    object : TypeReference<Bytes32>() {},
                    object : TypeReference<Uint256>() {},
                    object : TypeReference<Uint256>() {}
                )
            )

            println("DEBUG: getActivePuzzle result size: ${puzzleResult.size}")
//            if (puzzleResult.isNotEmpty()) {
//                println("DEBUG: Puzzle N: ${puzzleResult[2].value}")
//                println("DEBUG: Puzzle X: ${puzzleResult[3].value}")
//                println("DEBUG: Puzzle T: ${puzzleResult[4].value}")
//                println("DEBUG: Puzzle Sdate: ${puzzleResult[7].value}")
//            }

            if (puzzleResult.isEmpty()) {
                println("DEBUG: No puzzle result, returning Inactive")
                return@withContext HourglassStatus.Inactive
            }

            val puzzleN = puzzleResult[2].value.toString()
            val puzzleX = puzzleResult[3].value.toString()
            val puzzleT = (puzzleResult[4].value as BigInteger).toLong()
            val puzzleSdateBigInt = puzzleResult[7].value as BigInteger
            val puzzleSdate = puzzleSdateBigInt.toLong()
//            println("DEBUG: Puzzle Sdate (BigInt): $puzzleSdateBigInt")
//            println("DEBUG: Puzzle Sdate (Long): $puzzleSdate")

            // Check if this is a test mode puzzle
            val isTestMode = testingNHex != null && puzzleN.equals(testingNHex, ignoreCase = true)

            // Get seconds per 32 exp for time calculations first
            val secondsPer32ExpResult = callContractFunction(
                "getSecondsPer32Exp",
                listOf(),
                listOf(object : TypeReference<Uint128>() {})
            )

            val secondsPer32Exp = if (secondsPer32ExpResult.isNotEmpty()) {
                (secondsPer32ExpResult[0].value as BigInteger).toLong()
            } else {
                86400L // Default: 1 day in seconds
            }

            // Try to get the active chain for proper calculation
            println("DEBUG: Calling getActiveChain...")
            try {
                // Call getActiveChain and parse the response manually
                val chainData = getActiveChainData(normalizedAddress)
//                println("DEBUG: Parsed chain data: $chainData")
                
                // Calculate progress using chain analysis (exactly like React code)
                val (percentComplete, estimatedDaysLeft, estimatedHoursLeft) = calculateProgressFromChain(
                    chainData,
                    secondsPer32Exp,
                    isTestMode,
                    puzzleSdate,
                    puzzleT,
                    puzzleX
                )
                
                return@withContext HourglassStatus.Active(
                    isTestMode = isTestMode,
                    startDateMillis = puzzleSdate * 1000L,
                    percentComplete = percentComplete,
                    estimatedDaysLeft = estimatedDaysLeft,
                    estimatedHoursLeft = estimatedHoursLeft
                )
            } catch (e: Exception) {
                println("DEBUG: Error calling getActiveChain: ${e.message}")
                e.printStackTrace()
                
                // Try to get raw bytes for debugging
                try {
//                    println("DEBUG: Attempting to get raw bytes for debugging...")
                    val rawChainResult = callContractFunction(
                        "getActiveChain",
                        listOf(Address(normalizedAddress)),
                        listOf(object : TypeReference<DynamicBytes>() {})
                    )
//                    println("DEBUG: Raw chain result size: ${rawChainResult.size}")
//                    if (rawChainResult.isNotEmpty()) {
//                        val rawBytes = rawChainResult[0] as DynamicBytes
//                        println("DEBUG: Raw chain bytes length: ${rawBytes.value.size}")
//                        println("DEBUG: Raw chain bytes (first 200): ${rawBytes.value.take(200).joinToString("") { "%02x".format(it) }}")
//                        println("DEBUG: Raw chain bytes (all): ${rawBytes.value.joinToString("") { "%02x".format(it) }}")
//                    }
                } catch (rawE: Exception) {
                    println("DEBUG: Error getting raw bytes: ${rawE.message}")
                }
                
                // Use the React logic even if chain parsing fails
                val (percentComplete, estimatedDaysLeft, estimatedHoursLeft) = calculateProgressFromChain(
                    emptyList(), // Empty chain, will use single puzzle logic
                    secondsPer32Exp,
                    isTestMode,
                    puzzleSdate,
                    puzzleT,
                    puzzleX
                )
                
                return@withContext HourglassStatus.Active(
                    isTestMode = isTestMode,
                    startDateMillis = puzzleSdate * 1000L,
                    percentComplete = percentComplete,
                    estimatedDaysLeft = estimatedDaysLeft,
                    estimatedHoursLeft = estimatedHoursLeft
                )
            }

        } catch (e: Exception) {
            // Log error and return inactive status
            println("Error fetching hourglass status: ${e.message}")
            HourglassStatus.Inactive
        }
    }

    private fun callContractFunction(
        functionName: String,
        inputParameters: List<Type<*>>,
        outputParameters: List<TypeReference<*>>
    ): List<Type<*>> {
        println("DEBUG: Calling contract function: $functionName")
        println("DEBUG: Contract address: $contractAddress")
//        println("DEBUG: RPC URL: $rpcUrl")
        
        val function = Function(
            functionName,
            inputParameters,
            outputParameters
        )
        
        val encodedFunction = FunctionEncoder.encode(function)
//        println("DEBUG: Encoded function: $encodedFunction")
        
        val response: EthCall = web3j.ethCall(
            Transaction.createEthCallTransaction(
                credentials.address,
                contractAddress,
                encodedFunction
            ),
            DefaultBlockParameterName.LATEST
        ).send()

//        println("DEBUG: Response has error: ${response.hasError()}")
        if (response.hasError()) {
            println("DEBUG: Error message: ${response.error.message}")
            throw RuntimeException("Contract call failed: ${response.error.message}")
        }

//        println("DEBUG: Response value: ${response.value}")
//        println("DEBUG: Raw response: ${response.rawResponse}")
        
        val decoded = FunctionReturnDecoder.decode(
            response.value,
            function.outputParameters
        )
//        println("DEBUG: Decoded result size: ${decoded.size}")
        return decoded
    }

    // Data class to match the React puzzle structure
    data class PuzzleData(
        val t: BigInteger,
        val x: BigInteger,
        val reward: BigInteger,
        val sdate: BigInteger,
        val h3: String,
        val pid: BigInteger
    )
    
    private fun getActiveChainData(address: String): List<PuzzleData> {
        // Use manual parsing directly - Web3j automatic decoding fails for this complex type
//        println("DEBUG: Calling getActiveChain with manual parsing...")
        return getActiveChainDataManual(address)
    }
    
    private fun getActiveChainDataManual(address: String): List<PuzzleData> {
        // Manual parsing fallback
//        println("DEBUG: Calling getActiveChain with manual parsing...")

        val function = Function(
            "getActiveChain",
            listOf(Address(address)),
            listOf(object : TypeReference<DynamicBytes>() {})
        )
        
        val encodedFunction = FunctionEncoder.encode(function)
//        println("DEBUG: Encoded function: $encodedFunction")
        
        val response: EthCall = web3j.ethCall(
            Transaction.createEthCallTransaction(
                credentials.address,
                contractAddress,
                encodedFunction
            ),
            DefaultBlockParameterName.LATEST
        ).send()

//        println("DEBUG: Response has error: ${response.hasError()}")
        if (response.hasError()) {
            println("DEBUG: Error message: ${response.error.message}")
            throw RuntimeException("Contract call failed: ${response.error.message}")
        }

//        println("DEBUG: Response value length: ${response.value.length}")
        
        // Parse the raw hex response manually
        return parseChainDataFromHex(response.value)
    }
    
    private fun parseChainDataFromHex(hexResponse: String): List<PuzzleData> {
        // Remove 0x prefix if present
        val hex = if (hexResponse.startsWith("0x")) hexResponse.substring(2) else hexResponse
        
//        println("DEBUG: Parsing chain data from hex response")
//        println("DEBUG: Hex response length: ${hex.length}")
        
        // Convert hex to bytes
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
//        println("DEBUG: Converted to ${bytes.size} bytes")
        
        return parseChainData(bytes)
    }
    
    private fun parseChainData(chainBytes: ByteArray): List<PuzzleData> {
        val puzzles = mutableListOf<PuzzleData>()
        
//        println("DEBUG: Chain bytes length: ${chainBytes.size}")
        
        if (chainBytes.size < 32) {
            println("DEBUG: Chain data is too small")
            return puzzles
        }
        
        // Read the offset to the array data from the first 32 bytes
        val arrayDataOffset = 0
        
        // For dynamic arrays of structs with dynamic fields, the layout is:
        // 1. First 32 bytes: Offset to array data
        // 2. At array data offset: Array length (32 bytes)
        // 3. After array length: Array of offsets to each struct's FIXED fields (32 bytes each)
        // 4. Each struct's fixed fields are stored at the offset location
        // 5. Dynamic fields are stored separately and referenced by offsets within each struct
        
        // Read struct offsets (32 bytes each) starting after the array length
        var arraySizeOffset = arrayDataOffset + 32
        // Read the number of puzzles from the array size offset
        val numPuzzles = java.math.BigInteger(1, chainBytes.copyOfRange(arraySizeOffset, arraySizeOffset + 32)).toInt()
        println("DEBUG: Number of puzzles in chain: $numPuzzles")
        
        if (numPuzzles == 0) {
            println("DEBUG: No puzzles in chain")
            return puzzles
        }
        
        // Read struct offsets (32 bytes each) starting after the array size
        var structOffsetsStart = arraySizeOffset + 32
        var structOffsetPosition = arraySizeOffset + 32
        val structOffsets = mutableListOf<Long>()
        for (i in 0 until numPuzzles) {
            if (structOffsetPosition + 32 > chainBytes.size) {
                println("DEBUG: Not enough data for struct offset $i")
                break
            }
            val offsetBytes = chainBytes.copyOfRange(structOffsetPosition, structOffsetPosition + 32)
            val relativeStructOffset = java.math.BigInteger(1, offsetBytes).toLong()
            // Struct offsets are relative to the array data offset
            val absoluteStructOffset = structOffsetsStart + relativeStructOffset
//            println("DEBUG: Struct offset $i: reading from position $structOffsetPosition, relative offset: $relativeStructOffset, absolute: $absoluteStructOffset")
            structOffsets.add(absoluteStructOffset)
            structOffsetPosition += 32
        }
        
//        println("DEBUG: Struct offsets: $structOffsets")
        
        // Parse each struct according to ABI specification
        for ((index, structOffset) in structOffsets.withIndex()) {
            if (structOffset + 160 > chainBytes.size) {
                println("DEBUG: Not enough data for struct $index at offset $structOffset")
                break
            }
            
//            println("DEBUG: Parsing struct $index at offset $structOffset")
            
            var structPos = structOffset.toInt()
            
            // Debug: Show the first 160 bytes of this struct
            val structStart = structPos
            val structEnd = minOf(structStart + 160, chainBytes.size)
            val structHex = chainBytes.copyOfRange(structStart, structEnd).joinToString("") { "%02x".format(it) }
//            println("DEBUG: Puzzle $index - struct data (first 160 bytes): $structHex")
            
            // Read the actual struct fields starting from the struct offset
            // The struct offset points to where the struct's fixed fields begin
            val actualStructStart = structOffset.toInt()
            
            // Read creator (32 bytes) - address (20 bytes padded to 32)
            val creatorBytes = chainBytes.copyOfRange(actualStructStart, actualStructStart + 32)
            val creatorHex = creatorBytes.joinToString("") { "%02x".format(it) }
//            println("DEBUG: Puzzle $index - creator: $creatorHex")
            var fieldPos = actualStructStart + 32
            
            // Read t (32 bytes) - uint128 is padded to 32 bytes in ABI encoding
            val tBytes = chainBytes.copyOfRange(fieldPos, fieldPos + 32)
            val tBigInt = java.math.BigInteger(1, tBytes)
            // Keep as BigInteger for large numbers
            fieldPos += 32
//            println("DEBUG: Puzzle $index - t value: $tBigInt (hex: ${tBytes.joinToString("") { "%02x".format(it) }})")
            
            // Read reward (32 bytes) - uint128 is padded to 32 bytes in ABI encoding
            val rewardBytes = chainBytes.copyOfRange(fieldPos, fieldPos + 32)
            val rewardBigInt = java.math.BigInteger(1, rewardBytes)
            // Keep as BigInteger for large numbers
            fieldPos += 32
//            println("DEBUG: Puzzle $index - reward value: $rewardBigInt (hex: ${rewardBytes.joinToString("") { "%02x".format(it) }})")
            
            // Read sdate (32 bytes) - uint256
            val sdateBytes = chainBytes.copyOfRange(fieldPos, fieldPos + 32)
            val sdateBigInt = java.math.BigInteger(1, sdateBytes)
            fieldPos += 32
//            println("DEBUG: Puzzle $index - sdate: $sdateBigInt")
            
            // Read h3 (32 bytes) - bytes32
            val h3Bytes = chainBytes.copyOfRange(fieldPos, fieldPos + 32)
            val h3Hex = h3Bytes.joinToString("") { "%02x".format(it) }
            fieldPos += 32
//            println("DEBUG: Puzzle $index - h3: $h3Hex")
            
            // Read x offset (32 bytes) - this points to the dynamic x data
            val xOffsetBytes = chainBytes.copyOfRange(fieldPos, fieldPos + 32)
            val xOffset = java.math.BigInteger(1, xOffsetBytes)
            fieldPos += 32
//            println("DEBUG: Puzzle $index - xOffset: $xOffset")
            
            
            // Parse the dynamic x field
            // xOffset is relative to the beginning of the current puzzle struct
            val xDataStart = actualStructStart + xOffset.toInt()
            var xBigInt = java.math.BigInteger.ZERO
            
            if (xDataStart + 32 <= chainBytes.size) {
                // Read the length of the dynamic bytes
                val xLengthBytes = chainBytes.copyOfRange(xDataStart, xDataStart + 32)
                val xLength = java.math.BigInteger(1, xLengthBytes)
//                println("DEBUG: Puzzle $index - x length: $xLength")
                
                if (xLength.compareTo(java.math.BigInteger.ZERO) > 0 && 
                    xDataStart + 32 + xLength.toInt() <= chainBytes.size) {
                    // Read the actual x data
                    val xDataBytes = chainBytes.copyOfRange(xDataStart + 32, xDataStart + 32 + xLength.toInt())
                    xBigInt = java.math.BigInteger(1, xDataBytes)
//                    println("DEBUG: Puzzle $index - x data: ${xBigInt.toString(16)}")
                } else {
//                    println("DEBUG: Puzzle $index - x is zero (length 0)")
                }
            } else {
                println("DEBUG: Puzzle $index - x offset out of bounds")
            }
            
            // Create PuzzleData with all fields (pid is index for now)
            val puzzleData = PuzzleData(
                t = tBigInt,
                x = xBigInt,
                reward = rewardBigInt,
                sdate = sdateBigInt,
                h3 = h3Hex,
                pid = java.math.BigInteger.valueOf(index.toLong())
            )
            
            puzzles.add(puzzleData)
//            println("DEBUG: Puzzle $index - t: $tBigInt, x: $xBigInt, reward: $rewardBigInt, sdate: $sdateBigInt")
        }
        
        return puzzles
    }
    
    
    private fun calculateProgressFromRawResponse(
        secondsPer32Exp: Long,
        isTestMode: Boolean,
        startDateSeconds: Long,
        puzzleT: Long,
        puzzleX: String
    ): Triple<Int, Int, Int> {
        // Since Web3j is not properly decoding the complex return type,
        // we'll use a simplified calculation based on the current puzzle
//        println("DEBUG: Using simplified calculation due to Web3j decoding issues")
        
        var fullTime: Long = 0L
        var doneTime: Long = 0L
        var timeLeft: Long = 0L
        
        // Calculate based on current puzzle only
        if (!isTestMode) {
            val hours = exponentToHours(puzzleT, secondsPer32Exp)
            fullTime += hours
            if (puzzleX == "0x" || puzzleX == "0") {
                doneTime += hours
            } else {
                timeLeft += hours
            }
        } else {
            fullTime += 1L
            if (puzzleX == "0x" || puzzleX == "0") {
                doneTime += 1L
            } else {
                timeLeft += 1L
            }
        }
        
        println("DEBUG: Simplified calculation - fullTime: $fullTime, doneTime: $doneTime, timeLeft: $timeLeft")
        
        // Calculate percentage exactly like React
        val timeRemainingPercent = if (fullTime > 0) (timeLeft * 100) / fullTime else 100
        val percentComplete = 100 - timeRemainingPercent
        
        val daysLeft = timeLeft / 24
        val hoursLeft = timeLeft % 24
        
        println("DEBUG: Final calculation - timeRemainingPercent: $timeRemainingPercent, percentComplete: $percentComplete, daysLeft: $daysLeft, hoursLeft: $hoursLeft")
        
        return Triple(percentComplete.toInt(), daysLeft.toInt(), hoursLeft.toInt())
    }
    
    private fun calculateProgressFromChain(
        chainData: List<PuzzleData>,
        secondsPer32Exp: Long,
        isTestMode: Boolean,
        startDateSeconds: Long,
        puzzleT: Long,
        puzzleX: String
    ): Triple<Int, Int, Int> {
        // Implement the EXACT React logic from the provided code
//        println("DEBUG: Implementing exact React chain analysis logic")
        
        // React code: let full_time: bigint = 0n; let done_time: bigint = 0n; let time_left: bigint = 0n;
        var fullTime = java.math.BigInteger.ZERO
        var doneTime = java.math.BigInteger.ZERO
        var timeLeft = java.math.BigInteger.ZERO
        var lastKey = java.math.BigInteger.ZERO
        
        if (chainData.isNotEmpty()) {
//            println("DEBUG: Processing ${chainData.size} puzzles from chain")
            
            // React code: for (const [i, pz] of c.entries()) {
            for ((index, puzzle) in chainData.withIndex()) {
                val t = puzzle.t
                val x = puzzle.x
                val reward = puzzle.reward
                val sdate = puzzle.sdate
                val h3 = puzzle.h3
                val pid = puzzle.pid
                
//                println("DEBUG: Puzzle $index - t: $t, x: $x, reward: $reward, sdate: $sdate")
                
                // React logic: if (c.length !== TESTCHAIN_SIZE) {
                if (chainData.size != 16) { // TESTCHAIN_SIZE = 16
                    // React: let hours = exponentToHours(BigInt(pz.t),secsPer32Exp)
                    val hours = exponentToHours(t, secondsPer32Exp)
                    fullTime = fullTime.add(java.math.BigInteger.valueOf(hours))
                    
                    // React: if (pz.x === "0x" || 0n === BigInt(pz.x))
                    if (x.compareTo(java.math.BigInteger.ZERO) == 0) {
                        doneTime = doneTime.add(java.math.BigInteger.valueOf(hours))
                    } else {
                        timeLeft = timeLeft.add(java.math.BigInteger.valueOf(hours))
                        lastKey = pid
                    }
                } else {
                    // React: TEST MODE PUZZLE, just use 1/TESTCHAIN_SIZE
                    fullTime = fullTime.add(java.math.BigInteger.ONE)
                    if (x.compareTo(java.math.BigInteger.ZERO) == 0) {
                        doneTime = doneTime.add(java.math.BigInteger.ONE)
                    } else {
                        timeLeft = timeLeft.add(java.math.BigInteger.ONE)
                        lastKey = pid
                    }
                }
                
                // React: Handle last iteration
                if (index == chainData.size - 1) {
                    // React: puzzle.sdate = pz.sdate;
                    // React: puzzle.creator = p.creator;
                    // React: puzzle.x = BigInt(pz.x);
                    // React: puzzle.reward = pz.reward;
                    // React: puzzle.h3 = pz.h3;
                    
                    // React: if (BigInt(pz.x) !== 0n) {
//                    if (x.compareTo(java.math.BigInteger.ZERO) != 0) {
                        // React: puzzle.key = last_key;
                        // React: puzzle.t = Number(full_time);
//                        println("DEBUG: Last puzzle not solved, key: $lastKey, fullTime: $fullTime")
//                    }
                }
            }
        } else {
            // Fallback if no chain data
            println("DEBUG: No chain data, using single puzzle fallback")
            if (isTestMode) {
                fullTime = java.math.BigInteger.ONE
                if (puzzleX == "0x" || puzzleX == "0") {
                    doneTime = java.math.BigInteger.ONE
                } else {
                    timeLeft = java.math.BigInteger.ONE
                }
            } else {
                val hours = exponentToHours(puzzleT, secondsPer32Exp)
                fullTime = java.math.BigInteger.valueOf(hours)
                if (puzzleX == "0x" || puzzleX == "0") {
                    doneTime = java.math.BigInteger.valueOf(hours)
                } else {
                    timeLeft = java.math.BigInteger.valueOf(hours)
                }
            }
        }
        
//        println("DEBUG: Chain analysis - fullTime: $fullTime, doneTime: $doneTime, timeLeft: $timeLeft")
        
        // React: if (full_time !== 0n) {
        if (fullTime.compareTo(java.math.BigInteger.ZERO) != 0) {
            // React: puzzle.pct = (Number(time_left * 100n / full_time));
            val timeLeftPercent = timeLeft.multiply(java.math.BigInteger.valueOf(100)).divide(fullTime)
            val percentComplete = 100 - timeLeftPercent.toInt()
            
            // Calculate days and hours remaining (simplified for now)
            val estimatedDaysLeft = (timeLeft.toLong() / 24).toInt().coerceAtLeast(0)
            val estimatedHoursLeft = (timeLeft.toLong() % 24).toInt().coerceAtLeast(0)
            
//            println("DEBUG: Final calculation - timeLeftPercent: $timeLeftPercent, percentComplete: $percentComplete, daysLeft: $estimatedDaysLeft, hoursLeft: $estimatedHoursLeft")
            
            return Triple(percentComplete, estimatedDaysLeft, estimatedHoursLeft)
        } else {
            println("DEBUG: No time data available")
            return Triple(0, 0, 0)
        }
    }
    
    private fun calculateProgressFromParsedChain(
        chainPuzzles: List<Pair<Long, Boolean>>,
        secondsPer32Exp: Long,
        isTestMode: Boolean,
        startDateSeconds: Long,
        puzzleT: Long,
        puzzleX: String
    ): Triple<Int, Int, Int> {
        // Implement the EXACT React logic from Wizard.tsx lines 470-519
        println("DEBUG: Implementing exact React chain analysis logic with parsed data")
        
        var fullTime: Long = 0L
        var doneTime: Long = 0L
        var timeLeft: Long = 0L
        
        if (chainPuzzles.isNotEmpty()) {
            println("DEBUG: Processing ${chainPuzzles.size} puzzles from chain")
            
            for ((index, puzzle) in chainPuzzles.withIndex()) {
                val t = puzzle.first
                val isSolved = puzzle.second
                
                println("DEBUG: Puzzle $index - t: $t, isSolved: $isSolved")
                
                val puzzleTime = if (isTestMode) 1L else exponentToHours(t, secondsPer32Exp)
                fullTime += puzzleTime
                
                if (isSolved) {
                    doneTime += puzzleTime
                } else {
                    timeLeft += puzzleTime
                }
            }
        } else {
            // Fallback to single puzzle calculation
            println("DEBUG: No chain data, using single puzzle fallback")
            if (isTestMode) {
                fullTime += 1L
                if (puzzleX == "0x" || puzzleX == "0") {
                    doneTime += 1L
                } else {
                    timeLeft += 1L
                }
            } else {
                val hours = exponentToHours(puzzleT, secondsPer32Exp)
                fullTime += hours
                if (puzzleX == "0x" || puzzleX == "0") {
                    doneTime += hours
                } else {
                    timeLeft += hours
                }
            }
        }
        
        println("DEBUG: Chain analysis - fullTime: $fullTime, doneTime: $doneTime, timeLeft: $timeLeft")
        
        // Calculate percentage exactly like React line 519: puzzle.pct = (Number(time_left * 100n / full_time))
        // But remember: puzzle.pct is the percentage of time REMAINING, not completed
        // The React app displays (100 - puzzle.pct) as the completion percentage
        val timeRemainingPercent = if (fullTime > 0) {
            ((timeLeft * 100) / fullTime).toInt().coerceIn(0, 100)
        } else {
            0
        }
        
        // Convert to completion percentage (like React line 179: 100 - puzzle.pct)
        val percentComplete = 100 - timeRemainingPercent
        
        // Calculate days and hours remaining
        val estimatedDaysLeft = (timeLeft / 24).toInt().coerceAtLeast(0)
        val estimatedHoursLeft = (timeLeft % 24).toInt().coerceAtLeast(0)
        
        println("DEBUG: Final calculation - timeRemainingPercent: $timeRemainingPercent, percentComplete: $percentComplete, daysLeft: $estimatedDaysLeft, hoursLeft: $estimatedHoursLeft")
        
        return Triple(percentComplete, estimatedDaysLeft, estimatedHoursLeft)
    }
    
    private fun calculateProgressSimplified(
        startDateSeconds: Long,
        totalTimeSeconds: Long,
        secondsPer32Exp: Long,
        isTestMode: Boolean
    ): Triple<Int, Int, Int> {
        val currentTimeSeconds = System.currentTimeMillis() / 1000L
        val elapsedSeconds = currentTimeSeconds - startDateSeconds
        
        // Simplified calculation based on elapsed time
        val percentComplete = if (totalTimeSeconds > 0) {
            ((elapsedSeconds * 100) / totalTimeSeconds).toInt().coerceIn(0, 100)
        } else {
            0
        }
        
        val remainingSeconds = totalTimeSeconds - elapsedSeconds
        val estimatedDaysLeft = (remainingSeconds / 86400).toInt().coerceAtLeast(0)
        val estimatedHoursLeft = ((remainingSeconds % 86400) / 3600).toInt().coerceAtLeast(0)
        
        return Triple(percentComplete, estimatedDaysLeft, estimatedHoursLeft)
    }
    
    private fun exponentToHours(exponent: Long, secondsPer32Exp: Long): Long {
        // This should match the React exponentToHours function
        // For now, use a simplified calculation
        return (exponent * secondsPer32Exp) / 3600L // Convert seconds to hours
    }
    
    private fun exponentToHours(exponent: BigInteger, secondsPer32Exp: Long): Long {
        // Match the React implementation exactly:
        // const Exp32: bigint = BigInt(2n**32n);
        // const seconds: bigint = BigInt(e)*BigInt(secPer32Exp)/Exp32;
        // return seconds/3600n;
        
        val exp32 = BigInteger.valueOf(2).pow(32) // 2^32
        val secondsPer32ExpBigInt = BigInteger.valueOf(secondsPer32Exp)
        val seconds = exponent.multiply(secondsPer32ExpBigInt).divide(exp32)
        val hours = seconds.divide(BigInteger.valueOf(3600))
        
        // Convert to Long safely
        return if (hours.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) <= 0) {
            hours.toLong()
        } else {
            println("DEBUG: exponentToHours result too large for Long: $hours, using max value")
            Long.MAX_VALUE
        }
    }
}
