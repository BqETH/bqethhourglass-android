#!/bin/bash

# Contract address and RPC URL from the Android app
CONTRACT_ADDRESS="0x52f6fa85bb5bdb70898828af1d7098744ff62c57"
RPC_URL="https://polygon-mainnet.infura.io/v3/2M4A8YNyz0TpMiTdb8wQ8sSUavi"
TEST_ADDRESS="0x242331a4F5Ef4D6c581d7e415cc6De12d09bc8b3"

# Function selector for getActiveChain(address)
FUNCTION_SELECTOR="0x7cfd766f"

# Pad the address to 32 bytes (64 hex characters)
PADDED_ADDRESS=$(echo "$TEST_ADDRESS" | sed 's/0x//' | tr '[:upper:]' '[:lower:]' | sed 's/^/000000000000000000000000/')

# Full data payload
DATA="$FUNCTION_SELECTOR$PADDED_ADDRESS"

echo "Contract Address: $CONTRACT_ADDRESS"
echo "RPC URL: $RPC_URL"
echo "Test Address: $TEST_ADDRESS"
echo "Function Selector: $FUNCTION_SELECTOR"
echo "Padded Address: $PADDED_ADDRESS"
echo "Full Data: $DATA"
echo ""

# Make the curl request
curl -X POST \
  -H "Content-Type: application/json" \
  -d "{
    \"jsonrpc\": \"2.0\",
    \"method\": \"eth_call\",
    \"params\": [
      {
        \"to\": \"$CONTRACT_ADDRESS\",
        \"data\": \"$DATA\"
      },
      \"latest\"
    ],
    \"id\": 1
  }" \
  "$RPC_URL"
