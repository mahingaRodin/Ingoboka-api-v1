# Ingoboka meeting rehearsal

Use only invented data. No payment, settlement, cover, official short code, partnership or approval is represented. Use one local computer with Docker Desktop, PowerShell 7, JDK 21, Maven and Node with npm. Preinstall dependencies before the meeting. Close personal tabs and use separate private browser profiles for each role.

## Start a fresh isolated rehearsal

Run from ingoboka-api in a clean terminal without inherited provider credentials. Check that ports 55439, 56389, 18081 and 3301 are free. Stop if a container name is already in use. Never point the seeder or integration tests at a shared store. Generate three different random passwords of at least 16 characters in your password manager. Enter them at the masked prompts. Never project a password or a code.

```powershell
mvn.cmd -DskipTests package
$env:DB_PASSWORD = Read-Host 'Local database password' -MaskInput
$env:POSTGRES_PASSWORD = $env:DB_PASSWORD
docker run -d --name ingoboka-practice-pg -e POSTGRES_USER=ingoboka -e POSTGRES_DB=meeting_demo -e POSTGRES_PASSWORD -p 127.0.0.1:55439:5432 postgres:16-alpine
docker run -d --name ingoboka-practice-redis -p 127.0.0.1:56389:6379 redis:7-alpine
docker exec ingoboka-practice-pg pg_isready -U ingoboka -d meeting_demo
docker exec ingoboka-practice-redis redis-cli ping
$env:DEMO_PASSWORD = Read-Host 'Synthetic users password' -MaskInput
$env:PLATFORM_ADMIN_PASSWORD = Read-Host 'Separate administrator password' -MaskInput
./deploy/run-demo.ps1
```

Wait for accepting connections and PONG before launching. The script runs the jar on loopback, enables the docker profile, migrations, demo seed and simulated approval, and disables live messaging and storage. Leave DEMO_REHEARSAL unset. Wait for startup and the seed runners to finish. From a second clean terminal in ingoboka-platform run the following.

```powershell
Invoke-RestMethod http://127.0.0.1:18081/actuator/health
npm.cmd ci
$env:NEXT_PUBLIC_APP_MODE='demo'
$env:NEXT_PUBLIC_API_BASE_URL='http://127.0.0.1:18081/api/v1'
$env:API_PROXY_TARGET='http://127.0.0.1:18081'
$env:NEXT_PUBLIC_APP_URL='http://localhost:3301'
$env:NEXT_PUBLIC_ENABLE_PWA='false'
npm.cmd run build
npm.cmd start -- --hostname localhost --port 3301
```

Require UP and a visible prototype notice at http://localhost:3301/en and /rw. Do not proceed with a live provider prompt, missing watermark or unexpected personal record. Use localhost for the UI. Use the on-screen verification link on this machine since a phone's localhost refers to the phone.

## Prepare dashboards

At http://localhost:3301/en/login use the phone field for the citizen and Email address for staff. Use the synthetic password for the first four rows and the separate administrative password for the last. The identifiers alone grant no access.

| Sign-in | Prepare |
|---|---|
|0780000001|Open the citizen wallet and locate active and pending policies. Leave a pending policy for scenario 3.|
|eric@demo.invalid|Show the insurer overview and compare application counts with its queue.|
|claims@demo.invalid|Open the insurer claims list and keep the citizen's new claim reference handy.|
|agent@demo.invalid|Open assisted enrollment. Enter +250780000001, select a plan, explain terms, check acknowledgments only after the synthetic customer's agreement and start the application. This records the agent's declaration.|
|platform@demo.invalid|Inspect administrative counts and open /en/complaints. Keep restricted information off the projector.|

## Scenario 1 • Application and wallet

1. Switch EN and RW on the landing page. Return to English and sign in. Show the optional questionnaire and explain that suggestions are illustrative.
2. Open Products, Personal Accident Micro, View Details. Read the premium frequency, benefits, exclusions, activation conditions and claim route. Choose Apply for this plan and Monthly Plan.
3. Show that submission is disabled. Read and check all three declarations. Submit application. Explain the automated demo approval. Read the amount and no-deduction message.
4. Choose Simulate payment once. Wait for the success response. Select Check your policy status. Match the new policy reference in the wallet and open its card. Download PDF card and open the QR verification link. The simulated status cannot establish valid cover.

## Scenario 2 • Claim and redress

1. Open /en/claims/new. Continue, select an active Personal Accident Micro policy, continue and enter a synthetic incident description. Attach synthetic accident report, review and submit. Record the reference from Claims.
2. In the claims officer window refresh Claims, match the reference, give a specific reason of at least eight characters and choose Request info.
3. In the citizen claim read the request and attach the sample report again as supplementary evidence. Reopen the officer record, enter a reason and approve. Refresh the citizen history. Explain that approval does not confirm settlement. Use a rejected fixture to discuss appeal.
4. Under /en/complaints submit a fictional concern with the relevant reference. Copy its ticket ID. Refresh the platform administrator's complaints page, find that ID, choose the appropriate status, add a response and submit. For the example choose RESOLVED and refresh the citizen view to show the history. External referral is outside this demo.

## Scenario 3 • Failed or delayed payment

Open a pending wallet card. Choose Payment summary to initiate the simulated attempt. Pause and show the pending reference and support link. Do not submit again while pending. Choose Simulate failure. Show FAILED and absence of activation. Choose Payment summary for a fresh attempt and Simulate payment once. Refresh the wallet and confirm activation. Duplicate confirmation is covered in the backend tests. Never manually edit a financial record to continue the demo.

## USSD simulator

Use a third PowerShell terminal and the signed-in citizen dashboard. Send cumulative inputs in order within the session timeout. The example service code is local only.

```powershell
$sid=[guid]::NewGuid().ToString()
$phone='+250780000001'
function Invoke-PracticeMenu([string]$digits) {
  Invoke-RestMethod -Uri http://127.0.0.1:18081/api/v1/ussd/simulate -Method Post -Body @{phoneNumber=$phone; serviceCode='*477#'; sessionId=$sid; text=$digits}
}
Invoke-PracticeMenu ''
Invoke-PracticeMenu '6'
Invoke-PracticeMenu '6*2'
Invoke-PracticeMenu '6*2*2'
$code=Read-Host 'Single-use code from the citizen dashboard' -MaskInput
Invoke-PracticeMenu "6*2*2*$code"
Remove-Variable code
```

For registration set a fresh session ID and unused fictional local test phone. Submit each of '', '4', '4*1', '4*1*Demo User', '4*1*Demo User*Gasabo' and then append '*1' to confirm or '*9' to cancel. Read the privacy text before accepting. This creates a prototype profile only. Return to the preverified web account for application consent and claims. No external SMS or network is required.

## Recovery and shutdown

- Stale language or missing notice — close old tabs, clear local site data in the rehearsal profile, check both mode variables and rebuild with the server stopped.
- Missing products or login failure — check health, docker logs, API origin, seeding and original passwords. The seeder skips an existing demo organization. Restarting the API rotates its session key. Sign in again.
- Timeout — check payment history before retrying. Report an uncertain result with the reference. Restart an expired USSD session with a new ID and code.
- Lost connectivity — use the [local screenshots](bnr/) and disclose that these are captures. Avoid live data and manual overrides.
- Stop both foreground processes with Ctrl+C. Run `docker stop ingoboka-practice-pg ingoboka-practice-redis` and close the terminals. For reuse run `docker start ingoboka-practice-pg ingoboka-practice-redis` and use the original secrets. For fresh fixtures provision separate new containers with unused names after stopping the old ones. Keep all demonstration data isolated.
