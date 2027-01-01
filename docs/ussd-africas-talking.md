# Africa's Talking USSD sandbox

In Sandbox > USSD > Service Codes, select *384*36408# and update the callback to http://51.20.128.107/api/v1/ussd/callback. Leave Events unchanged. Use the simulator in the same account. The code *477# belongs to local rehearsals only. Use fictional test numbers only over HTTP. Never enter personal data, keys or PINs. Use HTTPS and authenticated callbacks before any live integration.

## Menu

The first response is CON Ingoboka DEMO with six options. Choose 6 then 2 for English. Choose 1 to view the accident product, 2 for the sample wallet, 3 for simulated payment, 4 for sample registration or 5 for help. At a confirmation, press 1 to confirm or 9 to cancel. Press 0 to return from a prompt.

This stateless sandbox replays cumulative input. Every user sees the same fictional examples. No actual registrations, policies, payments or messages are created. For the separate database-backed local demo see [the runbook](DEMO_RUNBOOK.md).

## Operations

Only the exact Nginx callback path goes to the sandbox container. It has no published port, no production credentials and only an internal network. The production Spring controller stays disabled. Deployment checks the menu after Nginx starts.

Test with form POST fields sessionId, phoneNumber, serviceCode and text. Encode the whole service code including the final # and the leading + in the fictional phone number. Use empty text for the first request, then cumulative values like 6 and 6*2. Expect plain text beginning with CON or END. For a generic provider greeting verify the account, assigned code, saved callback URL and provider logs.
