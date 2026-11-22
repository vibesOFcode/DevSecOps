$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$processes = @()

try {
    $jars = @(
        @{ Name = "auth"; Jar = "auth-service\target\auth-service-1.0.0-SNAPSHOT.jar" },
        @{ Name = "catalog"; Jar = "catalog-service\target\catalog-service-1.0.0-SNAPSHOT.jar" },
        @{ Name = "payment"; Jar = "payment-service\target\payment-service-1.0.0-SNAPSHOT.jar" },
        @{ Name = "order"; Jar = "order-service\target\order-service-1.0.0-SNAPSHOT.jar" }
    )

    foreach ($item in $jars) {
        $process = Start-Process -FilePath "java" `
            -ArgumentList "-jar", (Join-Path $root $item.Jar) `
            -WorkingDirectory $root `
            -PassThru
        $processes += $process
        Start-Sleep -Seconds 2
    }

    $ports = @(8081, 8082, 8083, 8084)
    $readyPorts = @()
    for ($attempt = 0; $attempt -lt 45 -and $readyPorts.Count -lt 4; $attempt++) {
        $readyPorts = @(
            foreach ($port in $ports) {
                if (Test-NetConnection -ComputerName "localhost" -Port $port `
                        -InformationLevel Quiet -WarningAction SilentlyContinue) {
                    $port
                }
            }
        )
        if ($readyPorts.Count -lt 4) {
            Start-Sleep -Seconds 2
        }
    }
    if ($readyPorts.Count -lt 4) {
        throw "The services did not become ready on ports 8081, 8082, 8083 and 8084."
    }

    $basic = [Convert]::ToBase64String(
        [Text.Encoding]::UTF8.GetBytes("demo-client:demo-client-secret"))
    $tokenResponse = Invoke-RestMethod -Method Post `
        -Uri "http://localhost:8081/oauth2/token" `
        -Headers @{ Authorization = "Basic $basic" } `
        -ContentType "application/x-www-form-urlencoded" `
        -Body "grant_type=client_credentials"

    $headers = @{ Authorization = "Bearer $($tokenResponse.access_token)" }
    $order = Invoke-RestMethod -Uri "http://localhost:8084/api/orders/demo" `
        -Headers $headers -TimeoutSec 15

    $order | ConvertTo-Json -Depth 5
} finally {
    foreach ($process in $processes) {
        if ($process -ne $null) {
            try {
                if (-not $process.HasExited) {
                    Stop-Process -Id $process.Id -Force
                }
            } catch {
                Write-Warning "Could not stop demo process $($process.Id): $($_.Exception.Message)"
            }
        }
    }
}
