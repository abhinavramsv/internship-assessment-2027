# test.ps1 - runs every test case against a running server (Windows PowerShell).
# Start the server first (go run main.go), then in a second window:
#   powershell -ExecutionPolicy Bypass -File test.ps1

$url     = "http://localhost:8080"
$card    = "4123456789012345"
$blocked = "4987654321098765"

function Send-Txn($title, $json) {
    Write-Host "### $title"
    Write-Host "Request:  $json"
    $response = $json | curl.exe -s -w "  (HTTP %{http_code})" -X POST "$url/api/transaction" -H "Content-Type: application/json" --data-binary '@-'
    Write-Host "Response: $response"
    Write-Host ""
}

Send-Txn "1. Withdraw 200 -> SUCCESS, balance 800" ('{{"cardNumber":"{0}","pin":"1234","type":"withdraw","amount":200}}' -f $card)
Send-Txn "2. Top up 100 -> SUCCESS, balance 900"   ('{{"cardNumber":"{0}","pin":"1234","type":"topup","amount":100}}' -f $card)
Send-Txn "3. Wrong card number -> 05"              '{"cardNumber":"0000000000000000","pin":"1234","type":"withdraw","amount":200}'
Send-Txn "4. Blocked card -> 62"                   ('{{"cardNumber":"{0}","pin":"4321","type":"withdraw","amount":50}}' -f $blocked)
Send-Txn "5. Wrong PIN -> 06"                      ('{{"cardNumber":"{0}","pin":"0000","type":"withdraw","amount":200}}' -f $card)
Send-Txn "6. Type 'transfer' -> 12"                ('{{"cardNumber":"{0}","pin":"1234","type":"transfer","amount":200}}' -f $card)
Send-Txn "7a. Amount 0 -> 13"                      ('{{"cardNumber":"{0}","pin":"1234","type":"withdraw","amount":0}}' -f $card)
Send-Txn "7b. Amount -5 -> 13"                     ('{{"cardNumber":"{0}","pin":"1234","type":"topup","amount":-5}}' -f $card)
Send-Txn "8. Withdraw 99999 -> 99"                 ('{{"cardNumber":"{0}","pin":"1234","type":"withdraw","amount":99999}}' -f $card)
Send-Txn "9. Broken JSON -> HTTP 400, code 30"     '{"cardNumber": "4123'

Write-Host "### 10. Balance -> 900"
Write-Host (curl.exe -s "$url/api/card/balance/$card")
Write-Host ""

Write-Host "### 11. Balance of unknown card -> HTTP 404"
Write-Host (curl.exe -s -w "  (HTTP %{http_code})" "$url/api/card/balance/0000000000000000")
Write-Host ""

Write-Host "### 12. History (FAILED attempts appear too)"
Write-Host (curl.exe -s "$url/api/card/transactions/$card")
Write-Host ""

Write-Host "### 13. History of a card with no transactions -> []"
Write-Host (curl.exe -s "$url/api/card/transactions/1111222233334444")
