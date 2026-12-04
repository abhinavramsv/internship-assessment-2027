#!/usr/bin/env bash

URL="http://localhost:8081"
JOHN="4123456789012345"

send() {
  echo "### $1"
  echo "Request:  $2"
  echo -n "Response: "
  curl -s -X POST "$URL/transaction" -H "Content-Type: application/json" -d "$2"
  echo
  echo
}

send "1. Withdraw 200 with valid card and PIN -> APPROVED, balance 800" \
  "{\"card_number\":\"$JOHN\",\"pin\":\"1234\",\"amount\":200,\"type\":\"withdraw\"}"

send "2. Top up 100 with valid card and PIN -> APPROVED, balance 900" \
  "{\"card_number\":\"$JOHN\",\"pin\":\"1234\",\"amount\":100,\"type\":\"topup\"}"

send "3. Invalid card -> DECLINED, Invalid card" \
  '{"card_number":"4000000000000000","pin":"1234","amount":100,"type":"withdraw"}'

send "4. Invalid PIN -> DECLINED, Invalid PIN" \
  "{\"card_number\":\"$JOHN\",\"pin\":\"0000\",\"amount\":100,\"type\":\"withdraw\"}"

send "5. Insufficient balance -> DECLINED, Insufficient balance" \
  "{\"card_number\":\"$JOHN\",\"pin\":\"1234\",\"amount\":99999,\"type\":\"withdraw\"}"

send "6. Unsupported card range (starts with 5) -> DECLINED, Card range not supported" \
  '{"card_number":"5123456789012345","pin":"1234","amount":100,"type":"withdraw"}'

send "7. Missing PIN -> DECLINED, pin is required" \
  "{\"card_number\":\"$JOHN\",\"amount\":100,\"type\":\"withdraw\"}"

send "8. Zero amount -> DECLINED, Amount must be greater than 0" \
  "{\"card_number\":\"$JOHN\",\"pin\":\"1234\",\"amount\":0,\"type\":\"withdraw\"}"

send "9. Invalid type -> DECLINED, Type must be withdraw or topup" \
  "{\"card_number\":\"$JOHN\",\"pin\":\"1234\",\"amount\":100,\"type\":\"transfer\"}"
