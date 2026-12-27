# Run from a dedicated PowerShell process with local PostgreSQL and Redis only.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
if (-not $env:DEMO_PASSWORD -or $env:DEMO_PASSWORD.Length -lt 12) {
    throw 'Provide a new DEMO_PASSWORD of 12 or more characters in this session'
}
if (-not $env:DB_PASSWORD -or -not $env:PLATFORM_ADMIN_PASSWORD) {
    throw 'Provide DB_PASSWORD and PLATFORM_ADMIN_PASSWORD for the isolated demo'
}
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '18081'
$env:SPRING_PROFILES_ACTIVE = 'docker'
$env:INGOBOKA_APP_MODE = 'demo'
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:55439/meeting_demo'
if ($env:DEMO_REHEARSAL -eq 'true') { $env:DB_URL += '_rehearsal' }
$env:DB_USERNAME = 'ingoboka'
$env:REDIS_HOST = '127.0.0.1'
$env:REDIS_PORT = '56389'
$env:JWT_SECRET = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes([guid]::NewGuid().ToString() + [guid]::NewGuid().ToString()))
$env:SEED_DEMO_DATA = 'true'
$env:SEED_PLATFORM_ADMIN = 'true'
$env:PLATFORM_ADMIN_EMAIL = 'platform@demo.invalid'
$env:PLATFORM_ADMIN_PHONE = '+250788000009'
$env:SANDBOX_AUTO_APPROVE = 'true'
$env:MTN_BULK_SMS_ENABLED = 'false'
$env:AFRICASTALKING_SMS_ENABLED = 'false'
$env:OTP_DELIVERY_CHANNEL = 'log'
$env:MAIL_HOST = '127.0.0.1'
$env:MAIL_PORT = '25252'
$env:S3_ENABLED = 'false'
$env:USSD_ENABLED = 'true'
$env:FRONTEND_BASE_URL = 'http://localhost:3301'
$env:CORS_ALLOWED_ORIGINS = 'http://localhost:3301,http://127.0.0.1:3301'
Copy-Item -LiteralPath target/v1-0.0.1-SNAPSHOT.jar -Destination target/meeting-demo.jar
java -jar target/meeting-demo.jar
