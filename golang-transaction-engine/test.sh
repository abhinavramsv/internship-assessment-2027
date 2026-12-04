#!/usr/bin/env bash

URL="http://localhost:8080"
CARD="4123456789012345"
BLOCKED="4987654321098765"

post() {
  echo "### $1"
  echo "Request:  $2"
  echo -n "Response: "
  curl -s -X POST "$URL/api/transaction" -H "Content-Type: application/json" -d "$2"
  echo
}

post "1. Withdraw 200 -> SUCCESS, balance 800" \
  "{\"cardNumber\":\"$CARD\",\"pin\":\"1234\",\"type\":\"withdraw\",\"amount\":200}"

post "2. Top up 100 -> SUCCESS, balance 900" \
  "{\"cardNumber\":\"$CARD\",\"pin\":\"1234\",\"type\":\"topup\",\"amount\":100}"

post "3. Wrong card number -> 05" \
  '{"cardNumber":"0000000000000000","pin":"1234","type":"withdraw","amount":200}'

post "4. Blocked card -> 62" \
  "{\"cardNumber\":\"$BLOCKED\",\"pin\":\"4321\",\"type\":\"withdraw\",\"amount\":50}"

post "5. Wrong PIN -> 06" \
  "{\"cardNumber\":\"$CARD\",\"pin\":\"0000\",\"type\":\"withdraw\",\"amount\":200}"

post "6. Type 'transfer' -> 12" \
  "{\"cardNumber\":\"$CARD\",\"pin\":\"1234\",\"type\":\"transfer\",\"amount\":200}"

post "7a. Amount 0 -> 13" \
  "{\"cardNumber\":\"$CARD\",\"pin\":\"1234\",\"type\":\"withdraw\",\"amount\":0}"

post "7b. Amount -5 -> 13" \
  "{\"cardNumber\":\"$CARD\",\"pin\":\"1234\",\"type\":\"topup\",\"amount\":-5}"

post "8. Withdraw 99999 -> 99" \
  "{\"cardNumber\":\"$CARD\",\"pin\":\"1234\",\"type\":\"withdraw\",\"amount\":99999}"

post "9. Broken JSON -> HTTP 400, code 30" \
  '{"cardNumber": "4123'

echo "### 10. Balance -> 900"
curl -s "$URL/api/card/balance/$CARD"; echo

echo "### 11. Balance of unknown card -> HTTP 404"
curl -s -w "  (HTTP %{http_code})" "$URL/api/card/balance/0000000000000000"; echo

echo "### 12. History (FAILED attempts should appear too)"
curl -s "$URL/api/card/transactions/$CARD"; echo

echo "### 13. History of a card with no transactions -> []"
curl -s "$URL/api/card/transactions/1111222233334444"; echo
